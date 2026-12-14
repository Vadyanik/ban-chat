package ban.chat;

import static ban.chat.BanChat.*;
import static ban.chat.Store.*;
import static com.mojang.blaze3d.platform.InputConstants.*;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;

final class Inbox extends Panel {
  static final DateTimeFormatter CLOCK =
      DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
  static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.systemDefault());
  ThreadData active;
  EditBox search;
  MultiLineEditBox input;

  MultilineTextField field() {
    return ((ban.chat.mixin.ComposerAccess) input).banChat$field();
  }

  int split, offset, scroll, limit, mode;
  boolean stars, enterHeld;
  String popup = "", query = "";
  AbstractWidget symbols;

  Desktop desktop;
  void rebuild(){rebuildWidgets();}
  String presence(String name){
    if(online(name))return "в сети";
    return Objects.requireNonNullElse(PepeLand.status(name),PepeLand.connected()?"нет в Tab":"не в сети");
  }
  Inbox() {
    active = book.threads.get(book.selected);
    if (active == null)
      active =
          book.threads.values().stream()
              .filter(t -> !t.archived)
              .max(Comparator.comparingLong(ThreadData::last))
              .orElse(null);
    if (active != null) {
      PepeLand.open(active.name);
      active.unread = 0;
      dirty = true;
    }
  }

  boolean reading(ThreadData t) {
    return active == t && scroll == 0 && !stars && query.isEmpty();
  }

  @Override
  protected void init() {
    super.init();
    if(desktop!=null)desktop.close();
    desktop=opts.theme==2?null:new Desktop(this);
    symbols = null;
    popup = "";
    if(desktop==null) split = l + Math.clamp((r - l) / 3, 107, 192);
    search =
        box(
            l + 26,
            top + 7,
            split - l - 33,
            mode == 1 ? "Ник игрока" : discord() ? "Найти беседу" : "Поиск",
            query,
            48);
    search.setResponder(
        s -> {
          query = s;
          offset = scroll = 0;
        });
    input =
        addRenderableWidget(
            MultiLineEditBox.builder()
                .setX(split + 28)
                .setY(b - 36)
                .setShowDecorations(false)
                .setTextShadow(false)
                .setShowBackground(false)
                .setTextColor(FG)
                .setPlaceholder(
                    Component.literal(
                        discord() && active != null
                            ? "Написать @" + active.name
                            : "Написать сообщение…"))
                .build(
                    font,
                    r - split - 80,
                    30,
                    Component.literal(
                        discord() && active != null
                            ? "Написать @" + active.name
                            : "Написать сообщение…")));
    input.setCharacterLimit(4096);
    input.setValue(active == null ? "" : active.draft);
    input.setValueListener(
        s -> {
          if (active != null) {
            active.draft = s;
            dirty = true;
          }
        });
    input.visible = active != null;
    setInitialFocus(active == null || mode == 1 ? search : input);
  }

  void choose(String name) {
    if (!valid(name) || name.equalsIgnoreCase(self())) {
      status("Введите ник другого игрока");
      return;
    }
    active = book.thread(name);
    PepeLand.open(name);
    active.unread = 0;
    active.archived = false;
    book.selected = name.toLowerCase(Locale.ROOT);
    dirty = true;
    scroll = mode = offset = 0;
    stars = false;
    query = "";
    rebuildWidgets();
  }

  void sendDraft() {
    if (active == null) return;
    var part =
        Compose.first(input.getValue(), 255 - book.command.length() - active.name.length() - 2);
    if (!part.wire().isBlank() && send(active.name, part.wire())) {
      input.setValue(part.rest());
      if (!part.rest().isEmpty()) status("Продолжение в черновике • Enter для отправки");
      scroll = 0;
      stars = false;
      search.setValue("");
      closePopup();
      setFocused(input);
    }
  }

  void closePopup() {
    if (symbols != null) {
      removeWidget(symbols);
      if (input.visible) setFocused(input);
    }
    symbols = null;
    popup = "";
  }

  void toggle(String name) {
    boolean show = !popup.equals(name);
    closePopup();
    if (!show) {
      setFocused(input);
      return;
    }
    popup = name;
    if (name.equals("symbols")) {
      symbols =
          Symbols.create(
              r - 6, b - 43, Math.min(146, b - top - 81), field(), () -> setFocused(input));
      if (symbols != null) addRenderableWidget(symbols);
    }
  }

  void avatar(String name, int x, int y) {
    int[] face = opts.heads ? heads.get(name) : null;
    int[] colors = {0xff5b8cdb, 0xff8d72c7, 0xff4bb899, 0xffd57761, 0xffca6996, 0xff5682a7};
    if (face == null) {
      rounded(x, y, 22, 22, 11, colors[Math.floorMod(name.hashCode(), colors.length)]);
      center(name.substring(0, 1).toUpperCase(Locale.ROOT), x + 11, y + 7, FG);
    } else
      for (int j = 0; j < 22; j++) {
        int inset = (int) Math.round(11 - Math.sqrt(121 - Math.pow(j - 10.5, 2)));
        for (int i = inset; i < 22 - inset; ) {
          int col = i * 8 / 22, end = Math.min(22 - inset, ((col + 1) * 22 + 7) / 8);
          rect(x + i, y + j, end - i, 1, face[j * 8 / 22 * 8 + col]);
          i = end;
        }
      }
  }

  void newChat() {
    mode = mode == 1 ? 0 : 1;
    offset = 0;
    query = "";
    rebuildWidgets();
  }

  void archive() {
    mode = mode == 2 ? 0 : 2;
    offset = 0;
    search.setValue("");
  }

  void settings() {
    minecraft.gui.setScreen(new Preferences(this));
  }

  boolean discord() {
    return opts.theme == 1;
  }

  int surface() {
    return discord() ? 0xff2b2d31 : SIDE;
  }

  void name(String value, int x, int y, int color) {
    g.text(
        font,
        ui(Component.literal(value).withStyle(net.minecraft.ChatFormatting.BOLD)),
        x,
        y,
        color,
        false);
  }

  static boolean contains(String value, String q) {
    return value.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT));
  }

  void sidebar() {
    int w = split - l;
    rect(l, top, w, b - top, surface());
    icon(
        l + 13,
        top + 16,
        mode == 0 ? Glyph.MENU : Glyph.BACK,
        mode == 0 ? "Настройки" : "Назад",
        false,
        () -> {
          if (mode == 0) settings();
          else {
            mode = 0;
            query = "";
            rebuildWidgets();
          }
        });
    int start = discord() ? 54 : 32;
    if (discord()) {
      rect(l, top + 31, w, 1, 0xff202225);
      text(
          mode == 2 ? "АРХИВ" : w < 153 ? "СООБЩЕНИЯ" : "ЛИЧНЫЕ СООБЩЕНИЯ",
          l + 7,
          top + 39,
          0xffb5bac1);
      icon(split - 12, top + 43, Glyph.PEN, "Новый диалог", false, this::newChat);
    }
    int row = opts.compact ? 26 : discord() ? 31 : 35, count = (b - top - start - 32) / row;
    List<ThreadData> rows=rows();
    offset = Math.clamp(offset, 0, Math.max(0, rows.size() - count));
    for (int i = offset; i < Math.min(rows.size(), offset + count); i++) {
      ThreadData t = rows.get(i);
      int y = top + start + (i - offset) * row;
      boolean hover =
          hit(
              l + 3,
              y,
              w - 6,
              row - 2,
              t.name + "  •  ПКМ — закрепить",
              () -> {
                String q = query;
                boolean keep = mode != 1 && !contains(t.name, q);
                choose(t.name);
                if (keep) search.setValue(q);
              },
              () -> {
                if (mode != 1) {
                  t.pinned = !t.pinned;
                  dirty = true;
                }
              });
      boolean chosen = t == active;
      if (hover || chosen) {
        if (discord()) tile(l + 4, y, w - 8, row - 1, chosen ? 0xff404249 : 0xff35373c);
        else rect(l, y, w, row, chosen ? tint : HOVER);
      }
      int avY = y + row / 2 - 11;
      avatar(t.name, l + 7, avY);
      if (online(t.name)) {
        rounded(l + 22, avY + 15, 9, 9, 5, surface());
        rounded(l + 24, avY + 17, 5, 5, 3, discord() ? 0xff23a559 : 0xff4dba70);
      }
      String tag = t.unread > 0 ? String.valueOf(t.unread) : t.pinned ? "◆" : t.muted ? "×" : "";
      String stamp =
          opts.compact || discord() || t.last() == 0
              ? ""
              : CLOCK.format(Instant.ofEpochMilli(t.last()));
      int right = split - 7, ty = y + (opts.compact ? 9 : 6);
      name(
          trim(t.name, w - 46 - measure(stamp) - (opts.compact ? measure(tag) : 0)),
          l + 35,
          ty,
          chosen || !discord() || t.unread > 0 ? FG : 0xffc3c6ce);
      if (!stamp.isEmpty()) text(stamp, right - measure(stamp), ty, chosen ? 0xffccdef0 : MUTED);
      if (!tag.isEmpty()) {
        int tw = Math.max(12, measure(tag) + 6), tagY = opts.compact ? y + 7 : y + row - 15;
        if (t.unread > 0) rounded(right - tw, tagY, tw, 12, 6, discord() ? 0xffed4245 : 0xff5288c1);
        center(tag, right - tw / 2, tagY + 2, FG);
      }
      String preview =
          mode == 1
              ? (online(t.name) ? "В сети" : "По нику")
              : !t.draft.isEmpty()
                  ? "Черновик: " + t.draft
                  : t.messages.isEmpty() ? "" : filtered(t.messages.getLast().text);
      if (!opts.compact)
        text(
            trim(
                opts.discreet ? "•••" : preview.replace('\n', ' '),
                w - 44 - (tag.isEmpty() ? 0 : measure(tag) + 9)),
            l + 35,
            y + row - 14,
            chosen ? 0xffe0edfa : !t.draft.isEmpty() ? 0xffed777c : MUTED);
    }
    if (rows.isEmpty())
      center(mode == 1 ? "Введите ник" : "Пока пусто", l + w / 2, top + 65, MUTED);
    if (discord()) {
      rect(l, b - 30, w, 30, 0xff232428);
      avatar(self(), l + 5, b - 26);
      name(trim(self(), w - 82), l + 31, b - 18, FG);
      icon(split - 36, b - 15, Glyph.ARCHIVE, "Архив", mode == 2, this::archive);
      icon(split - 13, b - 15, Glyph.MENU, "Настройки", false, this::settings);
    } else {
      icon(l + 15, b - 16, Glyph.ARCHIVE, "Архив", mode == 2, this::archive);
      text(mode == 2 ? "Назад" : "Архив", l + 27, b - 20, MUTED);
      hit(l + 26, b - 26, 42, 20, "Архив", this::archive, null);
      boolean over = hit(split - 32, b - 31, 26, 26, "Новый диалог", this::newChat, null);
      rounded(split - 32, b - 31, 26, 26, 13, over ? accent : 0xff5288c1);
      Glyph.PEN.draw(this, split - 25, b - 24, FG);
    }
  }

  @Override
  void paint() {
    if(desktop!=null){
      desktop.render(g,mx,my);
      if(symbols!=null){g.nextStratum();tile(symbols.getX()-3,symbols.getY()-3,symbols.getWidth()+6,symbols.getHeight()+6,0xff0b1420);hint="";}
      else if(active!=null&&!popup.isEmpty()){g.nextStratum();menu(active);}
      return;
    }
    if (discord()) rect(split, top, r - split, b - top, 0xff313338);
    sidebar();
    rect(split, top, 1, b - top, discord() ? 0xff202225 : 0xff0e1621);
    int mid = (split + r) / 2;
    if (active == null) {
      center("Личные сообщения", mid, (b + top) / 2 - 24, FG);
      center("Ник или игрок из списка", mid, (b + top) / 2 - 8, MUTED);
      button(
          mid - 53,
          (b + top) / 2 + 10,
          106,
          "+ Новый диалог",
          "",
          true,
          () -> {
            mode = 1;
            query = "";
            rebuildWidgets();
          });
      return;
    }
    ThreadData t = active;
    rect(split + 1, top, r - split - 1, 32, discord() ? 0xff313338 : SIDE);
    rect(split + 1, top + 31, r - split - 1, 1, discord() ? 0xff24262a : 0xff101921);
    if (discord()) {
      text("@", split + 9, top + 12, MUTED);
      name(trim(t.name, r - split - 97), split + 23, top + 12, FG);
    } else {
      name(trim(t.name, r - split - 87), split + 11, top + 6, FG);
      text(
          trim(presence(t.name),r-split-87),
          split + 11,
          top + 17,
          online(t.name) ? accent : MUTED);
    }
    hit(
        split + 6,
        top + 3,
        r - split - 78,
        25,
        "Обновить скин Mojang",
        () -> {
          if (opts.heads) heads.refresh(t.name);
        },
        null);
    icon(r - 60, top + 16, Glyph.SEARCH, "Найти сообщение", false, () -> setFocused(search));
    icon(
        r - 37,
        top + 16,
        Glyph.PHONE,
        nearby(t.name) ? "Пригласить в Simple Voice Chat" : "Игрок должен быть виден в этом мире",
        nearby(t.name),
        () -> invite(t.name));
    icon(r - 13, top + 16, Glyph.DOTS, "Действия", popup.equals("menu"), () -> toggle("menu"));
    messages(t);
    if (discord()) rounded(split + 7, b - 40, r - split - 14, 34, 7, 0xff383a40);
    else rect(split + 1, b - 42, r - split - 1, 42, SIDE);
    int remaining =
        255
            - book.command.length()
            - t.name.length()
            - 2
            - input.getValue().replace("\n", " ↵ ").length();
    if (remaining < 40)
      center(
          remaining < 0 ? "1+" : String.valueOf(remaining),
          r - 17,
          b - 37,
          remaining < 0 ? 0xfffd8184 : MUTED);
    icon(
        split + 17,
        b - 21,
        Glyph.CLIP,
        "Быстрые фразы",
        popup.equals("quick"),
        () -> toggle("quick"));
    icon(
        r - 40,
        b - 21,
        Glyph.SMILE,
        "Symbol Chat",
        popup.equals("symbols"),
        () -> toggle("symbols"));
    icon(
        r - 17,
        b - 21,
        Glyph.SEND,
        "Отправить • Enter",
        !input.getValue().isBlank(),
        this::sendDraft);
    if (symbols != null) {
      g.nextStratum();
      tile(
          symbols.getX() - 3,
          symbols.getY() - 3,
          symbols.getWidth() + 6,
          symbols.getHeight() + 6,
          0xff0b1420);
      if (symbols.isMouseOver(mx, my)) hint = "";
    }
    if (symbols == null && !popup.isEmpty()) {
      g.nextStratum();
      menu(t);
    }
  }

  void messages(ThreadData t) {
    int y = b - 48 + scroll, max = r - split - 34;
    boolean filter = !query.isBlank() && !contains(t.name, query) && mode != 1;
    g.enableScissor(split, top + 33, r, b - 43);
    int shown = 0;
    for (int i = t.messages.size() - 1; i >= 0; i--) {
      Message m = t.messages.get(i);
      if (stars && !m.star || filter && !contains(m.text, query)) continue;
      shown++;
      String date = DATE.format(Instant.ofEpochMilli(m.time));
      boolean day =
          i == 0 || !date.equals(DATE.format(Instant.ofEpochMilli(t.messages.get(i - 1).time)));
      boolean group =
          !day
              && !filter
              && !stars
              && m.out == t.messages.get(i - 1).out
              && m.time - t.messages.get(i - 1).time < 300000;
      String stamp = CLOCK.format(Instant.ofEpochMilli(m.time));
      String meta =
          (m.star ? "★ " : "") + stamp + (m.out ? (m.failed ? " !" : m.pending ? " ·" : " ✓") : "");
      var lines = font.split(ui(Compose.render(filtered(m.text), opts.markdown)), max - 12);
      int mw = measure(meta);
      boolean inline = font.width(lines.getLast()) + mw + 20 <= max;
      int w =
          Math.min(
              max,
              Math.max(
                  lines.stream().mapToInt(font::width).max().orElse(0) + 14,
                  inline ? font.width(lines.getLast()) + mw + 20 : mw + 14));
      int x = m.out ? r - 10 - w : split + 11, h = lines.size() * 11 + (inline ? 8 : 18);
      if (discord()) {
        x = split + 2;
        w = r - x;
        h = lines.size() * 11 + (group ? 2 : 19);
      }
      y -= h;
      if (y < b - 43 && y + h > top + 33) {
        boolean over = false;
        if (my >= top + 33 && my < b - 43)
          over =
              hit(
                  x,
                  y,
                  w,
                  h,
                  "ЛКМ — копировать   ПКМ — избранное",
                  () -> {
                    minecraft.keyboardHandler.setClipboard(m.text);
                    status("Скопировано");
                  },
                  () -> {
                    m.star = !m.star;
                    dirty = true;
                  });
        int lineY = y + 4, lineX = x + 7;
        if (discord()) {
          if (over) rect(x, y, w, h, 0xff2e3035);
          String author = m.out ? self() : t.name;
          lineX = x + 37;
          lineY = y + (group ? 1 : 16);
          if (!group) {
            avatar(author, x + 7, y + 3);
            name(trim(author, w - 108), lineX, y + 3, FG);
            text(
                meta,
                lineX + measure(trim(author, w - 108)) + 13,
                y + 4,
                m.failed ? 0xffff8585 : 0xffa3a6ae);
          } else if (m.star || m.failed || over)
            text(m.failed ? "!" : m.star ? "★" : stamp, x + 4, y + 1, MUTED);
        } else {
          int fill = over ? (m.out ? 0xff35618b : 0xff243647) : m.out ? tint : 0xff182533;
          rounded(x, y, w, h, 7, fill);
          if (i == t.messages.size() - 1 || t.messages.get(i + 1).out != m.out)
            for (int z = 0; z < 5; z++)
              rect(m.out ? x + w - 7 : x + 2 - z, y + h - 5 + z, 5 + z, 1, fill);
          text(
              meta, x + w - 6 - mw, y + h - 12, m.failed ? 0xffff8585 : m.out ? 0xff91c8ef : MUTED);
        }
        for (var line : lines) {
          g.text(font, line, lineX, lineY, discord() ? 0xffdbdee1 : FG, false);
          lineY += 11;
        }
      }
      y -= discord() ? (group ? 0 : 5) : 3;
      if (day) {
        y -= 21;
        int mid = (split + r) / 2;
        String label = DATE.format(Instant.now()).equals(date) ? "Сегодня" : date;
        int pill = measure(label) + 16;
        if (discord()) {
          rect(split + 9, y + 9, mid - split - pill / 2 - 9, 1, 0xff44464d);
          rect(mid + pill / 2, y + 9, r - mid - pill / 2 - 9, 1, 0xff44464d);
        } else rounded(mid - pill / 2, y + 1, pill, 16, 8, 0xff1c2d3f);
        center(label, mid, y + 5, discord() ? 0xffb5bac1 : FG);
      }
      if (y < top - 10) break;
    }
    limit = Math.max(0, scroll + top + 37 - y);
    scroll = Math.min(scroll, limit);
    if (shown == 0)
      center(
          stars ? "Нет избранных" : filter ? "Нет совпадений" : "Начните переписку",
          (split + r) / 2,
          (top + b) / 2,
          MUTED);
    g.disableScissor();
    if (scroll > 0) button(r - 29, b - 71, 20, "↓", "К последним", true, () -> scroll = 0);
  }

  void menu(ThreadData t) {
    List<String> labels =
        switch (popup) {
          case "menu" ->
              List.of(
                  t.pinned ? "Открепить" : "Закрепить",
                  t.muted ? "Включить звук" : "Без звука",
                  stars ? "Все сообщения" : "Избранное",
                  "В архив",
                  "Прочитать всё",
                  opts.markdown ? "Markdown  ✓" : "Markdown");
          case "quick" -> opts.quick;
          default ->
              List.of(
                  "♥", "★", "☀", "☂", "♫", "✓", "☺", "✿", "➜", "⚡", "∞", "☕", "♦", "♣", "♪", "☃");
        };
    boolean grid = popup.equals("symbols"), actions = popup.equals("menu");
    int w = grid ? 22 : 118,
        cols = grid ? 4 : 1,
        n = Math.min(labels.size(), cols * ((b - top - 86) / 20));
    int x = actions ? r - w - 7 : grid ? r - w * cols - 7 : split + 6,
        y = actions ? top + 30 : b - 50 - 20 * ((n + cols - 1) / cols);
    tile(x - 3, y - 3, w * cols + 6, 20 * ((n + cols - 1) / cols) + 5, 0xff09101c);
    for (int i = 0; i < n; i++) {
      int index = i;
      String s = labels.get(i);
      button(
          x + (i % cols) * w,
          y + i / cols * 20,
          w - 1,
          s,
          s,
          false,
          () -> {
            if (actions) {
              switch (index) {
                case 0 -> t.pinned = !t.pinned;
                case 1 -> t.muted = !t.muted;
                case 2 -> {
                  stars = !stars;
                  scroll = 0;
                }
                case 3 -> {
                  t.archived = true;
                  active = null;
                  book.selected = "";
                  rebuildWidgets();
                }
                case 5 -> {
                  opts.markdown = !opts.markdown;
                  Store.save(settings, opts);
                }
                case 4 -> book.threads.values().forEach(a -> a.unread = 0);
              }
              dirty = true;
            } else {
              field().insertText(s);
              setFocused(input);
            }
            closePopup();
          });
    }
  }

  @Override
  public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
    if (symbols != null && symbols.isMouseOver(e.x(), e.y())) {
      setFocused(symbols);
      symbols.mouseClicked(e, twice);
      return true;
    }
    if(desktop!=null)desktop.last=0;
    return super.mouseClicked(e, twice);
  }

  @Override
  public boolean keyReleased(KeyEvent e) {
    if (e.key() == KEY_RETURN || e.key() == KEY_NUMPADENTER) enterHeld = false;
    return super.keyReleased(e);
  }

  @Override
  public boolean mouseScrolled(double x, double y, double dx, double dy) {
    if (symbols != null && symbols.isMouseOver(x, y)) return symbols.mouseScrolled(x, y, dx, dy);
    if (desktop==null && input.visible && input.isMouseOver(x, y)) return input.mouseScrolled(x, y, dx, dy);
    if (x < split) offset = Math.max(0, offset - (int) Math.signum(dy));
    else scroll = Math.max(0, scroll - (int) (dy * 25));
    return true;
  }

  @Override
  public boolean keyPressed(KeyEvent e) {
    if (e.key() == KEY_ESCAPE && !popup.isEmpty()) {
      closePopup();
      return true;
    }
    if (input.isFocused() && e.hasControlDown()) {
      String mark =
          switch (e.key()) {
            case KEY_B -> "**";
            case KEY_I -> "*";
            case KEY_U -> "__";
            case KEY_K -> "`";
            default -> "";
          };
      if (!mark.isEmpty()) {
        var f = field();
        String sel = f.getSelectedText();
        f.insertText(mark + sel + mark);
        if (sel.isEmpty()) f.seekCursor(Whence.RELATIVE, -mark.length());
        return true;
      }
    }
    if (e.key() == KEY_RETURN || e.key() == KEY_NUMPADENTER) {
      if (enterHeld) return true;
      enterHeld = true;
      if (getFocused() == symbols && symbols != null) return super.keyPressed(e);
      if (e.hasShiftDown() && input.isFocused()) {
        field().insertText("\n");
        return true;
      }
      if (search.isFocused()) {
        if (mode == 1 && valid(query)) choose(query);
        else if (active != null) setFocused(input);
      } else if (active != null) sendDraft();
      return true;
    }
    if (e.key() == KEY_PAGEUP || e.key() == KEY_PAGEDOWN) {
      scroll = Math.max(0, scroll + (e.key() == KEY_PAGEUP ? 1 : -1) * (b - top - 84));
      return true;
    }
    return super.keyPressed(e);
  }

  @Override
  public void removed() {
    if(desktop!=null)desktop.close();
    save();
  }

  List<ThreadData> rows(){
    List<ThreadData> rows = new ArrayList<>();
    if (mode == 1) {
      if (valid(query) && !query.equalsIgnoreCase(self())) rows.add(new ThreadData(query));
      if (mc().getConnection() != null)
        mc().getConnection().getListedOnlinePlayers().stream()
            .map(p -> p.getProfile().name())
            .filter(
                n ->
                    !n.equalsIgnoreCase(self()) && !n.equalsIgnoreCase(query) && contains(n, query))
            .sorted(String.CASE_INSENSITIVE_ORDER)
            .map(ThreadData::new)
            .forEach(rows::add);
    } else
      book.threads.values().stream()
          .filter(t -> t.archived == (mode == 2))
          .filter(
              t ->
                  query.isBlank()
                      || contains(t.name, query)
                      || t.messages.stream().anyMatch(m -> contains(m.text, query)))
          .sorted(
              Comparator.comparing((ThreadData t) -> t.pinned)
                  .thenComparingLong(ThreadData::last)
                  .reversed())
          .forEach(rows::add);
    return rows;
  }
  void select(ThreadData t){
     String q=query;boolean keep=mode!=1&&!contains(t.name,q);
     choose(t.name);if(keep)search.setValue(q);
  }
}
