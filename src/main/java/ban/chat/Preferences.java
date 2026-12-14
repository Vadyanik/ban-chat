package ban.chat;

import static ban.chat.BanChat.*;

import java.util.*;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;

/** Settings screen, drawn like Discord's user settings or Telegram Desktop's settings. */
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
      nav = dc ? Math.clamp(W * 28 / 100, 232, 440) : Math.clamp(W * 26 / 100, 240, 320);
      cx = nav + (dc ? 40 : 32);
      cw = Math.min(dc ? 660 : 600, W - cx - (dc ? 90 : 40));
      navBg = dc ? 0x2b2d31 : 0x17212b;
      bg = dc ? 0x313338 : 0x0e1621;
      title = dc ? 0xf2f3f5 : 0xf5f5f5;
      text = dc ? 0xdbdee1 : 0xf5f5f5;
      sub = dc ? 0xb5bac1 : 0x7f91a4;
      line = dc ? 0x3f4147 : 0x0e1621;
      accent = dc ? 0x5865f2 : 0x6ab2f2;
      card = dc ? 0x313338 : 0x17212b;
    }

    @Override
    int key() {
      int h = Objects.hash(s.tab, s.scroll, s.version, s.getFocused(), opts.style);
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
      int ix = dc ? Math.max(12, nav - 218) : 0, iw = dc ? Math.min(206, nav - 24) : nav;
      int yy;
      if (dc) {
        yy = 60;
        label("НАСТРОЙКИ BAN CHAT", ix + 10, yy, -12, 0x949ba4);
        yy += 12;
      } else {
        label("Настройки", 24, 36, -18, title);
        yy = 64;
      }
      for (int i = 0; i < PAGES.length; i++) {
        int n = i, h = dc ? 34 : 46;
        boolean on = s.tab == i;
        boolean over = hit(ix, yy, iw, h, "", () -> s.page(n), null);
        if (dc) {
          if (on || over) fill(ix, yy + 1, iw, h - 2, 4, on ? 0x404249 : 0x35373c);
          DesktopIcon.draw(g, ICONS[i], ix + 22, yy + h / 2, 18, on ? WHITE : over ? 0xdbdee1 : 0x949ba4);
          label(PAGES[i], ix + 40, yy + h / 2 + 5, 15, on ? WHITE : over ? 0xdbdee1 : 0x949ba4);
          yy += h + 2;
        } else {
          if (on || over) fill(0, yy, nav, h, 0, on ? 0x2b5278 : 0x202b36);
          DesktopIcon.draw(g, ICONS[i], 34, yy + h / 2, 21, on ? WHITE : 0x7f91a4);
          label(PAGES[i], 66, yy + h / 2 + 5, 15, WHITE);
          yy += h;
        }
      }
      if (dc) {
        yy += 10;
        fill(ix + 10, yy, iw - 20, 1, 0, 0x3f4147);
        yy += 10;
        boolean over = hit(ix, yy, iw, 34, "", () -> s.onClose(), null);
        if (over) fill(ix, yy + 1, iw, 32, 4, 0x35373c);
        DesktopIcon.draw(g, "back", ix + 22, yy + 17, 18, over ? 0xdbdee1 : 0x949ba4);
        label("К сообщениям", ix + 40, yy + 22, 15, over ? 0xdbdee1 : 0x949ba4);
      }
      String ver = "Ban Chat " + net.fabricmc.loader.api.FabricLoader.getInstance()
          .getModContainer("banchat").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
      label(ver, dc ? ix + 10 : 24, H - 20, 12, dc ? 0x949ba4 : 0x6c7883);
    }

    void closeButton() {
      if (dc) {
        int x0 = Math.min(cx + cw + 40, W - 40), y0 = 60;
        boolean over = hit(x0 - 18, y0 - 18, 36, 36, "Закрыть • Esc", () -> s.onClose(), null);
        stroke(x0 - 18, y0 - 18, 36, 36, 18, over ? 0xdbdee1 : 0x949ba4);
        if (over) fill(x0 - 17, y0 - 17, 34, 34, 17, 0x3f4147);
        DesktopIcon.draw(g, "close", x0, y0, 16, over ? WHITE : 0xb5bac1);
        String esc = "ESC";
        label(esc, x0 - width(esc, -11) / 2, y0 + 36, -11, 0x949ba4);
      } else {
        icon("close", W - 32, 32, 20, 0x6c7883, 0xa9bccd, "Закрыть • Esc", () -> s.onClose());
      }
    }

    // ---------------- content ----------------

    void content() {
      cy = (dc ? 60 : 32) - s.scroll;
      fieldIndex = 0;
      var v = opts.voice;
      heading(PAGES[s.tab]);
      switch (s.tab) {
        case 0 -> {
          section("Оформление");
          choice("Стиль интерфейса", "Как выглядит окно сообщений.", new String[] {"Discord", "Telegram"},
              opts.style == 1 ? 0 : 1, i -> {
                opts.style = i == 0 ? 1 : 0;
                Store.save(settings, opts);
                s.rebuildWidgets();
              });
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
      label(s, cx, cy + 22, dc ? -20 : -19, title);
      cy += dc ? 52 : 50;
    }

    void section(String s) {
      cy += 8;
      if (dc) label(s.toUpperCase(Locale.ROOT), cx, cy + 12, -12, sub);
      else label(s, cx + 16, cy + 14, -14, accent);
      cy += dc ? 24 : 26;
    }

    int textBlock(String head, String desc, int x0, int maxW) {
      label(head, x0, cy + 18, dc ? 16 : 15, text);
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
      if (!dc) fill(cx, cy, cw, h, 0, over ? 0x202b36 : card);
      textBlock(head, desc, cx + (dc ? 0 : 16), cw - 90);
      toggle(cx + cw - (dc ? 40 : 56), cy + (h - 24) / 2, on);
      cy += h;
      if (dc) {
        cy += 12;
        fill(cx, cy, cw, 1, 0, line);
        cy += 14;
      } else cy += 1;
    }

    void choice(String head, String desc, String[] options, int sel, IntConsumer set) {
      int top = cy;
      if (!dc) fill(cx, cy, cw, desc == null ? 92 : 112, 0, card);
      int h = textBlock(head, desc, cx + (dc ? 0 : 16), cw - 32);
      cy += h + 8;
      int x0 = cx + (dc ? 0 : 16), w0 = cw - (dc ? 0 : 32), gap = 8;
      int each = (w0 - gap * (options.length - 1)) / options.length;
      for (int i = 0; i < options.length; i++) {
        int n = i, px = x0 + i * (each + gap);
        boolean on = i == sel;
        boolean over = hit(px, cy, each, 40, "", act(() -> set.accept(n)), null);
        if (dc) {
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
        } else {
          fill(px, cy, each, 40, 8, on ? 0x2b5278 : over ? 0x2a3949 : 0x242f3d);
          if (on) stroke(px, cy, each, 40, 8, 0x6ab2f2);
          String t = cut(options[i], -14, each - 12);
          label(t, px + (each - width(t, -14)) / 2, cy + 25, -14, on ? WHITE : 0xc5d0da);
        }
      }
      cy += 40;
      if (dc) {
        cy += 18;
        fill(cx, cy, cw, 1, 0, line);
        cy += 14;
      } else cy = Math.max(cy + 16, top + (desc == null ? 92 : 112)) + 1;
    }

    void input(String head, String desc, String action, Runnable run) {
      EditBox f = s.fields.get(fieldIndex++);
      int top = cy;
      int h = textBlock(head, desc, cx + (dc ? 0 : 16), cw - 32);
      int boxH = dc ? 40 : 38;
      if (!dc) fill(cx, top, cw, h + boxH + 22, 0, card);
      cy += h + 6;
      int x0 = cx + (dc ? 0 : 16), fw = cw - (dc ? 0 : 32) - (action == null ? 0 : 108);
      boolean focus = f.isFocused();
      if (dc) fill(x0, cy, fw, boxH, 4, 0x1e1f22);
      else {
        fill(x0, cy, fw, boxH, 8, 0x242f3d);
        if (focus) stroke(x0, cy, fw, boxH, 8, 0x6ab2f2);
      }
      int tx = x0 + 12, base = cy + 25, inner = fw - 24;
      String v = f.getValue();
      int cur = Math.min(f.getCursorPosition(), v.length());
      int hl = Math.min(((ban.chat.mixin.EditBoxAccess) f).banChat$highlight(), v.length());
      int shift = Math.max(0, width(v.substring(0, cur), 15) - inner + 4);
      var clip = g.getClip();
      g.clipRect(x0 + 4, cy, fw - 8, boxH);
      if (v.isEmpty()) label(cut(hintOf(f), 15, inner), tx, base, 15, dc ? 0x6d6f78 : 0x6c7883);
      if (focus && hl != cur) {
        int a = width(v.substring(0, Math.min(hl, cur)), 15), b = width(v.substring(0, Math.max(hl, cur)), 15);
        fill(tx - shift + a, cy + 9, b - a, 22, 0, dc ? 0x4765a6 : 0x375f88);
      }
      label(v, tx - shift, base, 15, text);
      if (focus) {
        int c = tx - shift + width(v.substring(0, cur), 15);
        line(c, cy + 10, c, cy + 30, dc ? 0xdbdee1 : 0x6ab2f2);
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
        fill(bx, fy, bw, boxH, dc ? 4 : 8, dc ? (over ? 0x4752c4 : 0x5865f2) : over ? 0x3a6d9e : 0x2b5278);
        label(action, bx + (bw - width(action, -14)) / 2, fy + 25, -14, WHITE);
      }
      cy += boxH;
      if (dc) {
        cy += 20;
        fill(cx, cy, cw, 1, 0, line);
        cy += 14;
      } else cy += 17;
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
      int x0 = cx + (dc ? 0 : 16);
      boolean over = hit(x0, cy, w, 38, "", act(run), null);
      if (dc) fill(x0, cy, w, 38, 4, over ? 0x6d6f78 : 0x4e5058);
      else fill(x0, cy, w, 38, 8, over ? 0x2a3949 : 0x17212b);
      label(label, x0 + 18, cy + 24, -14, dc ? WHITE : 0x6ab2f2);
      cy += 52;
    }
  }
}
