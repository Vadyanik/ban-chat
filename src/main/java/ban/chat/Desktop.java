package ban.chat;

import static ban.chat.BanChat.*;
import static ban.chat.Store.*;

import ban.chat.Inbox.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Draws the messenger: chat list, conversation, profile and popups. */
final class Desktop {
  private static final Locale RU = Locale.of("ru");
  private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm"),
      SHORT = DateTimeFormatter.ofPattern("dd.MM.yy"),
      LONG = DateTimeFormatter.ofPattern("d MMMM yyyy", RU);
  static final int RAIL = 34, TOP = 26, CARD = 30, GUTTER = 42;

  final Inbox p;
  final Ui.Scroll messages = new Ui.Scroll(), list = new Ui.Scroll(), side = new Ui.Scroll(),
      emoji = new Ui.Scroll();
  Ui u;
  /** Left edge of the conversation, its right edge, and the profile's right edge. */
  int left, right;
  /** Top of the composer and height of the message area. */
  int bottom, view;
  boolean selecting;

  Desktop(Inbox inbox) {
    p = inbox;
  }

  // ---------------- layout ----------------

  private void layout(int W) {
    left = RAIL + (W >= 760 ? 160 : 136);
    right = profileFits(W) && p.page == Page.CHAT && p.active != null ? W - 176 : W;
  }

  private boolean profileFits(int W) {
    return opts.profile && W - left - 176 >= 300;
  }

  /** Text width of the composer, in units; also used by the hidden text widget. */
  int composerWidth() {
    int W = Math.ceilDiv(mc().getWindow().getWidth(), Ui.unit());
    left = RAIL + (W >= 760 ? 160 : 136);
    return (profileFits(W) ? W - 176 : W) - left - 16 - 8 - 62;
  }

  void wheel(double x, double dy) {
    if (p.popup == Popup.EMOJI) emoji.wheel(-dy * 36);
    else if (p.popup != Popup.NONE) return;
    else if (x < left) side.wheel(-dy * 26);
    else if (p.page == Page.CHAT) messages.wheel(dy * 44);
    else list.wheel(-dy * 40);
  }

  void draw(Ui ui) {
    u = ui;
    layout(u.W);
    u.modal = p.popup != Popup.NONE;
    u.fill(0, 0, u.W, u.H, Ui.main);
    if (p.page == Page.SAVED) saved();
    else if (p.page != Page.CHAT) people();
    else if (p.active == null) empty();
    else {
      composer(p.active);
      messages(p.active);
      header(p.active);
      if (right < u.W) profile(p.active);
      suggestions();
    }
    rail();
    sidebar();
    if (p.popup == Popup.NONE) return;
    u.overlay();
    u.block(0, 0, u.W, u.H, p::closePopup);
    switch (p.popup) {
      case SWITCH -> switcher();
      case EMOJI -> emoji();
      case MENU -> menu();
      default -> {}
    }
  }

  // ---------------- left column ----------------

  private void rail() {
    u.fill(0, 0, RAIL, u.H, Ui.base);
    boolean home = u.hit(5, 5, 24, 24, "Личные сообщения", () -> p.show(p.active == null ? Page.FRIENDS : Page.CHAT), null);
    u.fill(5, 5, 24, 24, home ? Ui.ACCENT_DARK : Ui.ACCENT);
    u.icon("logo", 12, 12, Ui.WHITE);
    u.fill(10, 34, 14, 1, Ui.line);
    int y = 40;
    var rows = p.chats().stream().filter(t -> t.pinned || t.unread > 0 && !t.muted).toList();
    for (var t : rows) {
      if (y > u.H - CARD - 66) break;
      boolean now = t == p.active && p.page == Page.CHAT;
      boolean over = u.hit(5, y, 24, 24, t.name, () -> p.choose(t.name), () -> p.chatMenu(t));
      int mark = now ? 20 : over ? 12 : t.unread > 0 ? 4 : 0;
      u.fill(0, y + 12 - mark / 2, 2, mark, Ui.strong);
      u.head(t.name, 5, y, 24);
      if (t.unread > 0) {
        int w = Math.max(11, Ui.width(t.unread > 99 ? "99+" : "" + t.unread) + 5);
        u.fill(31 - w - 1, y + 14, w + 2, 13, Ui.base);
        u.badge(31, y + 15, t.unread);
      }
      y += 30;
    }
    boolean add = u.hit(5, y, 24, 24, "Новое сообщение", p::openSwitch, null);
    u.fill(5, y, 24, 24, add ? Ui.GREEN : Ui.main);
    u.icon("plus", 12, y + 7, add ? Ui.WHITE : Ui.GREEN);
  }

  private void nav(String icon, String label, int y, boolean on, String count, Runnable run) {
    int x = RAIL + 6, w = left - RAIL - 12;
    boolean over = u.hit(x, y, w, 20, run);
    if (on || over) u.fill(x, y, w, 20, on ? Ui.selected : Ui.hover);
    u.icon(icon, x + 7, y + 5, on ? Ui.strong : Ui.muted);
    u.text(label, x + 27, y + 7, on || over ? Ui.strong : Ui.muted);
    if (!count.isEmpty()) u.text(count, x + w - 6 - Ui.width(count), y + 7, Ui.faint);
  }

  private void sidebar() {
    int x = RAIL, w = left - RAIL;
    u.fill(x, 0, w, u.H, Ui.base);
    u.fill(x, 0, 1, u.H, Ui.line);
    u.fill(left - 1, 0, 1, u.H, Ui.line);

    int start = TOP + 6 + 21 * 3 + 21, end = u.H - CARD - 8;
    var rows = p.chats();
    int rh = opts.compact ? 20 : 26, d = 16;
    side.update(rows.size() * rh - (end - start), u.dt);
    u.clip(x + 1, start, w - 2, end - start);
    int y = start - side.at();
    for (var t : rows) {
      if (y + rh > start && y < end) chatRow(t, x + 6, y, w - 12, rh, d);
      y += rh;
    }
    u.unclip();
    if (rows.isEmpty()) {
      u.paragraph("Здесь появятся переписки. Нажмите +, чтобы написать первому.", x + 13, start + 6, w - 26, Ui.faint);
    }
    u.bar(side, left - 5, start, end - start, false);

    // the header hides rows that scroll under it
    boolean find = u.hit(x + 6, 5, w - 12, 16, "", p::openSwitch, null);
    u.fill(x + 6, 5, w - 12, 16, find ? Ui.selected : Ui.raised);
    u.text(Ui.cut("Найти или написать", w - 24, false), x + 12, 9, Ui.muted);
    u.fill(x, TOP - 1, w, 1, Ui.line);
    long online = book.friends.stream().filter(Inbox::isOnline).count();
    nav("friends", "Друзья", TOP + 5, p.page == Page.FRIENDS, online > 0 ? "" + online : "", () -> p.show(Page.FRIENDS));
    nav("star", "Избранное", TOP + 26, p.page == Page.SAVED, "", () -> p.show(Page.SAVED));
    nav("archive", "Архив", TOP + 47, p.page == Page.ARCHIVE, "", () -> p.show(Page.ARCHIVE));
    u.text("Личные сообщения", x + 13, start - 14, Ui.muted);
    u.button("plus", left - 23, start - 19, Ui.muted, "Новое сообщение", p::openSwitch);

    // own card spans both columns, as in Discord
    int cy = u.H - CARD - 4, cw = left - 9;
    u.fill(0, cy - 4, left - 1, CARD + 8, Ui.base);
    u.fill(4, cy, cw, CARD, Ui.raised);
    u.frame(4, cy, cw, CARD, Ui.line);
    boolean me = u.hit(6, cy + 2, cw - 48, CARD - 4, "Сменить статус", p::statusMenu, p::statusMenu);
    if (me) u.fill(6, cy + 2, cw - 48, CARD - 4, Ui.selected);
    u.avatar(self(), 10, cy + 7, 16, me ? Ui.selected : Ui.raised);
    int room = cw - 32 - 40;
    u.text(Ui.cut(self(), room, false), 33, cy + 6, Ui.strong);
    u.text(Ui.cut(mc().getConnection() == null ? "Не на сервере" : opts.dnd ? "Не беспокоить" : "В сети", room, false), 33, cy + 17, Ui.muted);
    u.button(opts.sound ? "bell" : "mute", left - 42, cy + 7, opts.sound ? Ui.muted : Ui.RED,
        opts.sound ? "Выключить звук" : "Включить звук", () -> {
          opts.sound = !opts.sound;
          Store.save(BanChat.settings, opts);
        });
    u.button("settings", left - 24, cy + 7, Ui.muted, "Настройки", p::settings);
  }

