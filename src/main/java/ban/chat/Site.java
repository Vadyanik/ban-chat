package ban.chat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.lang.reflect.Field;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Presence from the PepeChat site (pepechat.vadyanik.me) through what the site already offers;
 * neither the site nor the PepeChat mod is changed.
 *
 * <p>Ban Chat signs in to the site once, the same way the site's own "Войти" button works: it
 * asks for a login code and confirms it with the PepeChat mod's session (what {@code /pepechat
 * login <код>} does). The site cookie is kept in {@code config/banchat/pepechat-session}. Then:
 *
 * <ul>
 *   <li>{@code /api/status}: who is in which world right now, for every world someone with
 *       PepeChat is in;
 *   <li>{@code /api/admin/history}: when any player was last seen in a watched Tab list (the last
 *       62 days). The site gives this only to its admin account.
 * </ul>
 *
 * Without the PepeChat mod nothing happens.
 */
final class Site {
  private static final Logger LOG = LoggerFactory.getLogger("BanChat");
  private static final long EVERY = Duration.ofSeconds(45).toNanos();
  private static final long LOGIN_RETRY = Duration.ofHours(1).toNanos();
  private static final long HISTORY_AGAIN = Duration.ofMinutes(10).toNanos();
  private static final int HISTORY_PER_ROUND = 8;
  /** The site extends a presence row every 10 s; a row this fresh means "here now". */
  private static final long NOW_MS = 90_000;
  private static final long HISTORY_DAYS_MS = 62L * 86_400_000;
  private static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("pepechat");
  private static final Path FILE = BanChat.root.resolve("pepechat-session");
  private static final HttpClient HTTP =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  private static final ExecutorService WORKER =
      Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("banchat-site").factory());

  private static long next;
  private static volatile boolean busy;
  // worker thread only
  private static String session;
  private static boolean loaded;
  private static Boolean admin;
  private static long lastLogin;
  private static boolean loginTried;
  private static final Map<String, Long> historyAt = new HashMap<>();

  private Site() {}

  static void tick() {
    if (!PRESENT || busy || !PepeLand.connected()) return;
    long now = System.nanoTime();
    if (now - next < 0) return;
    next = now + EVERY;
    Set<String> names = new LinkedHashSet<>();
    for (var thread : BanChat.book.threads.values())
      if (!thread.messages.isEmpty()) names.add(thread.name);
    names.addAll(BanChat.book.friends);
    names.removeIf(n -> n.equalsIgnoreCase(BanChat.self()));
    if (names.isEmpty()) return;
    String self = BanChat.self();
    String token = pepeChatToken();
    String base = base();
    if (base == null) return;
    busy = true;
    WORKER.execute(
        () -> {
          try {
            round(base, self, token, new ArrayList<>(names));
          } catch (Exception e) {
            LOG.debug("PepeChat site round failed", e);
          } finally {
            busy = false;
          }
        });
  }

  // ---------------- worker thread ----------------

  private static void round(String base, String self, String token, List<String> names)
      throws Exception {
    if (!loaded) {
      loaded = true;
      try {
        if (Files.exists(FILE)) session = Files.readString(FILE).strip();
      } catch (Exception ignored) {
      }
      if (session != null && session.isEmpty()) session = null;
    }
    if (session == null && !login(base, self, token)) return;

    if (admin == null) {
      var me = get(base, "/api/me");
      if (me == null) return;
      if (!me.has("name") || me.get("name").isJsonNull()) {
        forget("the site no longer knows this session");
        return;
      }
      admin = me.has("admin") && me.get("admin").getAsBoolean();
      if (!admin) LOG.info("PepeChat site: signed in as {}, not an admin: no last-online times", me.get("name").getAsString());
    }

    Map<String, String> wanted = new HashMap<>();
    for (String n : names) wanted.put(n.toLowerCase(Locale.ROOT), n);

    // where everyone is now, in the worlds the site watches
    var status = get(base, "/api/status");
    Map<String, String> here = new HashMap<>();
    if (status != null && status.has("worlds"))
      for (JsonElement w : status.getAsJsonArray("worlds")) {
        JsonObject world = w.getAsJsonObject();
        if (!world.has("players")) continue;
        String name = world.get("name").getAsString();
        for (JsonElement p : world.getAsJsonArray("players")) {
          String player = p.getAsJsonObject().get("name").getAsString();
          String key = player.toLowerCase(Locale.ROOT);
          if (wanted.containsKey(key)) here.put(player, name);
        }
      }

    // when each one was last seen: a few names per round, the least recently checked first
    Map<String, long[]> last = new HashMap<>();
    Map<String, String> lastWorld = new HashMap<>();
    if (Boolean.TRUE.equals(admin)) {
      long now = System.nanoTime();
      List<String> due =
          names.stream()
              .filter(n -> {
                Long at = historyAt.get(n.toLowerCase(Locale.ROOT));
                return at == null || now - at > HISTORY_AGAIN;
              })
              .sorted((a, b) -> Long.compare(
                  historyAt.getOrDefault(a.toLowerCase(Locale.ROOT), Long.MIN_VALUE),
                  historyAt.getOrDefault(b.toLowerCase(Locale.ROOT), Long.MIN_VALUE)))
              .limit(HISTORY_PER_ROUND)
              .toList();
      long to = System.currentTimeMillis();
      for (String name : due) {
        var h =
            get(base, "/api/admin/history?name=" + URLEncoder.encode(name, StandardCharsets.UTF_8)
                + "&from=" + (to - HISTORY_DAYS_MS) + "&to=" + to);
        if (h == null) break;
        historyAt.put(name.toLowerCase(Locale.ROOT), now);
        long end = 0;
        String world = null;
        if (h.has("presence"))
          for (JsonElement r : h.getAsJsonArray("presence")) {
            JsonObject row = r.getAsJsonObject();
            long e = row.get("end").getAsLong();
            if (e > end) {
              end = e;
              world = row.get("world").getAsString();
            }
          }
        if (end > 0) {
          last.put(name, new long[] {end});
          lastWorld.put(name, world);
        }
      }
    }

    BanChat.mc().execute(() -> apply(here, last, lastWorld));
  }

  /** The site's own sign-in, confirmed with PepeChat's session. */
  private static boolean login(String base, String self, String token) throws Exception {
    long now = System.nanoTime();
    if (token == null || (loginTried && now - lastLogin < LOGIN_RETRY)) return false;
    loginTried = true;
    lastLogin = now;
    JsonObject body = new JsonObject();
    body.addProperty("name", self);
    var start = send(post(base + "/api/web/login", body.toString(), null, null));
    if (start.statusCode() != 200) return failed("login code", start);
    String pending = cookie(start, "pc_pending");
    String code = JsonParser.parseString(start.body()).getAsJsonObject().get("code").getAsString();
    JsonObject link = new JsonObject();
    link.addProperty("code", code);
    var linked = send(post(base + "/api/link", link.toString(), token, null));
    if (linked.statusCode() != 200
        || !JsonParser.parseString(linked.body()).getAsJsonObject().get("ok").getAsBoolean())
      return failed("confirm code", linked);
    var poll = send(post(base + "/api/web/poll", "{}", null, "pc_pending=" + pending));
    String cookie = cookie(poll, "pc_session");
    if (poll.statusCode() != 200 || cookie == null) return failed("finish", poll);
    session = cookie;
    admin = null;
    try {
      Files.createDirectories(FILE.getParent());
      Files.writeString(FILE, cookie);
      Files.setPosixFilePermissions(FILE, PosixFilePermissions.fromString("rw-------"));
    } catch (UnsupportedOperationException ignored) {
    } catch (Exception e) {
      LOG.warn("Could not save the PepeChat site session", e);
    }
    LOG.info("PepeChat site: signed in as {}", self);
    return true;
  }

  private static boolean failed(String step, HttpResponse<String> res) {
    LOG.info("PepeChat site sign-in failed at {}: HTTP {}", step, res.statusCode());
    return false;
  }

  private static void forget(String why) {
    LOG.info("PepeChat site: {}; will sign in again", why);
    session = null;
    admin = null;
    loginTried = false;
    try {
      Files.deleteIfExists(FILE);
    } catch (Exception ignored) {
    }
  }

  private static JsonObject get(String base, String path) throws Exception {
    var req =
        HttpRequest.newBuilder(URI.create(base + path))
            .timeout(Duration.ofSeconds(15))
            .header("User-Agent", "BanChat")
            .header("Cookie", "pc_session=" + session)
            .GET()
            .build();
    var res = send(req);
    if (res.statusCode() == 401) {
      forget("session expired");
      return null;
    }
    if (res.statusCode() != 200) return null;
    return JsonParser.parseString(res.body()).getAsJsonObject();
  }

  private static HttpRequest post(String url, String json, String bearer, String cookie) {
    var b =
        HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .header("User-Agent", "BanChat")
            .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
    if (bearer != null) b.header("Authorization", "Bearer " + bearer);
    if (cookie != null) b.header("Cookie", cookie);
    return b.build();
  }

  private static HttpResponse<String> send(HttpRequest req) throws Exception {
    return HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
  }

  private static String cookie(HttpResponse<String> res, String name) {
    for (String header : res.headers().allValues("set-cookie")) {
      String first = header.split(";", 2)[0].strip();
      if (first.startsWith(name + "=")) {
        String value = first.substring(name.length() + 1);
        return value.isEmpty() ? null : value;
      }
    }
    return null;
  }

  // ---------------- game thread ----------------

  private static void apply(
      Map<String, String> here, Map<String, long[]> last, Map<String, String> lastWorld) {
    if (!PepeLand.connected()) return;
    long now = System.currentTimeMillis();
    for (var e : last.entrySet()) {
      long end = e.getValue()[0];
      Presence.lastOnline(e.getKey(), end);
      // a row the site extended moments ago: the player is there now
      if (now - end < NOW_MS && !here.containsKey(e.getKey()))
        Presence.report(e.getKey(), lastWorld.get(e.getKey()), "site", 0);
    }
    // only "in world X now" is certain: worlds nobody with PepeChat is in are not watched
    for (var e : here.entrySet()) Presence.report(e.getKey(), e.getValue(), "site", 0);
  }

  // ---------------- PepeChat mod ----------------

  private static String base() {
    try {
      Class<?> c = Class.forName("me.vadyanik.pepechat.PepeChat");
      return (String) c.getField("SITE").get(null);
    } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
      return null;
    }
  }

  /** PepeChat's current site session, or null while it is not logged in. */
  private static String pepeChatToken() {
    try {
      Class<?> c = Class.forName("me.vadyanik.pepechat.PepeChat");
      Object uploader = c.getMethod("uploader").invoke(null);
      if (uploader == null) return null;
      Field f = uploader.getClass().getDeclaredField("token");
      f.setAccessible(true);
      return (String) f.get(uploader);
    } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
      return null;
    }
  }
}
