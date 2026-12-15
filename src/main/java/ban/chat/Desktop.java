package ban.chat;

import static ban.chat.BanChat.*;
import static ban.chat.Store.*;

import java.awt.*;
import java.awt.font.*;
import java.awt.geom.*;
import java.text.*;
import java.time.*;
import java.util.*;
import java.util.List;
import net.minecraft.client.gui.components.Whence;
import net.minecraft.network.chat.Component;

/** Chat window in a Discord look, rendered at native resolution. */
final class Desktop extends Canvas {
  static final int DIM = 0xb5bac1, DARK = 0x313338;
  final Inbox p;
  final int left, rail, bar;
  int bottom, smileX, smileY;

  Desktop(Inbox screen) {
    super(screen, "desktop");
    p = screen;
    rail = 72;
    left = rail + Math.clamp(W / 4, 220, 260);
    bar = 48;
    p.split = left / scale;
  }

  @Override
  int key() {
    return Objects.hash(
        p.active, p.mode, p.query, p.input.getValue(), p.field().cursor(),
        p.field().getSelectedText(), p.search.getCursorPosition(), p.getFocused(), p.popup,
        p.stars, p.scroll, p.offset, p.active == null ? 0 : p.active.messages.size(),
        book.threads.size(), p.symbols == null ? 0 : p.symbols.getX());
  }

  void icon(String id, int cx, int cy, int size, int color, String tip, Runnable click) {
    icon(id, cx, cy, size, color, 0xdbdee1, tip, click);
  }

  void avatar(String name, int xx, int yy, int d, boolean status) {
    avatar(name, xx, yy, d);
    if (status) {
      boolean on = online(name) || name.equalsIgnoreCase(self());
      int color = on ? 0x23a55a : PepeLand.elsewhere(name) ? 0xf0b232 : 0x80848e;
      int s = Math.max(10, d * 3 / 10), bx = xx + d - s + 3, by = yy + d - s + 3;
      fill(bx - 3, by - 3, s + 6, s + 6, (s + 6) / 2, statusBg);
      fill(bx, by, s, s, s / 2, color);
    }
  }

  int statusBg = 0x2b2d31;

  @Override
  void draw() {
    fill(0, 0, W, H, 0, DARK);
    sidebar();
    ThreadData t = p.active;
    if (t == null) {
      int mid = (W + left) / 2;
      String title = "Выберите, кому хотели бы написать";
      int w = width(title, -14) + 28;
      fill(mid - w / 2, H / 2 - 16, w, 32, 4, 0x5865f2);
      label(title, mid - width(title, -14) / 2, H / 2 + 5, -14, WHITE);
      hit(mid - w / 2, H / 2 - 16, w, 32, "Новый диалог", p::newChat, null);
    } else {
      header(t);
      editor(t);
      messages(t);
    }
    if (p.symbols != null) symbolsFrame();
    else if (t != null && p.popup.equals("menu")) menu(t);
  }

  // ---------------- sidebar ----------------

