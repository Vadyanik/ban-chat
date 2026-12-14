package ban.chat;

import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

final class PepeLand {
  private static final String DOMAIN = "pepeland.net";
  private static final long INTERVAL = Duration.ofSeconds(2).toNanos();
  private static final long TIMEOUT = Duration.ofSeconds(6).toNanos();
  private static final long FRESHNESS = Duration.ofSeconds(30).toNanos();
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

  private static final Map<String, Lookup> lookups = new HashMap<>();
  private static ClientPacketListener connection;
  private static String queued;
  private static long nextSend;
  static boolean sending;

  private PepeLand() {}

  record Reply(String name, String server) {}

  private record Lookup(Reply reply, long expires) {}

  static boolean supports(String address) {
    if (address == null) return false;
    String host = ServerAddress.parseString(address.strip()).getHost().toLowerCase(Locale.ROOT);
    if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
    return host.equals(DOMAIN) || host.endsWith("." + DOMAIN);
  }

  static Reply parse(String line) {
    String clean =
        line.replaceAll("(?i)§[0-9a-fk-orx]", "")
            .replace('\u00a0', ' ')
            .replace('\u202f', ' ')
            .strip();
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
    lookups.clear();
  }

  static boolean connected() {
    return connection != null && connection == BanChat.mc().getConnection();
  }

  private static String key(String name) {
    return name.toLowerCase(Locale.ROOT);
  }

  private static Lookup lookup(String name, long now) {
    Lookup lookup = lookups.get(key(name));
    return lookup != null && lookup.expires() - now > 0 ? lookup : null;
  }

  static void open(String name) {
    queued =
        connected()
                && name != null
                && BanChat.valid(name)
                && !name.equalsIgnoreCase(BanChat.self())
                && !BanChat.online(name)
                && lookup(name, System.nanoTime()) == null
            ? name
            : null;
  }

  static void tick() {
    if (!connected()) return;
    long now = System.nanoTime();
    lookups.values().removeIf(lookup -> lookup.expires() - now <= 0);
    if (queued == null) return;
    if (!(BanChat.mc().gui.screen() instanceof Inbox inbox)
        || inbox.active == null
        || !queued.equalsIgnoreCase(inbox.active.name)
        || BanChat.online(queued)) {
      queued = null;
      return;
    }
    if (nextSend - now > 0) return;
    String name = queued;
    queued = null;
    nextSend = now + INTERVAL;
    lookups.put(key(name), new Lookup(null, now + TIMEOUT));
    sending = true;
    try {
      connection.sendCommand("find " + name);
    } finally {
      sending = false;
    }
  }

  static boolean receive(String line) {
    if (!connected() || lookups.isEmpty()) return false;
    Reply reply = parse(line);
    if (reply == null) return false;
    long now = System.nanoTime();
    Lookup lookup = lookup(reply.name(), now);
    if (lookup == null || lookup.reply() != null) return false;
    lookups.put(key(reply.name()), new Lookup(reply, now + FRESHNESS));
    return true;
  }

  static String status(String name) {
    if (!connected()) return null;
    Lookup lookup = lookup(name, System.nanoTime());
    if (lookup == null) return name.equalsIgnoreCase(queued) ? "проверяем сервер…" : null;
    Reply reply = lookup.reply();
    if (reply == null) return "проверяем сервер…";
    return reply.server() == null ? name + " не в сети" : "в сети на сервере " + reply.server();
  }
}
