package ban.chat;

import static ban.chat.BanChat.*;

import ban.chat.Store.Seen;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Where a player is, merged from every source: the Tab list (same server as you), the PepeChat
 * site, /friend list and /find. The newest report wins; each one stays valid for a while that
 * depends on how quickly it goes stale.
 */
final class Presence {
  enum State {
    /** In your Tab list: on the same server as you. */
    HERE,
    /** Online on another server. */
    ELSEWHERE,
    OFFLINE,
    UNKNOWN
  }

  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.systemDefault());

  private Presence() {}

  private static String key(String name) {
    return name.toLowerCase(Locale.ROOT);
  }

  private static long ttl(String source) {
    return switch (source == null ? "" : source) {
      case "site" -> Duration.ofMinutes(2).toMillis();
      case "friends" -> Duration.ofMinutes(12).toMillis();
      default -> Duration.ofHours(1).toMillis();
    };
  }

  private static Seen seen(String name) {
    return name == null ? null : book.seen.get(key(name));
  }

  private static boolean fresh(Seen s, long now) {
    return s != null && s.at > 0 && now - s.at < ttl(s.source);
  }

  static State state(String name) {
    if (name == null) return State.UNKNOWN;
    if (online(name) || name.equalsIgnoreCase(self())) return State.HERE;
    Seen s = seen(name);
    if (!fresh(s, System.currentTimeMillis())) return State.UNKNOWN;
    return s.server != null ? State.ELSEWHERE : State.OFFLINE;
  }

  /** Server from the freshest report, or null. */
  static String server(String name) {
    Seen s = seen(name);
    return state(name) == State.ELSEWHERE ? s.server : null;
  }

  /** Source of the current state, or null if nothing is known. */
  static String source(String name) {
    Seen s = seen(name);
    return fresh(s, System.currentTimeMillis()) ? s.source : null;
  }

  /** Age in ms of the current report, or Long.MAX_VALUE if none. */
  static long age(String name) {
    Seen s = seen(name);
    long now = System.currentTimeMillis();
    return fresh(s, now) ? now - s.at : Long.MAX_VALUE;
  }

  /** Epoch ms of the last time the player was known online, 0 if never. */
  static long lastSeen(String name) {
    if (state(name) != State.UNKNOWN && state(name) != State.OFFLINE) return System.currentTimeMillis();
    Seen s = seen(name);
    return s == null ? 0 : s.last;
  }

  /**
   * A source learned the player's state. {@code server} is null when they are offline; then
   * {@code lastOnline} (epoch ms, 0 if unknown) says when they were last online.
   */
  static void report(String name, String server, String source, long lastOnline) {
    if (name == null || !valid(name)) return;
    long now = System.currentTimeMillis();
    Seen s = book.seen.computeIfAbsent(key(name), k -> new Seen());
    s.server = server;
    s.at = now;
    s.source = source;
    if (server != null) s.last = now;
    else if (lastOnline > s.last) s.last = Math.min(lastOnline, now);
    dirty = true;
  }

  /** Only the last-online time is known (for example from the site's history). */
  static void lastOnline(String name, long when) {
    if (name == null || !valid(name) || when <= 0) return;
    Seen s = book.seen.computeIfAbsent(key(name), k -> new Seen());
    if (when > s.last) {
      s.last = Math.min(when, System.currentTimeMillis());
      dirty = true;
    }
  }

  /** The player was just seen online (Tab list, a message from them). */
  static void seenNow(String name) {
    if (name == null || !valid(name)) return;
    long now = System.currentTimeMillis();
    Seen s = book.seen.computeIfAbsent(key(name), k -> new Seen());
    // write the file at most once a minute per player for this
    if (now - s.last > 60_000) dirty = true;
    s.last = now;
  }

  static boolean friend(String name) {
    return name != null && book.friends.stream().anyMatch(name::equalsIgnoreCase);
  }

  /** "только что", "5 мин назад", "3 ч назад", "вчера", "4 дн. назад", or a date. */
  static String ago(long when) {
    long d = System.currentTimeMillis() - when;
    if (d < 60_000) return "только что";
    if (d < 3_600_000) return d / 60_000 + " мин назад";
    if (d < 86_400_000) return d / 3_600_000 + " ч назад";
    if (d < 2 * 86_400_000L) return "вчера";
    if (d < 30 * 86_400_000L) return d / 86_400_000 + " дн. назад";
    return DATE.format(Instant.ofEpochMilli(when));
  }

  /** Short line under the nick in the chat list, or null when nothing is known. */
  static String subtitle(String name) {
    return switch (state(name)) {
      case HERE -> "в сети";
      case ELSEWHERE -> "на сервере " + server(name);
      default -> {
        long last = lastSeen(name);
        yield last > 0 ? "был(а) в сети " + ago(last) : null;
      }
    };
  }

  /** Header text next to the nick of the open chat. */
  static String describe(String name) {
    return switch (state(name)) {
      case HERE -> "в сети";
      case ELSEWHERE -> "в сети на сервере " + server(name);
      case OFFLINE -> {
        long last = lastSeen(name);
        yield last > 0 ? "был(а) в сети " + ago(last) : "не в сети";
      }
      case UNKNOWN -> {
        if (PepeLand.checking(name)) yield "проверяем сервер…";
        long last = lastSeen(name);
        if (last > 0) yield "был(а) в сети " + ago(last);
        yield PepeLand.connected() ? "нет в Tab" : "не в сети";
      }
    };
  }

  /** Remember everyone in Tab we have a chat with or who is a friend. */
  static void tick() {
    var connection = mc().getConnection();
    if (connection == null) return;
    for (var info : connection.getListedOnlinePlayers()) {
      String name = info.getProfile().name();
      if (book.threads.containsKey(key(name)) || friend(name)) seenNow(name);
    }
  }
}