  void sidebar() {
    int start = bar;
    fill(0, 0, rail, H, 0, 0x1e1f22);
    fill(rail, 0, left - rail, H, 0, 0x2b2d31);
    // home button
    boolean home = hit(12, 12, 48, 48, "Личные сообщения", () -> {
      p.mode = 0;
      p.search.setValue("");
    }, null);
    fill(12, 12, 48, 48, 16, 0x5865f2);
    fill(-4, 20, 8, 32, 4, WHITE);
    DesktopIcon.draw(g, "discord", 36, 36, 28, WHITE);
    fill(24, 70, 24, 2, 1, 0x35363c);
    int ry = 82;
    for (var thread : book.threads.values().stream()
        .filter(a -> a.unread > 0 || a.pinned)
        .sorted(Comparator.comparingLong(ThreadData::last).reversed())
        .toList()) {
      if (ry > H - 120) break;
      boolean over = hit(12, ry, 48, 48, thread.name, () -> p.choose(thread.name), null);
      if (over || thread == p.active) fill(-4, ry + (over ? 12 : 4), 8, over ? 24 : 40, 4, WHITE);
      else if (thread.unread > 0) fill(-4, ry + 20, 8, 8, 4, WHITE);
      avatar(thread.name, 12, ry, 48);
      if (thread.unread > 0) {
        statusBg = 0x1e1f22;
        badgeRing(60, ry + 42, thread.unread);
      }
      ry += 56;
    }
    boolean add = hit(12, ry, 48, 48, "Новый диалог", p::newChat, null);
    fill(12, ry, 48, 48, add ? 16 : 24, add ? 0x23a55a : DARK);
    DesktopIcon.draw(g, "plus", 36, ry + 24, 24, add ? WHITE : 0x23a55a);
    boolean arch = hit(12, ry + 56, 48, 48, "Архив", p::archive, null);
    fill(12, ry + 56, 48, 48, arch || p.mode == 2 ? 16 : 24, arch || p.mode == 2 ? 0x5865f2 : DARK);
    DesktopIcon.draw(g, "archive", 36, ry + 80, 22, arch || p.mode == 2 ? WHITE : DIM);
    statusBg = 0x2b2d31;

    // search bar
    fill(rail, 0, left - rail, bar, 0, 0x2b2d31);
    line(rail, bar - 1, left, bar - 1, 0x1f2023);
    int sx = rail + 10, sy = 10, sw = left - rail - 20;
    fill(sx, sy, sw, 28, 4, 0x1e1f22);
    searchText(sx + 8, sy + 19, sw - 16, 13, 0x949ba4, 0xdbdee1, p.mode == 1 ? "Ник игрока" : "Найти или начать беседу");
    hit(sx, sy, sw, 28, "", () -> focusSearch(sx + 8, 13), null);

    int iy = bar + 8;
    boolean f = hit(rail + 8, iy, left - rail - 16, 42, "", p::newChat, null);
    if (f || p.mode == 1) fill(rail + 8, iy, left - rail - 16, 42, 4, p.mode == 1 ? 0x404249 : 0x35373c);
    DesktopIcon.draw(g, "friends", rail + 30, iy + 21, 22, p.mode == 1 ? WHITE : DIM);
    label("Игроки онлайн", rail + 56, iy + 26, -15, p.mode == 1 ? WHITE : DIM);
    iy += 44;
    boolean fr = hit(rail + 8, iy, left - rail - 16, 42, "", p::friends, null);
    if (fr || p.mode == 3) fill(rail + 8, iy, left - rail - 16, 42, 4, p.mode == 3 ? 0x404249 : 0x35373c);
    DesktopIcon.draw(g, "user", rail + 30, iy + 21, 21, p.mode == 3 ? WHITE : DIM);
    label("Друзья", rail + 56, iy + 26, -15, p.mode == 3 ? WHITE : DIM);
    iy += 44;
    boolean a = hit(rail + 8, iy, left - rail - 16, 42, "", p::archive, null);
    if (a || p.mode == 2) fill(rail + 8, iy, left - rail - 16, 42, 4, p.mode == 2 ? 0x404249 : 0x35373c);
    DesktopIcon.draw(g, "inbox", rail + 30, iy + 21, 21, p.mode == 2 ? WHITE : DIM);
    label("Архив", rail + 56, iy + 26, -15, p.mode == 2 ? WHITE : DIM);
    iy += 58;
    label(p.mode == 1 ? "В СЕТИ" : p.mode == 2 ? "АРХИВ" : p.mode == 3 ? "ДРУЗЬЯ — " + book.friends.size() : "ЛИЧНЫЕ СООБЩЕНИЯ", rail + 18, iy, -12, 0x949ba4);
    icon("plus", left - 22, iy - 4, 16, DIM, "Создать ЛС", p::newChat);
    start = iy + 10;


    List<ThreadData> rows = p.rows();
    int rh = (opts.compact ? 36 : 44);
    int count = Math.max(1, (H - start - 60) / rh);
    p.offset = Math.clamp(p.offset, 0, Math.max(0, rows.size() - count));
    Shape clip = g.getClip();
    g.clipRect(rail, start, left - rail, H - start - 60);
    for (int i = p.offset; i < Math.min(rows.size(), p.offset + count + 1); i++) {
      ThreadData t = rows.get(i);
      int yy = start + (i - p.offset) * rh, cy = yy + rh / 2;
      boolean chosen = p.active != null && t.name.equalsIgnoreCase(p.active.name) && p.mode != 1;
      boolean hover = hit(rail, yy, left - rail, rh, "", () -> p.select(t), () -> {
        if (p.mode != 1 && book.threads.containsValue(t)) {
          t.pinned = !t.pinned;
          dirty = true;
        }
      });
      if (chosen || hover) fill(rail + 8, yy + 1, left - rail - 16, rh - 2, 4, chosen ? 0x404249 : 0x35373c);
      int d = opts.compact ? 24 : 32;
      avatar(t.name, rail + 16, cy - d / 2, d, true);
      boolean friend = Presence.friend(t.name);
      int nameColor = friend
          ? (chosen || hover || t.unread > 0 ? 0x57f287 : 0x3ba55c)
          : chosen || t.unread > 0 ? WHITE : hover ? 0xdbdee1 : 0x949ba4;
      String sub = p.mode == 1 ? "в сети" : Presence.subtitle(t.name);
      label(cut(t.name, 15, left - rail - 100), rail + 26 + d, cy + (sub == null || opts.compact ? 5 : -2), 15, nameColor);
      if (sub != null && !opts.compact)
        label(cut(sub, 12, left - rail - 70 - d), rail + 26 + d, cy + 14, 12, chosen || hover ? 0x80848e : 0x6d6f78);
      if (t.unread > 0) badge(left - 18, cy, t.unread, 0xf23f43);
      else if (t.pinned) DesktopIcon.draw(g, "pin", left - 28, cy, 15, 0x949ba4);
    }
    g.setClip(clip);
    if (rows.isEmpty())
      label(p.mode == 1 ? "Введите ник игрока" : p.mode == 3 ? "Список друзей ещё не загружен" : "Здесь пока пусто", rail + 22, start + 30, 14, 0x949ba4);
    fill(rail, H - 60, left - rail, 60, 0, 0x232428);
    boolean me = hit(rail + 8, H - 52, left - rail - 120, 44, "", null, null);
    if (me) fill(rail + 8, H - 52, left - rail - 120, 44, 4, 0x3d3e45);
    statusBg = me ? 0x3d3e45 : 0x232428;
    avatar(self(), rail + 14, H - 46, 32, true);
    statusBg = 0x2b2d31;
    label(cut(self(), -14, left - rail - 180), rail + 54, H - 32, -14, WHITE);
    label("В сети", rail + 54, H - 15, 12, 0xb5bac1);
    icon(opts.sound ? "bell" : "mute", left - 92, H - 30, 20, DIM, opts.sound ? "Выключить звук" : "Включить звук", () -> {
      opts.sound = !opts.sound;
      Store.save(BanChat.settings, opts);
    });
    icon("inbox", left - 58, H - 30, 20, DIM, "Архив", p::archive);
    icon("settings", left - 24, H - 30, 20, DIM, "Настройки", p::settings);
  }