  private void chatRow(ThreadData t, int x, int y, int w, int h, int d) {
    boolean on = t == p.active && p.page == Page.CHAT;
    boolean over = u.hit(x, y, w, h, "", () -> p.choose(t.name), () -> p.chatMenu(t));
    int bg = on ? Ui.selected : over ? Ui.hover : Ui.base;
    if (on || over) u.fill(x, y, w, h - 1, bg);
    int cy = y + (h - 1) / 2;
    u.avatar(t.name, x + 6, cy - d / 2, d, bg);
    int tx = x + 6 + d + 8, end = x + w - 5;
    if (t.unread > 0) end -= t.muted ? textRight("" + t.unread, end, cy - 3, Ui.faint) + 4 : u.badge(end, cy - 5, t.unread) + 4;
    else {
      if (t.pinned) {
        u.icon("pin", end - 11, cy - 5, Ui.faint);
        end -= 14;
      }
      if (t.muted) {
        u.icon("mute", end - 11, cy - 5, Ui.faint);
        end -= 14;
      }
    }
    boolean bright = on || over || t.unread > 0 && !t.muted;
    int color = bright ? Ui.strong : Ui.muted;
    String sub = opts.compact ? null : t.draft.isBlank() || on ? Presence.subtitle(t.name) : "Черновик: " + t.draft.replace('\n', ' ');
    u.text(Ui.cut(t.name, end - tx, false), tx, sub == null ? cy - 3 : cy - 9, color);
    if (sub != null) u.text(Ui.cut(sub, end - tx, false), tx, cy + 2, on || over ? Ui.muted : Ui.faint);
  }

  private int textRight(String s, int right, int y, int c) {
    int w = Ui.width(s);
    u.text(s, right - w, y, c);
    return w;
  }

  // ---------------- conversation header ----------------

  private void header(ThreadData t) {
    u.fill(left, 0, right - left, TOP, Ui.main);
    u.fill(left, TOP - 1, right - left, 1, Ui.line);
    int searchW = right - left > 420 ? 110 : 80, x = right - 6 - searchW;
    u.input(p.search, x, 5, searchW, 16, "Искать", () -> p.setFocused(p.search));
    if (!p.search.getValue().isEmpty()) u.button("close", x + searchW - 16, 5, Ui.muted, "Сбросить поиск", () -> {
      p.search.setValue("");
      p.focusMain();
    });
    x -= 21;
    if (u.W - left - 176 >= 300) {
      u.button("user", x, 5, opts.profile ? Ui.strong : Ui.muted, opts.profile ? "Скрыть профиль" : "Показать профиль", () -> {
        opts.profile = !opts.profile;
        Store.save(BanChat.settings, opts);
        p.resize(p.width, p.height);
      });
      x -= 18;
    }
    u.button("star", x, 5, p.stars ? Ui.YELLOW : Ui.muted, p.stars ? "Показать все сообщения" : "Избранные сообщения", () -> {
      p.stars = !p.stars;
      messages.reset();
    });
    x -= 18;
    u.button(t.muted ? "mute" : "bell", x, 5, t.muted ? Ui.RED : Ui.muted, t.muted ? "Включить уведомления" : "Отключить уведомления", () -> {
      t.muted = !t.muted;
      dirty = true;
    });
    x -= 18;
    boolean near = nearby(t.name);
    u.button("phone", x, 5, near ? Ui.muted : Ui.faint, near ? "Позвать в голосовую группу" : "Голос доступен, когда игрок рядом с вами", () -> invite(t.name));
    u.avatar(t.name, left + 8, 5, 16, Ui.main);
    int tx = left + 32, room = x - tx - 8;
    String name = Ui.cut(t.name, room, true);
    u.bold(name, tx, 9, Ui.strong);
    int sx = tx + Ui.width(name, true) + 8;
    if (x - sx > 50) u.text(Ui.cut(Presence.describe(t.name), x - sx - 8, false), sx, 9, Ui.muted);
    u.hit(left + 4, 3, Math.min(room + 24, 28 + Ui.width(name, true)), 20, "", null, () -> p.chatMenu(t));
  }

  private void empty() {
    int mid = (left + u.W) / 2;
    String s = "Выберите переписку или начните новую";
    u.text(s, mid - Ui.width(s) / 2, u.H / 2 - 20, Ui.muted);
    String b = "Новое сообщение";
    u.action(b, mid - (Ui.width(b) + 16) / 2, u.H / 2, 18, Ui.ACCENT, Ui.ACCENT_DARK, p::openSwitch);
  }

  // ---------------- composer ----------------

  private record Line(String text, int start, int end, int y, int h, int base) {}

  private List<Line> lines = List.of();
  private int textX, boxTop, boxBottom;

  private static boolean tall(String s) {
    return s.codePoints().anyMatch(Emoji::pack);
  }

  private List<Line> wrap(String value, int max) {
    List<Line> out = new ArrayList<>();
    int from = 0;
    for (String part : value.split("\n", -1)) {
      int before = out.size(), at = from;
      Ui.font().getSplitter().splitLines(part, max, Style.EMPTY, true, (style, a, b) -> {
        String s = part.substring(a, b);
        out.add(new Line(s, at + a, at + b, 0, tall(s) ? 16 : 11, tall(s) ? 4 : 1));
      });
      if (out.size() == before) out.add(new Line("", from, from, 0, 11, 1));
      from += part.length() + 1;
    }
    return out;
  }

  boolean inComposer(double x, double y) {
    return p.page == Page.CHAT && p.active != null && x >= left + 8 && x < textX + composerWidth() + 4 && y >= boxTop && y < boxBottom;
  }

  /** Text position under the mouse. */
  int indexAt(double x, double y) {
    if (lines.isEmpty()) return 0;
    Line hit = lines.getFirst();
    for (Line l : lines) if (y >= l.y) hit = l;
    return hit.start + Ui.font().getSplitter().plainIndexAtWidth(hit.text, Math.max(0, (int) Math.round(x - textX + 1)), Style.EMPTY);
  }

