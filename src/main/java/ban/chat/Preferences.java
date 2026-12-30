package ban.chat;

import static ban.chat.BanChat.*;

import java.util.*;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** Settings, laid out like Discord's: sections on the left, options on the right. */
final class Preferences extends Panel {
  static final String[] PAGES = {
    "Внешний вид", "Уведомления", "Приватность", "Голосовой чат", "Сервер"
  };
  static final String[] ICONS = {"look", "bell", "lock", "mic", "server"};

  final Inbox parent;
  int tab;
  final Ui.Scroll scroll = new Ui.Scroll();
  final List<EditBox> fields = new ArrayList<>();
  EditBox manual;

  Preferences(Inbox parent) {
    this.parent = parent;
  }

  @Override
  protected void init() {
    clearWidgets();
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
  }

  EditBox field(String hint, String value, int limit, java.util.function.Consumer<String> set) {
    EditBox f = box(hint, value, limit);
    if (set != null) f.setResponder(set);
    fields.add(f);
    return f;
  }

  static List<String> parts(String s) {
    return Arrays.stream(s.split("[|]")).map(String::strip).filter(v -> !v.isEmpty()).toList();
  }

  void page(int n) {
    tab = n;
    scroll.reset();
    setFocused(null);
    rebuildWidgets();
  }

  private static void apply(Runnable r) {
    r.run();
    Store.save(settings, opts);
  }

