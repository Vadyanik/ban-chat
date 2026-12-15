package ban.chat;

import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * PepeLand-only helpers: sends the mod's own commands (/find, /friend list) at a safe pace and
 * reads the /find answers. Their output is hidden from chat.
 */
final class PepeLand {
  private static final String DOMAIN = "pepeland.net";
  private static final long INTERVAL = Duration.ofSeconds(2).toNanos();
  private static final long TIMEOUT = Duration.ofSeconds(10).toNanos();
  /** Re-check on chat open only if our own /find answer is older than this. */
  private static final long REFRESH = Duration.ofSeconds(15).toMillis();
  private static final String PREFIX =
      "[\\p{S}\\p{Co}\\s]*(?:\\[(?:PepeLand|Find|Поиск)]\\s*[:：]?\\s*)?(?:игрок\\s+)?";
  private static final String NICK = "[\\[«\"]?([a-zA-Z0-9_]{1,16})[\\]»\"]?\\s+";
  private static final Pattern ONLINE =
      Pattern.compile(
          "(?iu)"
              + PREFIX
              + NICK
              + "(?:сейчас\\s+)?(?:(?:в\\s+сети|находится)\\s+)?на\\s+сервере"
              + "(?:\\s*[:：]\\s*|\\s+)([^\\s:：.!].*?)[.!]?");
  private static final Pattern OFFLINE =
      Pattern.compile(
          "(?iu)"
              + PREFIX
              + NICK
              + "(?:сейчас\\s+)?(?:не\\s+в\\s+сети|офлайн|оффлайн|не\\s+найден)[.!]?");
  /** Generic "not found" answers that do not name the player. */
  static final Pattern NOT_FOUND =
      Pattern.compile(
          "(?iu)[\\p{S}\\p{Co}\\s]*(?:\\[(?:PepeLand|Find|Поиск)]\\s*[:：]?\\s*)?"
              + "(?:No player was found|Игрок не найден|Игрок не в сети|Игрок офлайн)[.!]?");

  private static final Map<String, Long> pending = new HashMap<>();
  /** When /find was last sent for each player (System.nanoTime), kept across reconnects. */
  private static final Map<String, Long> asked = new HashMap<>();
  private static ClientPacketListener connection;
  private static String queued;
  private static long nextSend;
  private static long nextBackground;
  static boolean sending;

  private PepeLand() {}

  record Reply(String name, String server) {}

  static boolean supports(String address) {
    if (address == null) return false;
    String host = ServerAddress.parseString(address.strip()).getHost().toLowerCase(Locale.ROOT);
    if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
    return host.equals(DOMAIN) || host.endsWith("." + DOMAIN);
  }

  static String clean(String line) {
    return line.replaceAll("(?i)§[0-9a-fk-orx]", "")
        .replace(' ', ' ')
        .replace(' ', ' ')
        .strip();
  }

  static Reply parse(String line) {
    String clean = clean(line);
    var online = ONLINE.matcher(clean);
    if (online.matches()) return new Reply(online.group(1), online.group(2).strip());
    var offline = OFFLINE.matcher(clean);
    return offline.matches() ? new Reply(offline.group(1), null) : null;
  }

  static void join(ClientPacketListener listener) {
    reset();
    var server = listener.getServerData();
    if (server != null && supports(server.ip)) connection = listener;
  }

  static void reset() {
    connection = null;
    queued = null;
    nextSend = System.nanoTime();
    nextBackground = nextSend + backgroundDelay();
    pending.clear();
  }

  static boolean connected() {
    return connection != null && connection == BanChat.mc().getConnection();
  }

  private static String key(String name) {
    return name.toLowerCase(Locale.ROOT);
  }

  private static boolean pending(String name, long now) {
    Long until = pending.get(key(name));
    return until != null && until - now > 0;
  }

  /** A /find for this player is queued or waiting for its answer. */
  static boolean checking(String name) {
    return name != null
        && (name.equalsIgnoreCase(queued) || pending(name, System.nanoTime()));
  }