  void badgeRing(int right, int cy, int count) {
    String s = count > 99 ? "99+" : "" + count;
    int w = Math.max(16, width(s, -11) + 8);
    fill(right - w - 4, cy - 12, w + 8, 24, 12, 0x1e1f22);
    badge(right, cy, count, 0xf23f43);
  }

  void searchText(int sx, int base, int max, int size, int hint, int ink, String placeholder) {
    String s = p.query;
    if (s.isEmpty()) label(cut(placeholder, size, max), sx, base, size, hint);
    else label(cut(s, size, max), sx, base, size, ink);
    if (p.search.isFocused()) {
      int pos = Math.min(p.search.getCursorPosition(), s.length());
      int cx = sx + Math.min(max, width(s.substring(0, pos), size));
      line(cx, base - size + 1, cx, base + 3, 0xdbdee1);
    }
  }

  void focusSearch(int sx, int size) {
    p.setFocused(p.search);
    String s = p.query;
    int closest = 0;
    while (closest < s.length() && width(s.substring(0, closest + 1), size) < x - sx) closest++;
    p.search.moveCursorTo(closest, false);
  }

  // ---------------- header ----------------

  void header(ThreadData t) {
    int cy = bar / 2;
    String status = p.presence(t.name);
    fill(left, 0, W - left, bar, 0, DARK);
    line(left, bar - 1, W, bar - 1, 0x26272b);
    statusBg = DARK;
    avatar(t.name, left + 16, cy - 12, 24, true);
    statusBg = 0x2b2d31;
    label(cut(t.name, -16, W - left - 380), left + 50, cy + 6, -16, 0xf2f3f5);
    int nx = left + 60 + width(cut(t.name, -16, W - left - 380), -16);
    label(cut(status, 13, W - nx - 200), nx, cy + 5, 13, 0x949ba4);
    icon("phone", W - 150, cy, 21, DIM, nearby(t.name) ? "Пригласить в голосовую группу" : "Игрок должен быть рядом в этом мире", () -> invite(t.name));
    icon("pin", W - 112, cy, 21, p.stars ? WHITE : DIM, p.stars ? "Все сообщения" : "Избранные сообщения", () -> {
      p.stars = !p.stars;
      p.scroll = 0;
    });
    icon("search", W - 74, cy, 21, DIM, "Поиск", () -> p.setFocused(p.search));
    icon("dots", W - 36, cy, 21, p.popup.equals("menu") ? WHITE : DIM, "Ещё", () -> p.toggle("menu"));

    hit(left + 8, 4, Math.min(260, W - left - 400), bar - 8, "Обновить скин", () -> {
      if (opts.heads) heads.refresh(t.name);
    }, null);
  }