  @Override
  public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
    setFocused(null);
    super.mouseClicked(e, twice);
    return true;
  }

  @Override
  public boolean mouseScrolled(double x, double y, double dx, double dy) {
    scroll.wheel(-dy * 40);
    return true;
  }

  @Override
  public boolean keyPressed(KeyEvent e) {
    if (e.isEscape()) {
      if (getFocused() != null) setFocused(null);
      else onClose();
      return true;
    }
    if (getFocused() instanceof EditBox f) f.keyPressed(e);
    return true;
  }

  @Override
  public void removed() {
    Store.save(settings, opts);
    save();
  }

  @Override
  public void onClose() {
    minecraft.gui.setScreen(parent);
  }

  // ---------------- drawing ----------------

  private int x, w, y, next;

  @Override
  void paint() {
    int nav = Math.clamp(ui.W / 4, 140, 230);
    ui.fill(0, 0, ui.W, ui.H, Ui.main);
    x = nav + 24;
    w = Math.min(380, ui.W - x - 56);
    y = 24 - scroll.at();
    next = 0;
    ui.big(PAGES[tab], x, y, 2, Ui.strong);
    y += 32;
    content();
    int height = y + scroll.at() + 24;
    scroll.update(height - ui.H, ui.dt);
    ui.bar(scroll, ui.W - 5, 2, ui.H - 4, false);

    ui.fill(0, 0, nav, ui.H, Ui.base);
    ui.fill(nav - 1, 0, 1, ui.H, Ui.line);
    int nw = 124, nx = nav - nw - 8, ny = 27;
    ui.text("Настройки", nx + 7, ny, Ui.muted);
    ny += 15;
    for (int i = 0; i < PAGES.length; i++) {
      int n = i;
      nav(ICONS[i], PAGES[i], nx, ny, nw, tab == i, () -> page(n));
      ny += 21;
    }
    ui.fill(nx + 7, ny + 4, nw - 14, 1, Ui.line);
    nav("back", "К сообщениям", nx, ny + 10, nw, false, this::onClose);
    ui.text("Ban Chat " + net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("banchat")
        .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse(""), nx + 7, ui.H - 16, Ui.faint);

    int bx = Math.min(x + w + 16, ui.W - 32);
    boolean over = ui.hit(bx, 20, 20, 20, this::onClose);
    ui.fill(bx, 20, 20, 20, over ? Ui.selected : Ui.main);
    ui.frame(bx, 20, 20, 20, over ? Ui.strong : Ui.muted);
    ui.icon("close", bx + 5, 25, over ? Ui.strong : Ui.muted);
    ui.text("ESC", bx + 11 - Ui.width("ESC") / 2, 44, Ui.muted);
  }

  private void nav(String icon, String label, int nx, int ny, int nw, boolean on, Runnable run) {
    boolean over = ui.hit(nx, ny, nw, 20, run);
    if (on || over) ui.fill(nx, ny, nw, 20, on ? Ui.selected : Ui.hover);
    ui.icon(icon, nx + 7, ny + 5, on ? Ui.strong : Ui.muted);
    ui.text(label, nx + 25, ny + 7, on || over ? Ui.strong : Ui.muted);
  }

  private void content() {
    var v = opts.voice;
    switch (tab) {
      case 0 -> {
        choice("Тема", null, Ui.THEMES, opts.theme, i -> {
          opts.theme = i;
          Ui.theme(i);
        });
        choice("Размер интерфейса", null, new String[] {"Мельче", "Обычный", "Крупнее"}, opts.uiScale + 1, i -> opts.uiScale = i - 1);
        toggle("Компактный список", "Чаты в одну строку, без подписи о том, где игрок.", opts.compact, () -> opts.compact = !opts.compact);
        toggle("Крупные эмодзи", "Сообщение только из эмодзи показывается вдвое больше.", opts.jumbo, () -> opts.jumbo = !opts.jumbo);
        toggle("Markdown", "**жирный**, *курсив*, __подчёркнутый__, ~~зачёркнутый~~, `код`, строка с > в начале — цитата.", opts.markdown, () -> opts.markdown = !opts.markdown);
        toggle("Головы игроков", "Скин загружается с серверов Mojang по нику, даже если игрока нет рядом.", opts.heads, () -> opts.heads = !opts.heads);
      }
      case 1 -> {
        toggle("Звук", "Короткий сигнал при новом сообщении.", opts.sound, () -> opts.sound = !opts.sound);
        choice("Мелодия", null, SOUNDS, opts.tone, i -> {
          opts.tone = i;
          ring();
        });
        toggle("Не беспокоить", "Ни звука, ни всплывающих сообщений. Непрочитанные считаются как обычно.", opts.dnd, () -> opts.dnd = !opts.dnd);
        toggle("Всплывающие уведомления", "Сообщение в углу экрана во время игры.", opts.popups, () -> opts.popups = !opts.popups);
        choice("Сколько показывать уведомление", null, new String[] {"3 с", "5 с", "10 с"},
            opts.popupSeconds <= 3 ? 0 : opts.popupSeconds <= 5 ? 1 : 2,
            i -> opts.popupSeconds = new int[] {3, 5, 10}[i]);
        toggle("Счётчик непрочитанных", "Число новых сообщений в углу экрана.", opts.counter, () -> opts.counter = !opts.counter);
      }
      case 2 -> {
        toggle("Скрывать текст в уведомлениях", "Вместо текста будет «Новое личное сообщение».", opts.discreet, () -> opts.discreet = !opts.discreet);
        toggle("Убирать ЛС из общего чата", "Личные сообщения будут видны только в мессенджере.", opts.hideChat, () -> opts.hideChat = !opts.hideChat);
        input("Скрывать слова", "Слова через черту | заменяются звёздочками.", "слово | другое слово", null, null);
      }
      case 3 -> {
        choice("Пароль новой группы", "Если вы не в группе, она будет создана с таким паролем.",
            new String[] {"4 цифры", "6 цифр", "3 слова", "Свой"}, v.passwordMode.ordinal(),
            i -> v.passwordMode = Voice.PasswordMode.values()[i]);
        input("Свой пароль", "До 24 символов. Действует, если выше выбрано «Свой».", "Например: 1234", null, null);
        input("Текст приглашения", "{group} — группа, {password} — пароль, {members} — кто сейчас с вами.", "Текст приглашения", null, null);
        input("Пароль текущей группы", "Если группу создали без мода, укажите её пароль вручную.", "Пароль группы", "Задать", () -> {
          status(Voice.supplyPassword(manual.getValue()) ? "Пароль задан" : "Проверьте группу и пароль");
          manual.setValue("");
        });
      }
      default -> {
        input("Команда личных сообщений", "Без косой черты: msg, m, tell.", "msg", null, null);
        choice("Пауза между сообщениями", "Защищает от кика за спам. Сообщения ждут своей очереди сами.", new String[] {"1,5 с", "3 с", "5 с"},
            opts.cooldownMillis <= 1500 ? 0 : opts.cooldownMillis <= 3000 ? 1 : 2,
            i -> opts.cooldownMillis = new int[] {1500, 3000, 5000}[i]);
        choice("Сколько сообщений хранить в переписке", null, new String[] {"250", "1000", "5000"},
            opts.maxMessages <= 250 ? 0 : opts.maxMessages <= 1000 ? 1 : 2,
            i -> opts.maxMessages = new int[] {250, 1000, 5000}[i]);
        toggle("Кнопка в обычном чате", "Открывает мессенджер из чата игры.", opts.chatButton, () -> opts.chatButton = !opts.chatButton);
        input("Свой формат входящих", "{peer} — ник, {text} — сообщение. Пусто — мод определит сам.", "[{peer} ➜ Вы]: {text}", null, null);
        input("Свой формат исходящих", "Время в начале строки указывать не нужно.", "[Вы ➜ {peer}]: {text}", null, null);
        ui.action("Скопировать путь к истории", x, y, 20, Ui.selected, Ui.faint, () -> {
          minecraft.keyboardHandler.setClipboard((file == null ? root : file).toString());
          status("Путь скопирован");
        });
        y += 20;
      }
    }
  }

  private void title(String head, String about, int width) {
    y += ui.paragraph(head, x, y, width, Ui.strong) + 2;
    if (about != null) y += ui.paragraph(about, x, y, width, Ui.muted) + 2;
  }

  private void line() {
    y += 9;
    ui.fill(x, y, w, 1, Ui.line);
    y += 11;
  }

  private void toggle(String head, String about, boolean on, Runnable flip) {
    int top = y;
    title(head, about, w - 46);
    boolean over = ui.hit(x, top - 4, w, y - top + 6, () -> apply(flip));
    int sx = x + w - 26, sy = top + 1;
    ui.fill(sx, sy, 26, 14, on ? Ui.GREEN : over ? Ui.OFF : Ui.faint);
    ui.fill(on ? sx + 14 : sx + 2, sy + 2, 10, 10, Ui.WHITE);
    line();
  }

  private void choice(String head, String about, String[] options, int now, IntConsumer set) {
    title(head, about, w);
    y += 3;
    int gap = 4, each = (w - gap * (options.length - 1)) / options.length;
    for (int i = 0; i < options.length; i++) {
      int n = i, ox = x + i * (each + gap);
      boolean on = i == now, over = ui.hit(ox, y, each, 22, () -> apply(() -> set.accept(n)));
      ui.fill(ox, y, each, 22, on ? Ui.ACCENT : over ? Ui.selected : Ui.raised);
      ui.frame(ox, y, each, 22, on ? Ui.ACCENT : Ui.line);
      String s = Ui.cut(options[i], each - 6, false);
      ui.text(s, ox + (each - Ui.width(s) + 1) / 2, y + 8, on ? Ui.WHITE : Ui.text);
    }
    y += 22;
    line();
  }

  private void input(String head, String about, String hint, String action, Runnable run) {
    EditBox f = fields.get(next++);
    title(head, about, w);
    y += 3;
    int aw = action == null ? 0 : Ui.width(action) + 16;
    ui.input(f, x, y, aw == 0 ? w : w - aw - 4, 22, hint, () -> setFocused(f));
    if (action != null) ui.action(action, x + w - aw, y, 22, Ui.ACCENT, Ui.ACCENT_DARK, run);
    y += 22;
    line();
  }
}
