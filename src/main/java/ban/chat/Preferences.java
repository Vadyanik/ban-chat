package ban.chat;

import static ban.chat.BanChat.*;

import java.util.*;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;

/** Settings screen, drawn like Discord's user settings. */
final class Preferences extends Panel {
  static final String[] PAGES = {
    "Внешний вид", "Уведомления", "Конфиденциальность", "Голосовой чат", "Сервер"
  };
  static final String[] ICONS = {"palette", "bell", "lock", "mic", "server"};

  final Inbox parent;
  int tab, scroll, version;
  final List<EditBox> fields = new ArrayList<>();
  EditBox manual;
  View view;

  Preferences(Inbox parent) {
    this.parent = parent;
  }

  @Override
  protected void init() {
    super.init();
    fields.clear();
    var v = opts.voice;
    switch (tab) {
      case 2 -> field("Например: слово | другое слово", String.join(" | ", opts.mask), 512, s -> opts.mask = parts(s));
      case 3 -> {
        field("Например: 1234", v.fixedPassword, 24, s -> v.fixedPassword = s);
        field("Текст приглашения", v.template, 170, s -> v.template = s);
        manual = field("Пароль группы, в которой вы сейчас", "", 64, null);
      }
      case 4 -> {
        field("msg", book.command, 32, s -> {
          if (s.matches("[A-Za-z0-9_:-]+")) {
            book.command = s;
            dirty = true;
          }
        });
        field("[{peer} ➜ Вы]: {text}", book.incoming, 180, s -> {
          book.incoming = s;
          dirty = true;
        });
        field("[Вы ➜ {peer}]: {text}", book.outgoing, 180, s -> {
          book.outgoing = s;
          dirty = true;
        });
      }
      default -> {}
    }
    if (view != null) view.close();
    view = new View(this);
  }

  EditBox field(String hint, String value, int limit, java.util.function.Consumer<String> set) {
    EditBox f = box(-4000, -4000, 200, hint, value, limit);
    if (set != null) f.setResponder(set);
    fields.add(f);
    return f;
  }

  static List<String> parts(String s) {
    return Arrays.stream(s.split("[|]")).map(String::strip).filter(v -> !v.isEmpty()).toList();
  }

  void page(int n) {
    tab = n;
    scroll = 0;
    setFocused(null);
    rebuildWidgets();
  }

  @Override
  boolean custom() {
    return true;
  }

  @Override
  void paint() {
    view.render(g, mx, my);
    g.nextStratum();
  }

