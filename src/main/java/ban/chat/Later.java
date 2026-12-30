package ban.chat;

import static ban.chat.BanChat.*;
import static ban.chat.Store.*;

import java.util.*;

/** Things that happen on their own: messages held until a player joins, join alerts, reminders. */
final class Later {
  /** A player must have been away this long before coming back is worth an alert. */
  private static final long AWAY = 60_000;

  private static final Map<ThreadData, Long> away = new WeakHashMap<>();
  private static final Map<ThreadData, Integer> here = new WeakHashMap<>();

  private Later() {}

  static void reset() {
    away.clear();
    here.clear();
  }

  /** Runs every two seconds while in game. */
  static void tick() {
    if (mc().getConnection() == null) return;
    long now = System.currentTimeMillis();
    for (ThreadData t : List.copyOf(book.threads.values())) {
      if (t.watch) watch(t, Inbox.isOnline(t.name), now);
      if (!t.later.isEmpty()) deliver(t, online(t.name));
      for (Message m : t.messages)
        if (m.remind > 0 && m.remind <= now && !opts.dnd) {
          m.remind = 0;
          dirty = true;
          alert(t.name, opts.discreet ? "Напоминание" : "Напоминание: " + filtered(m.text));
          return; // one at a time, the next one follows in two seconds
        }
    }
  }

  static void watch(ThreadData t, boolean online, long now) {
    if (!online) {
      away.putIfAbsent(t, now);
      return;
    }
    Long since = away.remove(t);
    if (since != null && now - since >= AWAY && !opts.dnd) alert(t.name, "Снова в игре");
  }

  /** Sends held messages once the player has been in Tab for two checks in a row. */
  static void deliver(ThreadData t, boolean online) {
    if (!online) {
      here.remove(t);
      return;
    }
    if (here.merge(t, 1, Integer::sum) < 2) return;
    here.remove(t);
    var texts = List.copyOf(t.later);
    t.later.clear();
    dirty = true;
    for (String s : texts) enqueue(t.name, s);
  }

  private static void alert(String name, String text) {
    status(text);
    noticeFrom = name;
    if (opts.sound) ring();
  }
}