  // ---------------- message editor ----------------

  record Row(TextLayout line, int start, int end) {}

  List<Row> wrap(String raw, int size, int max, boolean md) {
    List<Row> lines = new ArrayList<>();
    int pos = 0;
    for (String part : raw.split("\n", -1)) {
      Component c = md ? Compose.render(part, opts.markdown) : Component.literal(part);
      String value = c.getString();
      AttributedString attr = new AttributedString(value.isEmpty() ? " " : value);
      attr.addAttribute(TextAttribute.FONT, face(size));
      if (md) {
        int[] at = {0};
        c.visit((style, str) -> {
          int a = at[0], b = a + str.length();
          at[0] = b;
          if (b > a) {
            Font f = face(style.isBold() ? -size : size);
            if (style.isItalic()) f = f.deriveFont(Font.ITALIC);
            attr.addAttribute(TextAttribute.FONT, f, a, b);
            if (style.isUnderlined()) attr.addAttribute(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON, a, b);
            if (style.isStrikethrough()) attr.addAttribute(TextAttribute.STRIKETHROUGH, true, a, b);
            if (style.getColor() != null)
              attr.addAttribute(TextAttribute.FOREGROUND, new Color(0x70d8fc), a, b);
          }
          return Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
      }
      for (int i = 0; i < value.length(); ) {
        int cp = value.codePointAt(i), n = i + Character.charCount(cp);
        if (!NORMAL.canDisplay(cp)) attr.addAttribute(TextAttribute.FONT, new Font("Dialog", 0, size), i, n);
        i = n;
      }
      var measure = new LineBreakMeasurer(attr.getIterator(), g.getFontRenderContext());
      do {
        int begin = measure.getPosition();
        var layout = measure.nextLayout(Math.max(50, max));
        lines.add(new Row(layout, pos + begin, pos + Math.min(value.length(), measure.getPosition())));
      } while (measure.getPosition() < value.length());
      pos += part.length() + 1;
    }
    return lines;
  }

  void editor(ThreadData t) {
    int xx = left + 32, end = W - 100;
    String draft = p.input.getValue();
    var lines = wrap(draft, 15, end - xx, false);
    int cursor = p.field().cursor(), cur = 0;
    for (int i = 0; i < lines.size(); i++) if (lines.get(i).start <= cursor) cur = i;
    int n = Math.min(6, lines.size()), first = Math.max(0, cur - n + 1);
    int h = 46 + (n - 1) * 20;
    bottom = H - h - 24;
    fill(left + 16, bottom, W - left - 32, h, 8, 0x383a40);
    int yy = bottom + 28;
    if (draft.isEmpty())
      label(cut("Написать @" + t.name, 15, end - xx), xx, yy, 15, 0x6d6f78);
    for (int i = first; i < first + n; i++) {
      Row row = lines.get(i);
      int base = yy + (i - first) * 20;
      if (p.input.isFocused() && p.field().hasSelection()) {
        int anchor = ((ban.chat.mixin.SelectionAccess) p.field()).banChat$anchor();
        int a = Math.max(Math.min(anchor, cursor), row.start), b = Math.min(Math.max(anchor, cursor), row.end);
        if (a < b) {
          g.setColor(new Color(0x4765a6));
          g.fill(AffineTransform.getTranslateInstance(xx, base)
              .createTransformedShape(row.line.getLogicalHighlightShape(a - row.start, b - row.start)));
        }
      }
      g.setColor(new Color(0xdbdee1));
      row.line.draw(g, xx, base);
      if (p.input.isFocused() && i == cur) {
        int cx = xx + Math.round(row.line.getCaretInfo(TextHitInfo.leading(Math.clamp(cursor - row.start, 0, row.end - row.start)))[0]);
        line(cx, base - 14, cx, base + 4, 0xdbdee1);
      }
      hit(xx - 4, base - 16, end - xx + 8, 20, "", () -> {
        p.setFocused(p.input);
        int at = row.line.hitTestChar(x - xx, 0).getInsertionIndex();
        p.field().seekCursor(Whence.ABSOLUTE, Math.min(row.end, row.start + at));
      }, null);
    }
    int cy = bottom + h - 23;
    smileX = W - 76;
    smileY = cy;
    icon("smile", smileX, cy, 24, p.symbols != null ? 0xf0b232 : DIM, "Symbol Chat", () -> p.toggle("symbols"));
    boolean ready = !draft.isBlank();
    icon("send", W - 40, cy, 24, ready ? 0xdbdee1 : 0x6d6f78, "Отправить • Enter", p::sendDraft);
    hit(xx - 4, bottom, end - xx + 8, 8, "", () -> p.setFocused(p.input), null);
    int length = draft.replace("\n", " ↵ ").length() + book.command.length() + t.name.length() + 2;
    if (length > 220) {
      String rest = String.valueOf(255 - length);
      label(rest, W - 36 - width(rest, -11) / 2, bottom + 14, -11, length > 255 ? 0xf23f43 : 0x949ba4);
    }
  }

  // ---------------- messages ----------------

  void messages(ThreadData t) {
    int yy = bottom - 18 + p.scroll * 2, mid = (left + W) / 2;
    boolean filter = !p.query.isBlank() && !Inbox.contains(t.name, p.query) && p.mode != 1;
    Shape previous = g.getClip();
    g.clipRect(left + 1, bar, W - left - 1, bottom - bar);
    int visible = 0;
    for (int i = t.messages.size() - 1; i >= 0; i--) {
      Message m = t.messages.get(i);
      if (p.stars && !m.star || filter && !Inbox.contains(m.text, p.query)) continue;
      visible++;
      String date = Inbox.DATE.format(Instant.ofEpochMilli(m.time));
      boolean day = i == 0 || !date.equals(Inbox.DATE.format(Instant.ofEpochMilli(t.messages.get(i - 1).time)));
      boolean joined = !day && !filter && !p.stars && m.out == t.messages.get(i - 1).out
          && m.time - t.messages.get(i - 1).time < 420000;
      String stamp = Inbox.CLOCK.format(Instant.ofEpochMilli(m.time));
      int max = W - left - 110;
      var rows = wrap(filtered(m.text).replace(" ↵ ", "\n"), 15, max, true);
      int meta = width(stamp, 12) + (m.out ? 22 : 4) + (m.star ? 17 : 0);
      int lastWidth = (int) Math.ceil(rows.getLast().line.getAdvance());
      boolean inline = lastWidth + meta + 8 <= max;
      int w = W - left - 1;
      int h = rows.size() * 22 + (joined ? 2 : 26);
      boolean lastOfGroup = i == t.messages.size() - 1 || t.messages.get(i + 1).out != m.out;
      int a = left + 1;
      yy -= h;
      if (yy < bottom && yy + h >= bar) {
        boolean over = y >= bar && y < bottom && hit(a, yy, w, h, "", () -> {
          mc().keyboardHandler.setClipboard(m.text);
          status("Скопировано");
        }, () -> {
          m.star = !m.star;
          dirty = true;
        });
        int tx = a + 12, base = yy + 21;
        if (over) fill(a, yy, w, h, 0, 0x2e3035);
        tx = left + 72;
        base = yy + (joined ? 17 : 41);
        if (!joined) {
          String author = m.out ? self() : t.name;
          avatar(author, left + 16, yy + 6, 40);
          label(author, tx, yy + 20, -15, m.out ? 0xc9cdfb : 0xf2f3f5);
          label(dayLabel(date).equals("Сегодня") ? "Сегодня, в " + stamp : date + " " + stamp,
              tx + width(author, -15) + 8, yy + 20, 12, 0x949ba4);
        } else if (over) label(stamp, left + 20, yy + 16, 11, 0x949ba4);
        if (m.star || m.failed)
          DesktopIcon.draw(g, m.failed ? "close" : "star", W - 24, yy + (joined ? 12 : 16), 16, m.failed ? 0xf23f43 : 0xf0b232);
        if (m.failed) label("не доставлено", W - 40 - width("не доставлено", 12), yy + (joined ? 16 : 20), 12, 0xf23f43);

        g.setColor(new Color(0xdbdee1));
        for (Row row : rows) {
          row.line.draw(g, tx, base);
          base += 22;
        }
      }
      yy -= (joined ? 0 : 16);
      if (day) {
        yy -= 26;
        String label = dayLabel(date);
        int wid = width(label, -12);
        line(left + 16, yy + 13, mid - wid / 2 - 8, yy + 13, 0x3f4147);
        line(mid + wid / 2 + 8, yy + 13, W - 16, yy + 13, 0x3f4147);
        label(label, mid - wid / 2, yy + 17, -12, 0x949ba4);
      }
      if (yy < bar - 20) break;
    }
    if (visible > 0 && yy > bar + 150 && !filter && !p.stars) {
      int a = left + 16;
      avatar(t.name, a, yy - 150, 80);
      label(t.name, a, yy - 38, -28, WHITE);
      label("Это начало истории ваших личных сообщений с " + t.name + ".", a, yy - 12, 14, 0xb5bac1);
    }
    if (visible == 0) {
      String s = p.stars ? "Нет избранных сообщений" : filter ? "Ничего не найдено" : "Сообщений пока нет";
      int w = width(s, -14) + 32;
      fill(mid - w / 2, (bar + bottom) / 2 - 16, w, 32, 4, 0x2b2d31);
      label(s, mid - width(s, -14) / 2, (bar + bottom) / 2 + 5, -14, WHITE);
    }
    p.scroll = Math.clamp(p.scroll, 0, Math.max(0, p.scroll + (bar + 6 - yy) / 2));
    g.setClip(previous);
    if (p.scroll > 0) {
      int bx = W - 60, by = bottom - 58;
      g.setColor(new Color(0x40000000, true));
      g.fillOval(bx, by + 2, 44, 44);
      fill(bx, by, 44, 44, 22, 0x2b2d31);
      icon("down", bx + 22, by + 23, 22, DIM, "К последним", () -> p.scroll = 0);
    }
  }

  String dayLabel(String date) {
    return date.equals(Inbox.DATE.format(Instant.now())) ? "Сегодня" : date;
  }

  // ---------------- popups ----------------

  void symbolsFrame() {
    var s = p.symbols;
    int l = s.getX() * scale - 8, t = s.getY() * scale - 8;
    int w = s.getWidth() * scale + 16, h = s.getHeight() * scale + 16;
    g.setColor(new Color(0x50000000, true));
    g.fillRoundRect(l, t + 4, w, h, 18, 18);
    fill(l, t, w, h, 8, 0x2b2d31);
    stroke(l, t, w, h, 8, 0x1e1f22);
  }

  void menu(ThreadData t) {
    record Item(String icon, String label, boolean danger, Runnable run) {}
    List<Item> items = List.of(
        new Item("pin", t.pinned ? "Открепить" : "Закрепить", false, () -> t.pinned = !t.pinned),
        new Item(t.muted ? "bell" : "mute", t.muted ? "Включить уведомления" : "Отключить уведомления", false, () -> t.muted = !t.muted),
        new Item("star", p.stars ? "Все сообщения" : "Избранные сообщения", false, () -> {
          p.stars = !p.stars;
          p.scroll = 0;
        }),
        new Item("check", "Прочитать все чаты", false, () -> book.threads.values().forEach(a -> a.unread = 0)),
        new Item("chat", opts.markdown ? "Markdown: включён" : "Markdown: выключен", false, () -> {
          opts.markdown = !opts.markdown;
          Store.save(settings, opts);
        }),
        new Item("archive", t.archived ? "Вернуть из архива" : "Архивировать", true, () -> {
          t.archived = !t.archived;
          if (t.archived) {
            p.active = null;
            book.selected = "";
            p.rebuild();
          }
        }));
    int rowH = 34, pad = 8;
    int w = 4 + items.stream().mapToInt(i -> width(i.label, 14)).max().orElse(100) + 64;
    int h = items.size() * rowH + pad * 2;
    int l = W - w - 12, t0 = bar + 4;
    block(0, 0, W, H, p::closePopup);
    g.setColor(new Color(0x60000000, true));
    g.fillRoundRect(l - 1, t0 + 3, w + 2, h + 2, 16, 16);
    fill(l, t0, w, h, 6, 0x111214);
    for (int i = 0; i < items.size(); i++) {
      Item item = items.get(i);
      int iy = t0 + pad + i * rowH;
      if (item.danger) line(l + 10, iy - 1, l + w - 10, iy - 1, 0x2e2f34);
      boolean over = hit(l + 6, iy, w - 12, rowH, "", () -> {
        item.run.run();
        dirty = true;
        p.closePopup();
      }, null);
      int color = item.danger ? 0xf23f43 : 0xdbdee1;
      if (over) {
        fill(l + 6, iy + 2, w - 12, rowH - 4, 3, item.danger ? 0xda373c : 0x5865f2);
        color = WHITE;
      }
      label(item.label, l + 16, iy + rowH / 2 + 5, 14, color);
      DesktopIcon.draw(g, item.icon, l + w - 26, iy + rowH / 2, 17, color);
    }
  }
}