  /**
   * Whether /find would tell us something new: nothing fresh is known from Tab, the site or the
   * friend list, and our own last answer (if any) is older than {@link #REFRESH}.
   */
  private static boolean worthAsking(String name) {
    if (!BanChat.valid(name) || name.equalsIgnoreCase(BanChat.self())) return false;
    var state = Presence.state(name);
    if (state == Presence.State.HERE) return false;
    if (state == Presence.State.UNKNOWN) return true;
    return "find".equals(Presence.source(name)) && Presence.age(name) > REFRESH;
  }

  static void open(String name) {
    queued =
        connected() && name != null && !pending(name, System.nanoTime()) && worthAsking(name)
            ? name
            : null;
  }

  /** Online on another server, as far as anyone knows. */
  static boolean elsewhere(String name) {
    return Presence.state(name) == Presence.State.ELSEWHERE;
  }

  /** Sends a command now if the shared pace allows it. Its output is the mod's own. */
  static boolean trySend(String command) {
    if (!connected()) return false;
    long now = System.nanoTime();
    if (nextSend - now > 0) return false;
    nextSend = now + INTERVAL;
    sending = true;
    try {
      connection.sendCommand(command);
    } finally {
      sending = false;
    }
    return true;
  }

  static void tick() {
    if (!connected()) return;
    long now = System.nanoTime();
    pending.values().removeIf(until -> until - now <= 0);
    if (queued != null
        && (!(BanChat.mc().gui.screen() instanceof Inbox inbox)
            || inbox.active == null
            || !queued.equalsIgnoreCase(inbox.active.name)
            || !worthAsking(queued))) queued = null;
    if (nextSend - now > 0) return;
    String name = queued;
    if (name == null) {
      if (nextBackground - now > 0) return;
      nextBackground = now + backgroundDelay();
      name = stalest(now);
      if (name == null) return;
    }
    queued = null;
    if (!trySend("find " + name)) return;
    pending.put(key(name), now + TIMEOUT);
    asked.put(key(name), now);
  }

  /** Random pause of 1–5 minutes between background /find checks. */
  private static long backgroundDelay() {
    return ThreadLocalRandom.current()
        .nextLong(Duration.ofMinutes(1).toNanos(), Duration.ofMinutes(5).toNanos() + 1);
  }

  /**
   * The conversation partner or friend whose /find was sent longest ago (never-checked first),
   * skipping everyone whose state is already known from another source.
   */
  private static String stalest(long now) {
    String best = null;
    long bestAge = -1;
    var names = new java.util.LinkedHashSet<String>();
    for (var thread : BanChat.book.threads.values())
      if (!thread.messages.isEmpty()) names.add(thread.name);
    names.addAll(BanChat.book.friends);
    for (String name : names) {
      if (pending(name, now) || !worthAsking(name)) continue;
      Long last = asked.get(key(name));
      long age = last == null ? Long.MAX_VALUE : now - last;
      if (age > bestAge) {
        bestAge = age;
        best = name;
      }
    }
    return best;
  }

  /**
   * Reads an answer to the mod's own /find. Returns true when the line was such an answer, so it
   * should be hidden from chat. {@code pmPending}: a private message was just sent, so a generic
   * "player not found" belongs to it, not to /find.
   */
  static boolean receive(String line, boolean pmPending) {
    if (!connected() || pending.isEmpty()) return false;
    long now = System.nanoTime();
    Reply reply = parse(line);
    if (reply == null
        && !pmPending
        && pending.size() == 1
        && NOT_FOUND.matcher(clean(line)).matches()) {
      String name = pending.keySet().iterator().next();
      if (pending(name, now)) reply = new Reply(name, null);
    }
    if (reply == null) return false;
    if (!pending(reply.name(), now)) return false;
    pending.remove(key(reply.name()));
    Presence.report(reply.name(), reply.server(), "find", 0);
    return true;
  }
}