  private void composer(ThreadData t) {
    String draft = p.input.getValue();
    int max = composerWidth(), x = left + 8, w = right - left - 16;
    var all = wrap(draft, max);
    int cursor = p.field().cursor(), cur = 0;
    for (int i = 0; i < all.size(); i++) if (all.get(i).start <= cursor) cur = i;
    int n = Math.min(8, all.size()), first = Math.clamp(cur - n + 1, 0, all.size() - n);
    int h = 13;
    for (int i = first; i < first + n; i++) h += all.get(i).h;
    boxBottom = u.H - 8;
    boxTop = boxBottom - h;
    bottom = boxTop - 4;
    textX = x + 8;
    u.fill(left, bottom, right - left, u.H - bottom, Ui.main);
    boolean focus = p.input.isFocused();
    u.fill(x, boxTop, w, h, Ui.raised);
    u.frame(x, boxTop, w, h, focus ? Ui.selected : Ui.line);
    if (u.over(x, boxTop, w - 58, h)) u.g.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.IBEAM);
    int y = boxTop + 7;
    if (draft.isEmpty()) u.text(Ui.cut("Написать " + t.name, max, false), textX, y + 1, Ui.faint);
    List<Line> shown = new ArrayList<>();
    int anchor = ((ban.chat.mixin.SelectionAccess) p.field()).banChat$anchor();
    for (int i = first; i < first + n; i++) {
      Line l = all.get(i);
      shown.add(new Line(l.text, l.start, l.end, y, l.h, l.base));
      if (p.field().hasSelection()) {
        int a = Math.max(Math.min(anchor, cursor), l.start), b = Math.min(Math.max(anchor, cursor), l.end);
        if (a < b) {
          int from = Ui.width(l.text.substring(0, a - l.start));
          u.fill(textX + from, y, Ui.width(l.text.substring(0, b - l.start)) - from, l.h, Ui.SELECTION);
        }
      }
      u.text(l.text, textX, y + l.base, Ui.text);
      if (focus && i == cur && Ui.blink())
        u.fill(textX + Ui.width(l.text.substring(0, Math.clamp(cursor - l.start, 0, l.text.length()))), y + l.base - 1, 1, 10, Ui.strong);
      y += l.h;
    }
    lines = shown;
    int by = boxBottom - 20;
    u.button("smile", right - 47, by, p.popup == Popup.EMOJI ? Ui.YELLOW : Ui.muted, "Эмодзи и символы • Ctrl+E", p::toggleEmoji);
    u.button("place", right - 66, by, Ui.muted, "Вставить мои координаты", p::place);
    u.hit(right - 28, by, 16, 16, "", p::sendDraft, p::sendMenu);
    u.button("send", right - 28, by, draft.isBlank() ? Ui.faint : Ui.ACCENT, "Отправить • Enter. Правая кнопка — отложить", p::sendDraft);
    int used = draft.length() + book.command.length() + t.name.length() + 2;
    if (used > 215) {
      int parts = p.parts().size();
      String s = parts > 1 ? "Уйдёт частями: " + parts : "Осталось " + Math.max(0, 255 - used);
      int sw = Ui.width(s) + 8;
      u.fill(right - 10 - sw, boxTop - 12, sw, 12, Ui.raised);
      u.text(s, right - 6 - sw, boxTop - 9, parts > 5 ? Ui.RED : Ui.muted);
    }
  }

  private void suggestions() {
    var found = p.suggestions;
    if (found.isEmpty() || p.popup != Popup.NONE) return;
    int w = Math.min(260, right - left - 16), h = found.size() * 17 + 20, x = left + 8, y = boxTop - h - 3;
    u.g.nextStratum();
    u.box(x, y, w, h);
    u.text("Эмодзи по имени", x + 8, y + 6, Ui.muted);
    y += 17;
    for (int i = 0; i < found.size(); i++) {
      var s = found.get(i);
      boolean over = u.hit(x + 1, y, w - 2, 17, () -> p.complete(s));
      if (over || i == p.suggestion) u.fill(x + 3, y, w - 6, 17, Ui.selected);
      symbol(s.text(), x + 6, y, 18, 17);
      u.text(Ui.cut(":" + s.name() + ":", w - 40, false), x + 30, y + 5, i == p.suggestion ? Ui.strong : Ui.text);
      y += 17;
    }
  }

  // ---------------- messages ----------------

  /** {@code gap}: what stood in the message before this line, a line break, a space or nothing. */
  private record Row(FormattedCharSequence text, String plain, String gap, int h, int base, int k, boolean quote) {}

  private static final class Block {
    int key, h;
    long day;
    String clock, date;
    List<Row> rows;
  }

  private final Map<Message, Block> blocks = new WeakHashMap<>();

  /** Lays out a message once; repeated only when the width or text options change. */
  private Block block(Message m, int w) {
    int key = Objects.hash(w, opts.markdown, opts.jumbo, opts.mask, m.text);
    Block b = blocks.get(m);
    if (b != null && b.key == key) return b;
    b = new Block();
    b.key = key;
    var at = Instant.ofEpochMilli(m.time).atZone(ZoneId.systemDefault());
    b.day = at.toLocalDate().toEpochDay();
    b.clock = CLOCK.format(at);
    b.date = SHORT.format(at);
    b.rows = new ArrayList<>();
    String text = filtered(m.text).replace(" ↵ ", "\n").strip();
    long symbols = text.codePoints().filter(c -> !Character.isWhitespace(c)).count();
    boolean big = opts.jumbo && symbols > 0 && symbols <= 12 && text.codePoints().allMatch(c -> Character.isWhitespace(c) || Emoji.is(c));
    for (String line : text.split("\n", -1)) {
      boolean quote = line.startsWith("> ");
      var parts = Ui.font().split(Compose.render(quote ? line.substring(2) : line, opts.markdown), big ? w / 2 : quote ? w - 7 : w);
      if (parts.isEmpty()) parts = List.of(FormattedCharSequence.EMPTY);
      String whole = Compose.render(quote ? line.substring(2) : line, opts.markdown).getString(), gap = "\n";
      int pos = 0;
      for (var s : parts) {
        var plain = new StringBuilder();
        s.accept((i, style, cp) -> {
          plain.appendCodePoint(cp);
          return true;
        });
        boolean[] pack = {false};
        s.accept((i, style, cp) -> {
          pack[0] |= Emoji.pack(cp);
          return true;
        });
        int k = big ? 2 : 1;
        b.rows.add(new Row(s, plain.toString(), gap, (pack[0] ? 16 : 12) * k, (pack[0] ? 4 : 2) * k, k, quote));
        pos += plain.length();
        gap = pos < whole.length() && Character.isWhitespace(whole.charAt(pos)) ? " " : "";
        pos += gap.length();
      }
    }
    for (Row r : b.rows) b.h += r.h;
    blocks.put(m, b);
    return b;
  }

  private record Entry(Message m, Block b, boolean first, boolean day, boolean fresh, int h) {}

  private Object scene;
  private Message newest, toolbarFor;
  private int[] toolbar = {0, 0, 0, 0};

  private static String dayName(long day) {
    long today = LocalDate.now().toEpochDay();
    return day == today ? "Сегодня" : day == today - 1 ? "Вчера" : LONG.format(LocalDate.ofEpochDay(day));
  }

  // ---------------- selecting text ----------------

  /** A place between two characters of a message; {@code at} counts code points in the row. */
  record Spot(Message m, int row, int at) {}

  /** A line of text on screen. */
  private record Shown(Message m, int row, Row line, int x, int y) {}

  private Spot anchor, head;
  private boolean marking;
  private List<Shown> shown = List.of();
  /** The link under the mouse, and the one the button went down on. */
  private Runnable link, pressed;

  boolean marked() {
    return anchor != null && !anchor.equals(head);
  }

  void unmark() {
    anchor = head = null;
    marking = false;
    pressed = null;
  }

  private static float width(Row r, int from, int to) {
    float[] w = {0};
    int[] n = {0};
    r.text.accept((i, style, cp) -> {
      if (n[0] >= from && n[0] < to)
        w[0] += Ui.font().getSplitter().stringWidth(FormattedCharSequence.codepoint(cp, style)) * r.k;
      n[0]++;
      return true;
    });
    return w[0];
  }

  private Spot spot(double x, double y) {
    if (shown.isEmpty()) return null;
    Shown s = shown.getFirst();
    if (y < s.y) return new Spot(s.m, s.row, 0);
    for (Shown o : shown) if (o.y <= y) s = o;
    int n = s.line.plain.codePointCount(0, s.line.plain.length()), at = 0;
    float left = s.x;
    while (at < n) {
      float w = width(s.line, at, at + 1);
      if (x < left + w / 2) break;
      left += w;
      at++;
    }
    return new Spot(s.m, s.row, at);
  }

  /** Where a line of a message is on screen, for the client test. */
  double[] rowOf(Message m, int row) {
    for (Shown s : shown) if (s.m == m && s.row == row) return new double[] {s.x, s.y + s.line.h / 2.0};
    throw new IllegalStateException("not on screen");
  }

  /** The button went down over the messages. */
  boolean mark(double x, double y, boolean extend, boolean word) {
    if (x < left || x >= right - 6 || y < TOP || y >= bottom || p.page != Page.CHAT || p.active == null) return false;
    Spot s = spot(x, y);
    if (s == null) return false;
    pressed = extend || word ? null : link;
    if (word) {
      Row r = blocks.get(s.m).rows.get(s.row);
      int[] cp = r.plain.codePoints().toArray();
      int a = Math.min(s.at, cp.length), b = a;
      while (a > 0 && !Character.isWhitespace(cp[a - 1])) a--;
      while (b < cp.length && !Character.isWhitespace(cp[b])) b++;
      anchor = new Spot(s.m, s.row, a);
      head = new Spot(s.m, s.row, b);
      marking = false;
      return true;
    }
    if (!extend || anchor == null) anchor = s;
    head = s;
    marking = true;
    return true;
  }

  /** The button went up: a click that selected nothing opens the link it started on. */
  void markDone() {
    marking = false;
    Runnable open = pressed;
    pressed = null;
    if (open != null && !marked()) open.run();
  }

  /** Both ends in reading order, or null if nothing is selected any more. */
  private Spot[] range(ThreadData t) {
    if (!marked()) return null;
    int a = t.messages.indexOf(anchor.m), b = t.messages.indexOf(head.m);
    if (a < 0 || b < 0) return null;
    boolean forward = a != b ? a < b : anchor.row != head.row ? anchor.row < head.row : anchor.at < head.at;
    return forward ? new Spot[] {anchor, head} : new Spot[] {head, anchor};
  }

  /** Selected text; several messages get the time and author, as when copying from Discord. */
  String selection(ThreadData t) {
    Spot[] r = range(t);
    if (r == null) return "";
    int from = t.messages.indexOf(r[0].m), to = t.messages.indexOf(r[1].m);
    boolean many = from != to;
    String q = p.query();
    var out = new StringBuilder();
    for (int i = from; i <= to; i++) {
      Message m = t.messages.get(i);
      if (p.stars && !m.star || !q.isEmpty() && !Inbox.contains(m.text, q)) continue;
      Block b = blocks.get(m);
      if (b == null) continue;
      if (out.length() > 0) out.append('\n');
      if (many) out.append('[').append(b.date).append(' ').append(b.clock).append("] ").append(m.out ? self() : t.name).append(": ");
      int first = m == r[0].m ? r[0].row : 0, last = m == r[1].m ? r[1].row : b.rows.size() - 1;
      for (int n = first; n <= last && n < b.rows.size(); n++) {
        Row row = b.rows.get(n);
        int size = row.plain.codePointCount(0, row.plain.length());
        int s = m == r[0].m && n == first ? Math.min(size, r[0].at) : 0, e = m == r[1].m && n == last ? Math.min(size, r[1].at) : size;
        if (n > first) out.append(row.gap);
        if (e > s) out.append(row.plain, row.plain.offsetByCodePoints(0, s), row.plain.offsetByCodePoints(0, e));
      }
    }
    return out.toString();
  }

  /** Paints the selected part of one line. */
  private void highlight(Spot[] range, int[] ends, int index, Message m, int n, Row r, int x, int y) {
    if (range == null || index < ends[0] || index > ends[1]) return;
    if (index == ends[0] && n < range[0].row || index == ends[1] && n > range[1].row) return;
    int size = r.plain.codePointCount(0, r.plain.length());
    boolean starts = index == ends[0] && n == range[0].row, stops = index == ends[1] && n == range[1].row;
    int a = starts ? Math.min(size, range[0].at) : 0, b = stops ? Math.min(size, range[1].at) : size;
    int from = Math.round(width(r, 0, a)), w = Math.round(width(r, a, b)) + (stops ? 0 : 3);
    u.fill(x + from, y, w, r.h, Ui.SELECTION);
  }

  private void messages(ThreadData t) {
    view = bottom - TOP;
    int w = right - left - GUTTER - 16;
    String q = p.query();
    boolean filter = p.stars || !q.isEmpty();
    long today = LocalDate.now().toEpochDay();

    List<Entry> all = new ArrayList<>(t.messages.size());
    int total = 6, grown = 0;
    boolean after = false;
    Message prev = null;
    Block prevBlock = null;
    for (Message m : t.messages) {
      if (p.stars && !m.star || !q.isEmpty() && !Inbox.contains(m.text, q)) continue;
      Block b = block(m, w);
      boolean day = prev == null || prevBlock.day != b.day;
      boolean fresh = m == p.fresh && !filter;
      boolean first = day || fresh || filter || prev.out != m.out || m.time - prev.time > 420_000;
      int h = b.h + 2 + (first ? 18 : 0) + (day ? 20 : fresh ? 14 : 0) + (m.failed ? 12 : 0);
      all.add(new Entry(m, b, first, day, fresh, h));
      total += h;
      if (after) grown += h;
      if (m == newest) after = true;
      prev = m;
      prevBlock = b;
    }
    var waiting = filter ? List.<Queued>of() : outbox.stream().filter(o -> o.peer().equalsIgnoreCase(t.name)).toList();
    var held = filter ? List.<String>of() : t.later;
    total += (waiting.size() + held.size()) * 14;
    int intro = filter ? 0 : 104;
    total += intro;

    // keep the text in place when something arrives while reading older messages
    Object now = List.of(t.name, q, p.stars);
    if (now.equals(scene) && after && grown > 0 && messages.target > 4) {
      messages.max += grown;
      messages.target += grown;
      messages.pos += grown;
      if (p.fresh == null) {
        var last = all.getLast();
        if (!last.m.out) p.fresh = last.m;
      }
    }
    if (!now.equals(scene)) unmark();
    scene = now;
    newest = prev;
    if (p.jump != null) {
      int y = intro;
      for (Entry e : all) {
        if (e.m == p.jump) {
          messages.max = Math.max(0, total - view);
          messages.target = messages.pos = Math.clamp(total - y - e.h / 2 - view / 2, 0, messages.max);
          p.lit = p.jump;
          p.litAt = System.currentTimeMillis();
        }
        y += e.h;
      }
      p.jump = null;
    }
    messages.update(total - view, u.dt);

    u.clip(left, TOP, right - left, view);
    if (all.isEmpty() && filter) {
      String s = p.stars ? "В избранном пусто" : "Ничего не нашлось";
      u.text(s, (left + right - Ui.width(s)) / 2, TOP + view / 2 - 4, Ui.muted);
    }
    int y = bottom - total + messages.at();
    if (intro > 0 && y + intro > TOP) {
      int x = left + 8;
      u.head(t.name, x, y + 10, 40);
      u.big(t.name, x, y + 58, 2, Ui.strong);
      u.text(Ui.cut("Это начало вашей переписки с " + t.name + ".", right - x - 8, false), x, y + 80, Ui.muted);
    }
    y += intro;
    boolean keep = toolbarFor != null && u.over(toolbar[0], toolbar[1], toolbar[2], toolbar[3]);
    Message hovered = null;
    int hoveredY = 0;
    Spot[] range = range(t);
    int[] ends = range == null ? null : new int[] {t.messages.indexOf(range[0].m), t.messages.indexOf(range[1].m)};
    List<Shown> lines = new ArrayList<>();
    link = null;
    for (Entry e : all) {
      int top = y;
      y += e.h;
      if (y <= TOP || top >= bottom) continue;
      Message m = e.m;
      if (e.day || e.fresh) {
        int ly = top + (e.day ? 11 : 7);
        String s = e.day ? dayName(e.b.day) : "";
        int c = e.fresh ? Ui.RED : Ui.line, sw = s.isEmpty() ? 0 : Ui.width(s) + 12, mid = (left + right) / 2;
        u.fill(left + 8, ly, mid - sw / 2 - left - 8, 1, c);
        u.fill(mid + sw / 2, ly, right - 8 - mid - sw / 2, 1, c);
        if (!s.isEmpty()) u.text(s, mid - Ui.width(s) / 2, ly - 3, e.fresh ? Ui.RED : Ui.muted);
        if (e.fresh) {
          int tw = Ui.width("Новые") + 7;
          u.fill(right - 8 - tw, ly - 5, tw, 11, Ui.RED);
          u.text("Новые", right - 4 - tw, ly - 3, Ui.WHITE);
        }
        top += e.day ? 20 : 14;
      }
      int rowTop = e.first ? top + 5 : top, rowH = y - rowTop;
      boolean over = u.hit(left, rowTop, right - left - 6, rowH, "", null, () -> p.messageMenu(t, m));
      if (keep ? m == toolbarFor : over) {
        hovered = m;
        hoveredY = rowTop;
        u.fill(left, rowTop, right - left, rowH, Ui.hover);
      }
      if (m == p.lit) {
        long age = System.currentTimeMillis() - p.litAt;
        if (age < 1600) {
          u.fill(left, rowTop, right - left, rowH, (int) (70 * (1 - age / 1600.0)) + 1 << 24 | Ui.YELLOW);
          u.fill(left, rowTop, 2, rowH, Ui.YELLOW);
        } else p.lit = null;
      }
      int x = left + GUTTER, ty = top + 1;
      if (e.first) {
        String author = m.out ? self() : t.name;
        u.head(author, left + 9, top + 7, 24);
        u.bold(author, x, top + 7, m.out ? 0xb9c0ff : Ui.strong);
        String when = e.b.day == today ? e.b.clock : e.b.day == today - 1 ? "вчера, " + e.b.clock : e.b.date + " " + e.b.clock;
        u.text(when, x + Ui.width(author, true) + 7, top + 7, Ui.faint);
        ty += 17;
      } else if (m == hovered) u.text(e.b.clock, left + 36 - Ui.width(e.b.clock), top + 3, Ui.faint);
      if (m.star) u.icon("star", right - 20, rowTop + 2, Ui.YELLOW);
      if (m.remind > 0) u.icon("clock", right - (m.star ? 34 : 20), rowTop + 2, Ui.ACCENT);
      boolean sending = m.pending && System.currentTimeMillis() - m.time < 3000;
      int color = m.failed ? Ui.RED : sending ? Ui.muted : Ui.text;
      int index = range == null ? 0 : t.messages.indexOf(m), n = 0;
      for (Row r : e.b.rows) {
        int rx = x;
        if (r.quote) {
          u.fill(x, ty, 2, r.h, Ui.faint);
          rx += 7;
        }
        highlight(range, ends, index, m, n, r, rx, ty);
        lines.add(new Shown(m, n++, r, rx, ty));
        if (over && u.my >= ty && u.my < ty + r.h && u.mx >= rx && u.mx < rx + width(r, 0, Integer.MAX_VALUE))
          u.g.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.IBEAM);
        if (r.k == 1) u.text(r.text, rx, ty + r.base, r.quote ? Ui.muted : color);
        else u.big(r.text, rx, ty + r.base, r.k, color);
        if (over && u.my >= ty && u.my < ty + r.h) link(r, rx, ty);
        ty += r.h;
      }
      if (m.failed) {
        String s = "Не доставлено.", again = "Отправить ещё раз";
        u.text(s, x, ty + 2, Ui.RED);
        int ax = x + Ui.width(s) + 6;
        boolean on = u.hit(ax, ty, Ui.width(again), 11, () -> p.retry(t, m));
        u.text(again, ax, ty + 2, on ? Ui.strong : Ui.LINK);
        String wait = "Когда зайдёт";
        int wx = ax + Ui.width(again) + 10;
        boolean hold = u.hit(wx, ty, Ui.width(wait), 11, "Отправить, как только игрок появится на сервере", () -> p.hold(t, m), null);
        u.text(wait, wx, ty + 2, hold ? Ui.strong : Ui.LINK);
      }
    }
    for (Queued o : waiting) {
      u.text(Ui.cut(o.text().replace(" ↵ ", " "), w - 80, false), left + GUTTER, y + 3, Ui.faint);
      u.icon("clock", left + 22, y + 1, Ui.faint);
      y += 14;
    }
    for (String s : held) {
      boolean over = u.hit(left, y, right - left - 6, 14, "Уйдёт, когда " + t.name + " зайдёт на сервер", () -> p.heldMenu(t, s), () -> p.heldMenu(t, s));
      if (over) u.fill(left, y, right - left, 14, Ui.hover);
      String mark = "ждёт входа";
      u.text(Ui.cut(s.replace(" ↵ ", " "), w - Ui.width(mark) - 12, false), left + GUTTER, y + 3, Ui.muted);
      u.icon("clock", left + 22, y + 1, Ui.YELLOW);
      textRight(mark, right - 12, y + 3, Ui.YELLOW);
      y += 14;
    }
    shown = lines;
    if (marking) {
      if (u.my < TOP + 8) messages.wheel(u.dt * 500);
      if (u.my > bottom - 8) messages.wheel(-u.dt * 500);
      Spot s = spot(u.mx, u.my);
      if (s != null) head = s;
      hovered = null;
    }
    toolbarFor = hovered;
    if (hovered != null) toolbar(t, hovered, hoveredY);
    u.bar(messages, right - 5, TOP + 2, view - 4, true);
    u.unclip();
    if (messages.target > view / 2) jumpBar(t);
  }

  /** Makes the link under the mouse clickable. */
  private void link(Row r, int x, int y) {
    float[] at = {x};
    ClickEvent[] found = {null};
    r.text.accept((i, style, cp) -> {
      float w = Ui.font().getSplitter().stringWidth(FormattedCharSequence.codepoint(cp, style)) * r.k;
      if (u.mx >= at[0] && u.mx < at[0] + w) found[0] = style.getClickEvent();
      at[0] += w;
      return true;
    });
    if (found[0] instanceof ClickEvent.OpenUrl open) {
      u.hit((int) u.mx - 1, y, 3, r.h, open.uri().toString(), null, null);
      link = () -> p.link(open.uri());
    }
    if (found[0] instanceof ClickEvent.CopyToClipboard place) {
      u.hit((int) u.mx - 1, y, 3, r.h, distance(place.value()), null, null);
      link = () -> p.copy(place.value().replaceAll("[\\[\\]]|,.*", ""));
    }
    if (link != null) u.g.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND);
  }

  /** "127 блоков отсюда, северо-восток", if the place is in the same world. */
  static String distance(String place) {
    String copy = "Нажмите, чтобы скопировать координаты";
    var me = mc().player;
    if (me == null) return copy;
    int comma = place.indexOf(',');
    if (comma > 0 && !place.substring(comma + 2, place.length() - 1).equals(Inbox.world())) return copy;
    String[] n = (comma > 0 ? place.substring(0, comma) : place).replaceAll("[\\[\\]]", "").split(" ");
    double dx = Integer.parseInt(n[0]) + .5 - me.getX(), dz = Integer.parseInt(n[2]) + .5 - me.getZ();
    String[] sides = {"юг", "юго-запад", "запад", "северо-запад", "север", "северо-восток", "восток", "юго-восток"};
    long blocks = Math.round(Math.hypot(dx, dz));
    if (blocks < 2) return "Вы уже здесь. " + copy;
    int side = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(-dx, dz)) / 45), 8);
    return "Расстояние: " + blocks + ", " + sides[side] + ". " + copy;
  }

  private void toolbar(ThreadData t, Message m, int rowTop) {
    boolean filter = p.stars || !p.query().isEmpty();
    int n = filter ? 5 : 4, w = n * 17 + 1, x = right - 14 - w, y = Math.clamp(rowTop - 9, TOP + 1, Math.max(TOP + 1, bottom - 19));
    toolbar = new int[] {x, y, w, 18};
    u.fill(x, y, w, 18, Ui.raised);
    u.frame(x, y, w, 18, Ui.line);
    x++;
    if (filter) {
      u.button("down", x, y + 1, Ui.muted, "Показать в переписке", () -> {
        p.stars = false;
        p.search.setValue("");
        p.jump = m;
        p.focusMain();
      });
      x += 17;
    }
    u.button("quote", x, y + 1, Ui.muted, "Ответить с цитатой", () -> p.quote(m));
    u.button("copy", x + 17, y + 1, Ui.muted, "Копировать", () -> p.copy(m.text.replace(" ↵ ", "\n")));
    u.button("star", x + 34, y + 1, m.star ? Ui.YELLOW : Ui.muted, m.star ? "Убрать из избранного" : "В избранное", () -> {
      m.star = !m.star;
      dirty = true;
    });
    u.button("dots", x + 51, y + 1, Ui.muted, "Ещё", () -> p.messageMenu(t, m));
  }

  private void jumpBar(ThreadData t) {
    int x = left + 8, w = right - left - 16, y = bottom - 15;
    boolean over = u.hit(x, y, w, 15, () -> messages.target = 0);
    int c = t.unread > 0 ? Ui.ACCENT : Ui.raised;
    u.fill(x, y, w, 15, over ? t.unread > 0 ? Ui.ACCENT_DARK : Ui.selected : c);
    String s = t.unread > 0 ? "Новых сообщений: " + t.unread : "Вы читаете старые сообщения", go = "К последним";
    int ink = t.unread > 0 ? Ui.WHITE : Ui.text;
    u.text(Ui.cut(s, w - 100, false), x + 8, y + 4, ink);
    u.text(go, x + w - 23 - Ui.width(go), y + 4, ink);
    u.icon("down", x + w - 18, y + 2, ink);
  }

  // ---------------- profile ----------------

  private void profile(ThreadData t) {
    int x = right, w = u.W - right;
    u.fill(x, 0, w, u.H, Ui.base);
    u.fill(x, 0, 1, u.H, Ui.line);
    u.fill(x + 1, 0, w - 1, 46, Icons.tint(t.name));
    u.fill(x + 9, 19, 54, 54, Ui.base);
    u.avatar(t.name, x + 12, 22, 48, Ui.base);
    boolean friend = Presence.friend(t.name);
    if (friend) {
      int fw = Ui.width("Друг") + 10;
      u.fill(x + w - 10 - fw, 54, fw, 14, Ui.GREEN);
      u.text("Друг", x + w - 5 - fw, 58, Ui.WHITE);
    }
    int y = 82, iw = w - 24, ix = x + 12;
    if (Ui.width(t.name) * 2 <= iw) {
      u.big(t.name, ix, y, 2, Ui.strong);
      y += 22;
    } else {
      u.bold(Ui.cut(t.name, iw, true), ix, y, Ui.strong);
      y += 14;
    }
    y += u.paragraph(Presence.describe(t.name), ix, y, iw, Ui.muted) + 7;

    int cardTop = y;
    List<String[]> facts = new ArrayList<>();
    if (!t.messages.isEmpty()) {
      facts.add(new String[] {"Первое сообщение", LONG.format(Instant.ofEpochMilli(t.messages.getFirst().time).atZone(ZoneId.systemDefault()))});
      facts.add(new String[] {"Сообщений", t.messages.size() + ", ваших " + t.messages.stream().filter(m -> m.out).count()});
    }
    int h = facts.size() * 27 + 46;
    u.fill(ix - 4, cardTop, iw + 8, h, Ui.raised);
    u.frame(ix - 4, cardTop, iw + 8, h, Ui.line);
    y += 7;
    for (var f : facts) {
      u.text(f[0], ix + 4, y, Ui.muted);
      u.text(Ui.cut(f[1], iw - 8, false), ix + 4, y + 11, Ui.text);
      y += 27;
    }
    u.text("Заметка", ix + 4, y, Ui.muted);
    u.input(p.note, ix + 3, y + 12, iw - 6, 18, "Видна только вам", () -> p.setFocused(p.note));
    y = cardTop + h + 6;

    y = option("phone", "Позвать в голос", nearby(t.name), x, y, w, () -> invite(t.name));
    y = option("pin", t.pinned ? "Открепить" : "Закрепить", true, x, y, w, () -> {
      t.pinned = !t.pinned;
      dirty = true;
    });
    y = option("eye", t.watch ? "Не сообщать о входе" : "Сообщить о входе", true, x, y, w, () -> {
      t.watch = !t.watch;
      dirty = true;
    });
    y = option("copy", "Копировать ник", true, x, y, w, () -> p.copy(t.name));
    option("archive", "Убрать в архив", true, x, y, w, () -> p.archive(t));
  }

  private int option(String icon, String label, boolean on, int x, int y, int w, Runnable run) {
    boolean over = u.hit(x + 8, y, w - 16, 18, on ? "" : "Игрок должен быть рядом с вами", run, null) && on;
    if (over) u.fill(x + 8, y, w - 16, 18, Ui.selected);
    u.icon(icon, x + 14, y + 4, on ? Ui.muted : Ui.faint);
    u.text(label, x + 32, y + 6, over ? Ui.strong : on ? Ui.text : Ui.faint);
    return y + 19;
  }

  // ---------------- friends and archive ----------------

  /** Starred messages of every chat. */
  private void saved() {
    int x = left + 12, w = u.W - left - 24, start = TOP + 50;
    var rows = p.saved();
    record Card(Saved s, List<FormattedCharSequence> lines, int h) {}
    List<Card> cards = new ArrayList<>();
    int total = 8;
    for (var s : rows) {
      var lines = Ui.font().split(Compose.render(filtered(s.message().text).replace(" ↵ ", " "), opts.markdown), w - 50);
      var card = new Card(s, lines.subList(0, Math.min(3, lines.size())), 24 + Math.min(3, lines.size()) * 14);
      cards.add(card);
      total += card.h;
    }
    list.update(total - (u.H - start), u.dt);
    u.clip(left, start, u.W - left, u.H - start);
    int y = start - list.at();
    for (Card c : cards) {
      if (y + c.h > start && y < u.H) {
        var t = c.s.thread();
        var m = c.s.message();
        boolean over = u.hit(x - 6, y, w + 6, c.h, "", () -> p.openAt(t, m), () -> p.messageMenu(t, m));
        if (over) u.fill(x - 6, y + 1, w + 6, c.h - 1, Ui.selected);
        u.fill(x, y, w - 6, 1, Ui.line);
        String who = m.out ? self() : t.name;
        u.head(who, x, y + 6, 24);
        u.bold(who, x + 34, y + 6, Ui.strong);
        String when = (m.out ? "для " + t.name + ", " : "") + LONG.format(Instant.ofEpochMilli(m.time).atZone(ZoneId.systemDefault()));
        u.text(when, x + 41 + Ui.width(who, true), y + 6, Ui.muted);
        for (int i = 0; i < c.lines.size(); i++) u.text(c.lines.get(i), x + 34, y + 20 + i * 14, Ui.text);
      }
      y += c.h;
    }
    u.unclip();
    u.bar(list, u.W - 5, start, u.H - start - 2, false);
    if (rows.isEmpty()) {
      String s = p.query().isEmpty() ? "Отмечайте важное звёздочкой, и оно появится здесь" : "Ничего не нашлось";
      u.text(s, (left + u.W - Ui.width(s)) / 2, (u.H + start) / 2 - 10, Ui.muted);
    }
    u.icon("star", x, 8, Ui.muted);
    u.bold("Избранное", x + 18, 9, Ui.strong);
    u.fill(left, TOP - 1, u.W - left, 1, Ui.line);
    u.input(p.search, x, TOP + 7, w, 18, "Поиск по тексту и нику", () -> p.setFocused(p.search));
    u.icon("search", x + w - 17, TOP + 10, Ui.muted);
    u.text("Сообщений — " + rows.size(), x, TOP + 36, Ui.muted);
  }

  private void people() {
    boolean archive = p.page == Page.ARCHIVE;
    int x = left + 12, w = u.W - left - 24;
    List<ThreadData> rows = archive ? p.archived()
        : p.friends().stream().map(n -> book.threads.getOrDefault(n.toLowerCase(Locale.ROOT), new ThreadData(n))).toList();
    int start = TOP + 50, rh = 32;
    list.update(rows.size() * rh + 8 - (u.H - start), u.dt);
    u.clip(left, start, u.W - left, u.H - start);
    int y = start - list.at();
    for (var t : rows) {
      if (y + rh > start && y < u.H) person(t, x, y, w, rh);
      y += rh;
    }
    u.unclip();
    u.bar(list, u.W - 5, start, u.H - start - 2, false);
    if (rows.isEmpty()) {
      String s = !p.query().isEmpty() ? "Никого не нашлось" : archive ? "В архиве пусто"
          : p.friendsTab == 2 ? "На сервере больше никого не видно"
          : book.friends.isEmpty() ? "Список друзей появится после ответа сервера на /friend list" : "Сейчас никого из друзей нет в сети";
      var lines = Ui.font().split(Ui.styled(s, false), w - 20);
      for (int i = 0; i < lines.size(); i++)
        u.text(lines.get(i), (left + u.W - Ui.font().width(lines.get(i))) / 2, (u.H + start) / 2 - 10 + i * 12, Ui.muted);
    }

    u.icon(archive ? "archive" : "friends", x, 8, Ui.muted);
    String title = archive ? "Архив" : "Друзья";
    u.bold(title, x + 18, 9, Ui.strong);
    int tx = x + 18 + Ui.width(title, true) + 10;
    if (!archive) {
      u.fill(tx, 7, 1, 12, Ui.line);
      tx += 8;
      String[] tabs = {"В сети", "Все", "На сервере"};
      for (int i = 0; i < tabs.length; i++) {
        int n = i, tw = Ui.width(tabs[i]) + 14;
        boolean on = p.friendsTab == i, over = u.hit(tx, 5, tw, 16, () -> {
          p.friendsTab = n;
          list.reset();
        });
        if (on || over) u.fill(tx, 5, tw, 16, on ? Ui.selected : Ui.hover);
        u.text(tabs[i], tx + 7, 9, on || over ? Ui.strong : Ui.muted);
        tx += tw + 4;
      }
      int bw = Ui.width("Написать") + 16;
      if (tx + bw + 8 < u.W) u.action("Написать", tx + 4, 5, 16, Ui.ACCENT, Ui.ACCENT_DARK, p::openSwitch);
    }
    u.fill(left, TOP - 1, u.W - left, 1, Ui.line);
    u.input(p.search, x, TOP + 7, w, 18, "Поиск по нику", () -> p.setFocused(p.search));
    u.icon("search", x + w - 17, TOP + 10, Ui.muted);
    String what = archive ? "Переписок" : p.friendsTab == 0 ? "В сети" : p.friendsTab == 1 ? "Всего друзей" : "Рядом в Tab";
    u.text(what + " — " + rows.size(), x, TOP + 36, Ui.muted);
  }

  private void person(ThreadData t, int x, int y, int w, int h) {
    boolean over = u.hit(x - 6, y, w + 6, h, "", () -> p.choose(t.name), () -> p.chatMenu(t));
    int bg = over ? Ui.selected : Ui.main;
    if (over) u.fill(x - 6, y + 1, w + 6, h - 1, bg);
    u.fill(x, y, w - 6, 1, Ui.line);
    u.avatar(t.name, x, y + 5, 24, bg);
    int end = x + w - 26;
    u.text(Ui.cut(t.name, end - x - 60, false), x + 34, y + 8, Ui.strong);
    String sub = Presence.subtitle(t.name);
    u.text(Ui.cut(sub == null ? "давно не видели" : sub, end - x - 60, false), x + 34, y + 19, Ui.muted);
    u.button("dots", end, y + 9, Ui.muted, "Ещё", () -> p.chatMenu(t));
    u.button("chat", end - 20, y + 9, Ui.muted, "Написать", () -> p.choose(t.name));
  }

  // ---------------- popups ----------------

  private void menu() {
    int w = 0, h = 8;
    for (Item i : p.menu) {
      if (i != null) w = Math.max(w, Ui.width(i.label()) + 44);
      h += i == null ? 7 : 18;
    }
    int x = Math.clamp(p.menuX, 4, Math.max(4, u.W - w - 6)), y = Math.clamp(p.menuY, 4, Math.max(4, u.H - h - 6));
    u.box(x, y, w, h);
    u.block(x, y, w, h, () -> {});
    y += 4;
    for (Item i : p.menu) {
      if (i == null) {
        u.fill(x + 6, y + 3, w - 12, 1, Ui.line);
        y += 7;
        continue;
      }
      boolean over = u.hit(x + 4, y, w - 8, 18, () -> p.run(i));
      if (over) u.fill(x + 4, y, w - 8, 18, i.danger() ? Ui.RED : Ui.ACCENT);
      int c = over ? Ui.WHITE : i.danger() ? 0xf2686a : Ui.text;
      u.text(i.label(), x + 11, y + 6, c);
      u.icon(i.icon(), x + w - 21, y + 4, c);
      y += 18;
    }
  }

  private void switcher() {
    u.fill(0, 0, u.W, u.H, 0xb0000000);
    var found = p.found();
    int w = Math.min(320, u.W - 40), h = 62 + Math.max(1, found.size()) * 22, x = (u.W - w) / 2, y = Math.max(20, u.H / 2 - 170);
    u.box(x, y, w, h);
    u.block(x, y, w, h, () -> {});
    u.input(p.pick, x + 10, y + 10, w - 20, 22, p.forward == null ? "Кому пишем?" : "Кому переслать?", () -> p.setFocused(p.pick));
    y += 38;
    if (found.isEmpty()) u.text(p.pick.getValue().isBlank() ? "Введите ник игрока" : "Такого ника не бывает: латиница, цифры и _, до 16", x + 14, y + 7, Ui.muted);
    for (int i = 0; i < found.size(); i++) {
      Found f = found.get(i);
      int n = i;
      boolean over = u.hit(x + 8, y, w - 16, 22, () -> p.pickFound(f));
      if (over && (u.mx != seenX || u.my != seenY)) p.chosen = n;
      if (i == p.chosen) u.fill(x + 8, y, w - 16, 22, Ui.selected);
      int bg = i == p.chosen ? Ui.selected : Ui.pop;
      u.avatar(f.name(), x + 13, y + 3, 16, bg);
      u.text(f.name(), x + 37, y + 8, i == p.chosen ? Ui.strong : Ui.text);
      int dx = x + 37 + Ui.width(f.name()) + 8;
      String d = Ui.cut(f.detail().replace(" ↵ ", " "), x + w - 14 - dx, false);
      if (f.message() != null) u.text(d, dx, y + 8, Ui.muted);
      else textRight(d, x + w - 14, y + 8, Ui.faint);
      y += 22;
    }
    seenX = u.mx;
    seenY = u.my;
    y += Math.max(0, found.isEmpty() ? 22 : 0);
    u.text(Ui.cut("↑↓ выбрать   Enter открыть   Esc закрыть", w - 24, false), x + 12, y + 8, Ui.faint);
  }

  private double seenX, seenY;

  /** Draws a symbol centred in a cell, shrinking it if it is too big. */
  private void symbol(String s, int x, int y, int w, int h) {
    int sw = Math.max(1, Ui.width(s) - 1);
    var glyph = Emoji.glyph(s);
    int gh = glyph == null ? 8 : glyph.height(), asc = glyph == null ? 7 : glyph.ascent();
    float k = Math.min(1, Math.min((w - 2f) / sw, (h - 2f) / gh));
    float gx = x + (w - sw * k) / 2, gy = y + (h - gh * k) / 2 + (asc - 7) * k;
    if (k == 1) {
      gx = Math.round(gx);
      gy = Math.round(gy);
    }
    u.g.pose().pushMatrix();
    u.g.pose().translate(gx, gy);
    u.g.pose().scale(k);
    u.text(s, 0, 0, Ui.WHITE);
    u.g.pose().popMatrix();
  }

  private void emoji() {
    int cell = 20, cols = 10, w = 24 + cols * cell + 12, h = Math.min(250, boxTop - TOP - 8);
    int x = Math.max(left + 4, right - w - 10), y = boxTop - h - 5;
    u.box(x, y, w, h);
    u.block(x, y, w, h, () -> {});
    // the button below stays usable, so the same click closes the panel
    u.hit(right - 47, boxBottom - 20, 16, 16, p::closePopup);
    u.input(p.pick, x + 6, y + 6, w - 12, 18, "Найти эмодзи по имени", () -> p.setFocused(p.pick));
    int top = y + 29, footer = 24, bodyH = h - 29 - footer, gx = x + 26;
    u.fill(x + 1, top, 22, h - 30, Ui.base);

    record Group(String title, List<Emoji.Symbol> symbols, boolean wide, int tab) {}
    List<Group> groups = new ArrayList<>();
    String q = p.pick.getValue();
    var tabs = Emoji.tabs();
    if (!q.isBlank()) groups.add(new Group("Результаты", Emoji.search(q, 200), false, -1));
    else {
      if (!opts.recent.isEmpty()) groups.add(new Group("Недавние", Emoji.recent(), false, -1));
      for (int i = 0; i < tabs.size(); i++) {
        var t = tabs.get(i);
        for (var s : t.sections())
          groups.add(new Group(s.title().isEmpty() || !t.pack() ? t.title() : t.title() + ": " + s.title(), s.symbols(), t.wide(), i));
      }
    }
    int[] starts = new int[tabs.size()];
    Arrays.fill(starts, -1);
    int total = 0;
    String title = "";
    for (var g : groups) {
      if (g.tab >= 0 && starts[g.tab] < 0) starts[g.tab] = total;
      int per = g.wide ? 2 : cols;
      total += (g.title.equals(title) ? 2 : 16) + Math.ceilDiv(g.symbols.size(), per) * cell;
      title = g.title;
    }
    emoji.update(total - bodyH + 4, u.dt);
    int now = -1;
    for (int i = 0; i < starts.length; i++) if (starts[i] >= 0 && starts[i] <= emoji.pos + 8) now = i;

    Emoji.Symbol hovered = null;
    u.clip(x + 23, top, w - 24, bodyH);
    int cy = top - emoji.at();
    title = "";
    for (var g : groups) {
      if (g.title.equals(title)) cy += 2;
      else {
        u.text(g.title, gx + 2, cy + 5, Ui.muted);
        cy += 16;
      }
      title = g.title;
      int per = g.wide ? 2 : cols, cw = cols * cell / per;
      for (int i = 0; i < g.symbols.size(); i++) {
        int sx = gx + i % per * cw, sy = cy + i / per * cell;
        if (sy + cell <= top || sy >= top + bodyH) continue;
        var s = g.symbols.get(i);
        if (u.hit(sx, sy, cw, cell, () -> p.insert(s.text()))) {
          hovered = s;
          u.fill(sx, sy, cw, cell, Ui.selected);
        }
        symbol(s.text(), sx, sy, cw, cell);
      }
      cy += Math.ceilDiv(g.symbols.size(), per) * cell;
    }
    if (!q.isBlank() && groups.getFirst().symbols.isEmpty()) u.text("Ничего не нашлось", gx + 2, top + 24, Ui.muted);
    u.unclip();
    u.bar(emoji, x + w - 6, top, bodyH, false);

    int step = Math.min(20, (h - 32) / Math.max(1, tabs.size()));
    for (int i = 0; i < tabs.size(); i++) {
      int to = starts[i], ty = top + 1 + i * step;
      boolean over = u.hit(x + 2, ty, 20, step, tabs.get(i).title(), () -> {
        p.pick.setValue("");
        emoji.max = Integer.MAX_VALUE;
        emoji.target = Math.max(0, to);
      }, null);
      if (over || i == now) u.fill(x + 2, ty, 20, step, Ui.selected);
      if (i == now) u.fill(x + 1, ty, 2, step, Ui.ACCENT);
      String icon = tabs.get(i).wide() ? "ツ" : tabs.get(i).icon();
      symbol(icon, x + 2, ty, 20, step);
    }
    u.fill(x + 23, y + h - footer, w - 24, footer - 1, Ui.raised);
    if (hovered != null) {
      int iw = Math.min(100, Math.max(18, Ui.width(hovered.text()) + 4));
      symbol(hovered.text(), x + 27, y + h - footer + 2, iw, 19);
      if (!hovered.name().isEmpty()) u.text(Ui.cut(":" + hovered.name() + ":", w - iw - 40, false), x + 31 + iw, y + h - 16, Ui.text);
    } else u.text(Ui.cut("Быстрый ввод: наберите :имя", w - 36, false), x + 30, y + h - 16, Ui.faint);
  }
}