  @Override
  public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
    setFocused(null);
    view.last = 0;
    return super.mouseClicked(e, twice);
  }

  @Override
  public boolean mouseScrolled(double x, double y, double dx, double dy) {
    scroll = Math.max(0, scroll - (int) (dy * 48));
    return true;
  }

  @Override
  public void removed() {
    if (view != null) view.close();
    Store.save(settings, opts);
    save();
  }

  @Override
  public void onClose() {
    minecraft.gui.setScreen(parent);
  }

  // ------------------------------------------------------------------

  static final class View extends Canvas {
    final Preferences s;
    int nav, cx, cw, cy, fieldIndex;
    // palette
    final int navBg, bg, title, text, sub, line, accent, card;

    View(Preferences screen) {
      super(screen, "settings");
      s = screen;
      nav = Math.clamp(W * 28 / 100, 232, 440);
      cx = nav + 40;
      cw = Math.min(660, W - cx - 90);
      navBg = 0x2b2d31;
      bg = 0x313338;
      title = 0xf2f3f5;
      text = 0xdbdee1;
      sub = 0xb5bac1;
      line = 0x3f4147;
      accent = 0x5865f2;
      card = 0x313338;
    }

    @Override
    int key() {
      int h = Objects.hash(s.tab, s.scroll, s.version, s.getFocused());
      for (EditBox f : s.fields)
        h = h * 31 + Objects.hash(f.getValue(), f.getCursorPosition(), ((ban.chat.mixin.EditBoxAccess) f).banChat$highlight());
      return h;
    }

    Runnable act(Runnable r) {
      return () -> {
        r.run();
        s.version++;
        Store.save(settings, opts);
      };
    }

    @Override
    void draw() {
      fill(0, 0, W, H, 0, bg);
      fill(0, 0, nav, H, 0, navBg);
      sidebar();
      var clip = g.getClip();
      g.clipRect(nav, 0, W - nav, H);
      content();
      g.setClip(clip);
      closeButton();
    }

    void sidebar() {
      int ix = Math.max(12, nav - 218), iw = Math.min(206, nav - 24);
      int yy;
      yy = 60;
      label("НАСТРОЙКИ BAN CHAT", ix + 10, yy, -12, 0x949ba4);
      yy += 12;

      for (int i = 0; i < PAGES.length; i++) {
        int n = i, h = 34;
        boolean on = s.tab == i;
        boolean over = hit(ix, yy, iw, h, "", () -> s.page(n), null);
        if (on || over) fill(ix, yy + 1, iw, h - 2, 4, on ? 0x404249 : 0x35373c);
        DesktopIcon.draw(g, ICONS[i], ix + 22, yy + h / 2, 18, on ? WHITE : over ? 0xdbdee1 : 0x949ba4);
        label(PAGES[i], ix + 40, yy + h / 2 + 5, 15, on ? WHITE : over ? 0xdbdee1 : 0x949ba4);
        yy += h + 2;
      }
      yy += 10;
      fill(ix + 10, yy, iw - 20, 1, 0, 0x3f4147);
      yy += 10;
      boolean over = hit(ix, yy, iw, 34, "", () -> s.onClose(), null);
      if (over) fill(ix, yy + 1, iw, 32, 4, 0x35373c);
      DesktopIcon.draw(g, "back", ix + 22, yy + 17, 18, over ? 0xdbdee1 : 0x949ba4);
      label("К сообщениям", ix + 40, yy + 22, 15, over ? 0xdbdee1 : 0x949ba4);

      String ver = "Ban Chat " + net.fabricmc.loader.api.FabricLoader.getInstance()
          .getModContainer("banchat").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
      label(ver, ix + 10, H - 20, 12, 0x949ba4);
    }

    void closeButton() {
      int x0 = Math.min(cx + cw + 40, W - 40), y0 = 60;
      boolean over = hit(x0 - 18, y0 - 18, 36, 36, "Закрыть • Esc", () -> s.onClose(), null);
      stroke(x0 - 18, y0 - 18, 36, 36, 18, over ? 0xdbdee1 : 0x949ba4);
      if (over) fill(x0 - 17, y0 - 17, 34, 34, 17, 0x3f4147);
      DesktopIcon.draw(g, "close", x0, y0, 16, over ? WHITE : 0xb5bac1);
      String esc = "ESC";
      label(esc, x0 - width(esc, -11) / 2, y0 + 36, -11, 0x949ba4);
    }

    // ---------------- content ----------------

    void content() {
      cy = 60 - s.scroll;
      fieldIndex = 0;
      var v = opts.voice;
      heading(PAGES[s.tab]);
      switch (s.tab) {
        case 0 -> {
          section("Оформление");
          toggle("Компактный список", "Меньше места на каждый диалог.", opts.compact, () -> opts.compact = !opts.compact);
          section("Сообщения");
          toggle("Markdown", "**жирный**, *курсив*, __подчёркнутый__, ~~зачёркнутый~~, `код`.", opts.markdown, () -> opts.markdown = !opts.markdown);
          section("Аватарки");
          toggle("Головы игроков из Mojang", "Скин загружается по нику, даже если игрок не рядом. Обновляется раз в час.", opts.heads, () -> opts.heads = !opts.heads);
        }
        case 1 -> {
          toggle("Звук", "Короткий сигнал при новом сообщении.", opts.sound, () -> opts.sound = !opts.sound);
          toggle("Всплывающие уведомления", "Баннер в углу экрана во время игры.", opts.popups, () -> opts.popups = !opts.popups);
          choice("Сколько показывать баннер", null, new String[] {"3 с", "5 с", "10 с"},
              opts.popupSeconds <= 3 ? 0 : opts.popupSeconds <= 5 ? 1 : 2,
              i -> opts.popupSeconds = new int[] {3, 5, 10}[i]);
          toggle("Счётчик непрочитанных", "Число новых сообщений на кнопке ЛС.", opts.counter, () -> opts.counter = !opts.counter);
        }
        case 2 -> {
          toggle("Скрывать текст в уведомлениях", "Вместо текста будет «Новое личное сообщение».", opts.discreet, () -> opts.discreet = !opts.discreet);
          toggle("Убирать ЛС из общего чата", "Личные сообщения будут видны только в мессенджере.", opts.hideChat, () -> opts.hideChat = !opts.hideChat);
          input("Скрывать слова", "Разделяйте символом |. Слова заменяются звёздочками.", null, null);
        }
        case 3 -> {
          choice("Пароль новой группы", "Если вы не в группе, она будет создана с таким паролем.",
              new String[] {"4 цифры", "6 цифр", "3 слова", "Постоянный"}, v.passwordMode.ordinal(),
              i -> v.passwordMode = Voice.PasswordMode.values()[i]);
          input("Постоянный пароль", "До 24 символов.", null, null);
          input("Текст приглашения", "{group} — группа, {password} — пароль, {members} — кто сейчас с вами.", null, null);
          input("Пароль текущей группы", "Если группу создали без мода, его можно указать вручную.", "Задать", () -> {
            status(Voice.supplyPassword(s.manual.getValue()) ? "Пароль задан" : "Проверьте группу и пароль");
            s.manual.setValue("");
          });
        }
        default -> {
          input("Команда личных сообщений", "Без косой черты. Например msg, m, tell.", null, null);
          choice("Пауза между отправками", "Защищает от кика за спам.", new String[] {"1,5 с", "3 с", "5 с"},
              opts.cooldownMillis <= 1500 ? 0 : opts.cooldownMillis <= 3000 ? 1 : 2,
              i -> opts.cooldownMillis = new int[] {1500, 3000, 5000}[i]);
          choice("История одного диалога", null, new String[] {"250", "1000", "5000"},
              opts.maxMessages <= 250 ? 0 : opts.maxMessages <= 1000 ? 1 : 2,
              i -> opts.maxMessages = new int[] {250, 1000, 5000}[i]);
          toggle("Кнопка «ЛС» в чате", "Открывает мессенджер из обычного чата.", opts.chatButton, () -> opts.chatButton = !opts.chatButton);
          section("Свои форматы ЛС");
          input("Входящие", "{peer} — ник, {text} — сообщение. Пусто — автоопределение.", null, null);
          input("Исходящие", "Время в начале строки указывать не нужно.", null, null);
          button("Скопировать путь к истории", () -> {
            minecraft().keyboardHandler.setClipboard((file == null ? root : file).toString());
            status("Путь скопирован");
          });
        }
      }
      int bottom = cy + s.scroll + 60;
      if (bottom - s.scroll < H) s.scroll = Math.max(0, Math.min(s.scroll, bottom - H));
      s.scroll = Math.clamp(s.scroll, 0, Math.max(0, bottom - H));
    }

    static net.minecraft.client.Minecraft minecraft() {
      return mc();
    }

    void heading(String s) {
      label(s, cx, cy + 22, -20, title);
      cy += 52;
    }

    void section(String s) {
      cy += 8;
      label(s.toUpperCase(Locale.ROOT), cx, cy + 12, -12, sub);
      cy += 24;
    }

    int textBlock(String head, String desc, int x0, int maxW) {
      label(head, x0, cy + 18, 16, text);
      int h = 28;
      if (desc != null) {
        label(cut(desc, 13, maxW), x0, cy + 40, 13, sub);
        h = 50;
      }
      return h;
    }

    void toggle(String head, String desc, boolean on, Runnable flip) {
      int h = desc == null ? 44 : 62;
      boolean over = hit(cx, cy, cw, h, "", act(flip), null);
      textBlock(head, desc, cx, cw - 90);
      toggle(cx + cw - 40, cy + (h - 24) / 2, on);
      cy += h;
      cy += 12;
      fill(cx, cy, cw, 1, 0, line);
      cy += 14;
    }

    void choice(String head, String desc, String[] options, int sel, IntConsumer set) {
      int top = cy;
      int h = textBlock(head, desc, cx, cw - 32);
      cy += h + 8;
      int x0 = cx, w0 = cw, gap = 8;
      int each = (w0 - gap * (options.length - 1)) / options.length;
      for (int i = 0; i < options.length; i++) {
        int n = i, px = x0 + i * (each + gap);
        boolean on = i == sel;
        boolean over = hit(px, cy, each, 40, "", act(() -> set.accept(n)), null);
        fill(px, cy, each, 40, 4, on ? 0x404249 : over ? 0x35373c : 0x2b2d31);
        if (on) stroke(px, cy, each, 40, 4, 0x5865f2);
        if (on) {
          circle(px + 20, cy + 20, 9, WHITE);
          circle(px + 20, cy + 20, 5, 0x5865f2);
        } else {
          g.setColor(new java.awt.Color(0xb5bac1));
          g.setStroke(new java.awt.BasicStroke(2));
          g.drawOval(px + 12, cy + 12, 16, 16);
        }
        label(cut(options[i], 15, each - 44), px + 36, cy + 25, 15, on ? WHITE : 0xdbdee1);
      }
      cy += 40;
      cy += 18;
      fill(cx, cy, cw, 1, 0, line);
      cy += 14;
    }

    void input(String head, String desc, String action, Runnable run) {
      EditBox f = s.fields.get(fieldIndex++);
      int top = cy;
      int h = textBlock(head, desc, cx, cw - 32);
      int boxH = 40;
      cy += h + 6;
      int x0 = cx, fw = cw - (action == null ? 0 : 108);
      boolean focus = f.isFocused();
      fill(x0, cy, fw, boxH, 4, 0x1e1f22);
      int tx = x0 + 12, base = cy + 25, inner = fw - 24;
      String v = f.getValue();
      int cur = Math.min(f.getCursorPosition(), v.length());
      int hl = Math.min(((ban.chat.mixin.EditBoxAccess) f).banChat$highlight(), v.length());
      int shift = Math.max(0, width(v.substring(0, cur), 15) - inner + 4);
      var clip = g.getClip();
      g.clipRect(x0 + 4, cy, fw - 8, boxH);
      if (v.isEmpty()) label(cut(hintOf(f), 15, inner), tx, base, 15, 0x6d6f78);
      if (focus && hl != cur) {
        int a = width(v.substring(0, Math.min(hl, cur)), 15), b = width(v.substring(0, Math.max(hl, cur)), 15);
        fill(tx - shift + a, cy + 9, b - a, 22, 0, 0x4765a6);
      }
      label(v, tx - shift, base, 15, text);
      if (focus) {
        int c = tx - shift + width(v.substring(0, cur), 15);
        line(c, cy + 10, c, cy + 30, 0xdbdee1);
      }
      g.setClip(clip);
      int fy = cy;
      hit(x0, cy, fw, boxH, "", () -> {
        s.setFocused(f);
        int at = 0;
        while (at < v.length() && width(v.substring(0, at + 1), 15) - shift < x - tx - 2) at++;
        f.moveCursorTo(at, false);
      }, null);
      if (action != null) {
        int bx = x0 + fw + 8, bw = 100;
        boolean over = hit(bx, fy, bw, boxH, "", act(run), null);
        fill(bx, fy, bw, boxH, 4, (over ? 0x4752c4 : 0x5865f2));
        label(action, bx + (bw - width(action, -14)) / 2, fy + 25, -14, WHITE);
      }
      cy += boxH;
      cy += 20;
      fill(cx, cy, cw, 1, 0, line);
      cy += 14;
    }

    String hintOf(EditBox f) {
      int i = s.fields.indexOf(f);
      return switch (s.tab) {
        case 2 -> "слово | другое слово";
        case 3 -> i == 0 ? "Например: 1234" : i == 1 ? "Шаблон приглашения" : "Пароль группы";
        default -> i == 0 ? "msg" : i == 1 ? "[{peer} ➜ Вы]: {text}" : "[Вы ➜ {peer}]: {text}";
      };
    }

    void button(String label, Runnable run) {
      cy += 6;
      int w = width(label, -14) + 36;
      int x0 = cx;
      boolean over = hit(x0, cy, w, 38, "", act(run), null);
      fill(x0, cy, w, 38, 4, over ? 0x6d6f78 : 0x4e5058);
      label(label, x0 + 18, cy + 24, -14, WHITE);
      cy += 52;
    }
  }
}
