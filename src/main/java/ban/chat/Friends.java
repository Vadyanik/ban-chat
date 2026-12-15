package ban.chat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * Reads PepeLand's /friend list (all pages): who your friends are, where the online ones play and
 * when the others were last online. The mod's own requests are hidden from chat; when you type
 * the command yourself the output stays and is still read.
 */
final class Friends {
  static final String COMMAND = "friend list";
  private static final long FIRST = Duration.ofSeconds(5).toNanos();
  private static final long EVERY = Duration.ofMinutes(10).toNanos();
  private static final long WINDOW = Duration.ofSeconds(6).toNanos();
  /** Optional client-side timestamp such as "[18:27:33] ". */
  private static final String TIME = "(?:\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*)?";
  /** Any separator the server may draw between parts: •, ·, ▪, a resource-pack glyph… */
  private static final String SEP = "\\s*[^\\p{L}\\p{N}_\\s\\[\\]()]{1,3}\\s*";
  private static final Pattern HEADER =
      Pattern.compile(
          "(?iu)" + TIME + ".*?(?:PepeLand.*?(?:Друзья|Friends)|(?:Друзья|Friends)\\s*\\(\\s*\\d+).*");
  private static final Pattern ENTRY =
      Pattern.compile(
          "(?iu)" + TIME + "[^A-Za-z0-9_]*?([A-Za-z0-9_]{1,16})" + SEP + "(.+?)(?:\\s*\\[Удалить])?");
  private static final Pattern PAGE =
      Pattern.compile("(?iu)" + TIME + "Страница\\s+(\\d+)\\s*/\\s*(\\d+).*");
  private static final Pattern WAS =
      Pattern.compile(
          "(?iu)был[аи]?\\s+в\\s+сети\\s*(?:(\\d+)\\s*([\\p{L}]+)\\.?\\s*назад|(.*))");

  private static long nextRun;
  /** Until when lines are read as /friend list output (System.nanoTime); 0 = not reading. */
  private static long window;
  /** The current read is the mod's own request: hide what it prints. */
  private static boolean auto;
  /** A page told us the next page's command (without the slash). */
  private static String nextPage;
  private static int page, pages;
  private static boolean header;
  private static final Map<String, String> collected = new LinkedHashMap<>();

  private Friends() {}

  record Entry(String name, String server, long lastOnline) {}

  static void reset() {
    nextRun = System.nanoTime() + FIRST;
    window = 0;
    nextPage = null;
    collected.clear();
  }

  /** You typed /friend list yourself: read the output but leave it in chat. */
  static void typed(String command) {
    if (!command.strip().toLowerCase(Locale.ROOT).matches("friends?\\s+list(\\s+\\d+)?")) return;
    start(false);
  }

  private static void start(boolean own) {
    LOG.info("friend list: reading ({})", own ? "sent by the mod" : "typed");
    auto = own;
    window = System.nanoTime() + WINDOW;
    page = pages = 0;
    header = false;
    nextPage = null;
    collected.clear();
  }

  static void tick() {
    if (!PepeLand.connected()) return;
    long now = System.nanoTime();
    if (window != 0 && now - window > 0) finish();
    if (window == 0 && now - nextRun > 0) {
      if (PepeLand.trySend(COMMAND)) {
        start(true);
        nextRun = now + EVERY;
      }
    } else if (nextPage != null && auto && PepeLand.trySend(nextPage)) {
      nextPage = null;
      window = now + WINDOW;
    }
  }

  /** Output stopped coming: keep what was read. */
  private static void finish() {
    // the list replaces the old one only when every page was seen in this run
    boolean complete = header && (pages == 0 || page == pages) && (pages <= 1 || auto);
    LOG.info("friend list: {} friends read, page {}/{}, header {}, complete {}",
        collected.size(), page, pages, header, complete);
    if (!collected.isEmpty() || complete) {
      if (complete) BanChat.book.friends = new ArrayList<>(collected.values());
      else
        for (String name : collected.values())
          if (!Presence.friend(name)) BanChat.book.friends.add(name);
      BanChat.dirty = true;
    }
    window = 0;
    nextPage = null;
    collected.clear();
  }

  /** Returns true when the message is /friend list output the mod asked for (hide it). */
  static boolean receive(Component message) {
    if (window == 0 || System.nanoTime() - window > 0) return false;
    boolean any = false;
    for (String raw : message.getString().split("\n")) {
      String line = PepeLand.clean(raw);
      if (line.isEmpty()) continue;
      if (!read(line, message)) {
        if (!any) LOG.info("friend list: not a list line: {}", escape(line));
        return any && auto;
      }
      any = true;
    }
    if (any) window = System.nanoTime() + WINDOW;
    return any && auto;
  }

  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("BanChat");

  /** Non-ASCII, non-Cyrillic characters as \\uXXXX, to see odd glyphs in the log. */
  static String escape(String s) {
    var b = new StringBuilder();
    for (char c : s.toCharArray())
      if (c < 128 || Character.UnicodeBlock.of(c) == Character.UnicodeBlock.CYRILLIC) b.append(c);
      else b.append(String.format("\\u%04x", (int) c));
    return b.toString();
  }

  private static boolean read(String line, Component message) {
    if (header(line)) {
      header = true;
      return true;
    }
    Matcher m = PAGE.matcher(line);
    if (m.matches()) {
      page = Integer.parseInt(m.group(1));
      pages = Integer.parseInt(m.group(2));
      if (page < pages) nextPage = nextCommand(message, page + 1);
      else window = System.nanoTime(); // last page: done
      return true;
    }
    Entry e = entry(line);
    if (e == null || !header) return false;
    collected.put(e.name().toLowerCase(Locale.ROOT), e.name());
    Presence.report(e.name(), e.server(), "friends", e.lastOnline());
    return true;
  }

  static boolean header(String line) {
    return HEADER.matcher(line).matches();
  }

  static Entry entry(String line) {
    Matcher m = ENTRY.matcher(line);
    if (!m.matches()) return null;
    String name = m.group(1), status = m.group(2).strip();
    Matcher was = WAS.matcher(status);
    if (!was.matches()) return new Entry(name, status, 0);
    long ago = was.group(1) == null ? -1 : unit(Long.parseLong(was.group(1)), was.group(2));
    return new Entry(name, null, ago < 0 ? 0 : System.currentTimeMillis() - ago);
  }

  /** "4 дн." → milliseconds, -1 if the unit is unknown. */
  private static long unit(long n, String unit) {
    String u = unit.toLowerCase(Locale.ROOT);
    long ms =
        u.startsWith("с") ? 1_000
            : u.startsWith("мин") || u.equals("м") ? 60_000
            : u.startsWith("ч") ? 3_600_000
            : u.startsWith("д") ? 86_400_000
            : u.startsWith("н") ? 7 * 86_400_000L
            : u.startsWith("мес") ? 30 * 86_400_000L
            : u.startsWith("г") || u.startsWith("л") ? 365 * 86_400_000L
            : -1;
    return ms < 0 ? -1 : n * ms;
  }

  /** The command behind the page's "next" button, or the usual one. */
  private static String nextCommand(Component message, int next) {
    List<String> found = new ArrayList<>();
    message.visit(
        (Style style, String text) -> {
          if (style.getClickEvent() instanceof ClickEvent.RunCommand run) found.add(run.command());
          return Optional.empty();
        },
        Style.EMPTY);
    for (String command : found) {
      String c = command.startsWith("/") ? command.substring(1) : command;
      if (c.matches("(?i).*\\b" + next + "\\s*$")) return c;
    }
    return COMMAND + " " + next;
  }
}
