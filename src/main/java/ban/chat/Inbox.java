package ban.chat;

import static ban.chat.BanChat.*;
import static ban.chat.Store.*;
import static com.mojang.blaze3d.platform.InputConstants.*;

import java.util.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;

/** The messenger: what is open and what keys and clicks do. {@link Desktop} draws it. */
final class Inbox extends Panel {
  enum Page { CHAT, FRIENDS, ARCHIVE, SAVED }

  enum Popup { NONE, SWITCH, EMOJI, MENU }

  /** A line of a context menu; a null action draws a separator. */
  record Item(String icon, String label, boolean danger, Runnable run) {}

  /** A line of the quick switcher. */
  record Found(String name, String detail, Message message) {}

  Page page = Page.CHAT;
  /** 0: online, 1: all friends, 2: everyone in Tab. */
  int friendsTab;
  ThreadData active;
  boolean stars;
  /** First message that was unread when the chat was opened. */
  Message fresh;
  /** Message to scroll to, and the one highlighted after that. */
  Message jump, lit;
  long litAt;

  /** Text being forwarded while the switcher asks for a recipient. */
  String forward;
  /** Chat the player marked unread by hand: stays unread until it is opened again. */
  private ThreadData keepUnread;

  EditBox search, pick, note;
  MultiLineEditBox input;
  final Desktop desktop = new Desktop(this);

  Popup popup = Popup.NONE;
  List<Item> menu = List.of();
  int menuX, menuY, chosen;
  /** Completion of {@code :name} in the composer. */
  List<Emoji.Symbol> suggestions = List.of();
  int suggestion;
  private String dismissed = "";
  private boolean enterHeld;

  Inbox(String open) {
    ThreadData t = open.isEmpty() ? null : book.threads.get(open.toLowerCase(Locale.ROOT));
    if (t == null) t = book.threads.get(book.selected);
    if (t == null || t.archived && open.isEmpty())
      t = book.threads.values().stream()
          .filter(a -> !a.archived)
          .max(Comparator.comparingLong(ThreadData::last))
          .orElse(null);
    if (t != null) enter(t);
    else page = Page.FRIENDS;
  }

  private void enter(ThreadData t) {
    active = t;
    keepUnread = null;
    fresh = null;
    int left = t.unread;
    for (int i = t.messages.size() - 1; i >= 0 && left > 0; i--)
      if (!t.messages.get(i).out) {
        fresh = t.messages.get(i);
        left--;
      }
    t.unread = 0;
    book.selected = t.name.toLowerCase(Locale.ROOT);
    dirty = true;
    stars = false;
    PepeLand.open(t.name);
  }

  MultilineTextField field() {
    return ((ban.chat.mixin.ComposerAccess) input).banChat$field();
  }

  /** The newest messages of this chat are on screen, so they count as read. */
  boolean reading(ThreadData t) {
    return active == t && page == Page.CHAT && desktop.messages.target < 4 && !stars && query().isEmpty();
  }

  String query() {
    return search == null ? "" : search.getValue().strip();
  }

  @Override
  protected void init() {
    clearWidgets();
    Emoji.refresh();
    search = box("Поиск", search == null ? "" : search.getValue(), 48);
    search.setResponder(s -> {
      desktop.messages.reset();
      desktop.list.reset();
    });
    pick = box("Поиск", "", 48);
    pick.setResponder(s -> {
      chosen = 0;
      desktop.emoji.reset();
    });
    note = box("Заметка", active == null ? "" : active.note, 200);
    note.setResponder(s -> {
      if (active != null && !s.equals(active.note)) {
        active.note = s;
        dirty = true;
      }
    });
    input = MultiLineEditBox.builder().setX(-4000).setY(-4000)
        .build(font, desktop.composerWidth() + 8, 30, Component.literal("Сообщение"));
    addWidget(input);
    input.setCharacterLimit(4096);
    input.setValue(active == null ? "" : active.draft);
    input.setValueListener(s -> {
      if (active != null) {
        active.draft = s;
        dirty = true;
      }
    });
    popup = Popup.NONE;
    focusMain();
  }

  void focusMain() {
    setFocused(page == Page.CHAT && active != null ? input : search);
  }

  // ---------------- navigation ----------------

  void choose(String name) {
    if (!valid(name) || name.equalsIgnoreCase(self())) {
      status("Введите ник другого игрока");
      return;
    }
    enter(book.thread(name));
    active.archived = false;
    show(Page.CHAT);
    note.setValue(active.note);
    input.setValue(active.draft);
  }

  void show(Page p) {
    closePopup();
    page = p;
    search.setValue("");
    desktop.messages.reset();
    desktop.list.reset();
    focusMain();
  }

  void openAt(ThreadData t, Message m) {
    choose(t.name);
    jump = m;
  }

  /** Next or previous chat of the list. */
  private void step(int by) {
    var rows = chats();
    if (rows.isEmpty()) return;
    int i = rows.indexOf(active);
    choose(rows.get(Math.floorMod(i < 0 ? 0 : i + by, rows.size())).name);
  }

  void settings() {
    minecraft.gui.setScreen(new Preferences(this));
  }

  void closePopup() {
    popup = Popup.NONE;
    menu = List.of();
    forward = null;
    focusMain();
  }

  void openSwitch() {
    forward = null;
    popup = Popup.SWITCH;
    pick.setValue("");
    foundFor = null;
    chosen = 0;
    setFocused(pick);
  }

  void toggleEmoji() {
    if (popup == Popup.EMOJI) {
      closePopup();
      return;
    }
    popup = Popup.EMOJI;
    pick.setValue("");
    setFocused(pick);
  }

  void openMenu(List<Item> items) {
    popup = Popup.MENU;
    menu = items;
    menuX = (int) ui.mx;
    menuY = (int) ui.my;
  }

  void link(java.net.URI uri) {
    ConfirmLinkScreen.confirmLinkNow(this, uri, false);
  }

  // ---------------- lists ----------------

  static boolean contains(String value, String q) {
    return value.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT));
  }

  private static final Comparator<ThreadData> ORDER =
      Comparator.comparing((ThreadData t) -> t.pinned).thenComparingLong(ThreadData::last).reversed();

  List<ThreadData> chats() {
    return book.threads.values().stream().filter(t -> !t.archived).sorted(ORDER).toList();
  }

  List<ThreadData> archived() {
    return book.threads.values().stream()
        .filter(t -> t.archived && contains(t.name, query())).sorted(ORDER).toList();
  }

  private static Set<String> tab() {
    var names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    if (mc().getConnection() != null)
      for (var p : mc().getConnection().getListedOnlinePlayers())
        if (valid(p.getProfile().name()) && !p.getProfile().name().equalsIgnoreCase(self()))
          names.add(p.getProfile().name());
    return names;
  }

  static boolean isOnline(String name) {
    var s = Presence.state(name);
    return s == Presence.State.HERE || s == Presence.State.ELSEWHERE;
  }

  /** Names for the friends page: online first, then by when they were last seen. */
  List<String> friends() {
    record Key(String name, int rank, long last) {}
    var names = friendsTab == 2 ? tab() : book.friends;
    return names.stream()
        .filter(n -> !n.equalsIgnoreCase(self()) && contains(n, query()))
        // read once per name: "last seen" of an online player is the current time and keeps moving
        .map(n -> {
          int rank = Math.min(2, Presence.state(n).ordinal());
          return new Key(n, rank, rank < 2 ? 0 : Presence.lastSeen(n));
        })
        .filter(k -> friendsTab != 0 || k.rank < 2)
        .sorted(Comparator.comparingInt(Key::rank)
            .thenComparing(Comparator.comparingLong(Key::last).reversed())
            .thenComparing(Key::name, String.CASE_INSENSITIVE_ORDER))
        .map(Key::name)
        .toList();
  }

  /** Quick switcher results: chats, friends, players in Tab, a new nick, then message text. */
  List<Found> found() {
    String q = pick.getValue().strip();
    long now = System.currentTimeMillis();
    if (!q.equals(foundFor) || now - foundAt > 1000) {
      foundFor = q;
      foundAt = now;
      found = find(q);
    }
    return found;
  }

  private List<Found> found = List.of();
  private String foundFor;
  private long foundAt;

  private List<Found> find(String q) {
    Map<String, Found> out = new LinkedHashMap<>();
    book.threads.values().stream().filter(t -> contains(t.name, q)).sorted(ORDER)
        .forEach(t -> out.put(t.name.toLowerCase(Locale.ROOT), new Found(t.name, t.archived ? "в архиве" : "", null)));
    if (!q.isEmpty()) {
      for (var names : List.of(book.friends, tab()))
        for (String n : names)
          if (contains(n, q)) out.putIfAbsent(n.toLowerCase(Locale.ROOT), new Found(n, names == book.friends ? "друг" : "на сервере", null));
      if (valid(q) && !q.equalsIgnoreCase(self()))
        out.putIfAbsent(q.toLowerCase(Locale.ROOT), new Found(q, "написать впервые", null));
    }
    List<Found> list = new ArrayList<>(out.values());
    // exact and prefix matches first
    list.sort(Comparator.comparingInt(f -> f.name.equalsIgnoreCase(q) ? 0 : f.name.toLowerCase(Locale.ROOT).startsWith(q.toLowerCase(Locale.ROOT)) ? 1 : 2));
    if (list.size() > 6) list = new ArrayList<>(list.subList(0, 6));
    if (q.length() >= 2 && forward == null) {
      List<Found> texts = new ArrayList<>();
      for (var t : book.threads.values())
        for (var m : t.messages) if (contains(m.text, q)) texts.add(new Found(t.name, m.text, m));
      texts.sort(Comparator.comparingLong((Found f) -> f.message.time).reversed());
      list.addAll(texts.subList(0, Math.min(5, texts.size())));
    }
    return list;
  }

  void pickFound(Found f) {
    if (forward != null) {
      String text = forward.replace(" ↵ ", "\n");
      choose(f.name);
      input.setValue(input.getValue().isBlank() ? text : input.getValue() + "\n" + text);
    } else if (f.message != null) openAt(book.thread(f.name), f.message);
    else choose(f.name);
  }

  // ---------------- actions ----------------

  void copy(String s) {
    minecraft.keyboardHandler.setClipboard(s);
    status("Скопировано");
  }

  void quote(Message m) {
    String s = m.text.replaceAll("^(> [^↵]*↵ )+", "").replace(" ↵ ", " ");
    if (s.codePointCount(0, s.length()) > 60) s = s.substring(0, s.offsetByCodePoints(0, 60)).strip() + "…";
    input.setValue("> " + s + "\n" + input.getValue());
    setFocused(input);
  }

  void retry(ThreadData t, Message m) {
    String problem = problem(t.name, m.text);
    if (problem != null) {
      status(problem);
      return;
    }
    t.messages.remove(m);
    dirty = true;
    enqueue(t.name, m.text);
  }

  void messageMenu(ThreadData t, Message m) {
    List<Item> items = new ArrayList<>();
    if (m.failed) items.add(new Item("send", "Отправить ещё раз", false, () -> retry(t, m)));
    String part = desktop.selection(t);
    if (!part.isEmpty()) items.add(new Item("copy", "Копировать выделенное", false, () -> copy(part)));
    items.add(new Item("quote", "Ответить с цитатой", false, () -> quote(m)));
    items.add(new Item("forward", "Переслать…", false, () -> {
      openSwitch();
      forward = m.text;
    }));
    items.add(new Item("copy", "Копировать текст", false, () -> copy(m.text.replace(" ↵ ", "\n"))));
    items.add(new Item("star", m.star ? "Убрать из избранного" : "В избранное", false, () -> {
      m.star = !m.star;
      dirty = true;
    }));
    if (m.remind > 0) items.add(new Item("clock", "Не напоминать", false, () -> m.remind = 0));
    else items.add(new Item("clock", "Напомнить…", false, () -> openMenu(List.of(
        remind(m, "Через 10 минут", 10), remind(m, "Через 30 минут", 30), remind(m, "Через час", 60),
        remind(m, "Через 3 часа", 180), remind(m, "Через сутки", 1440)))));
    if (!m.out) items.add(new Item("bell", "Пометить непрочитанным", false, () -> unread(t, m)));
    items.add(null);
    items.add(new Item("trash", "Удалить у себя", true, () -> {
      t.messages.remove(m);
      dirty = true;
    }));
    openMenu(items);
  }

  private static Item remind(Message m, String label, int minutes) {
    return new Item("clock", label, false, () -> {
      m.remind = System.currentTimeMillis() + minutes * 60_000L;
      status("Напомню " + label.toLowerCase(Locale.ROOT));
    });
  }

  private void unread(ThreadData t, Message from) {
    fresh = from;
    keepUnread = t;
    t.unread = (int) t.messages.stream().skip(t.messages.indexOf(from)).filter(m -> !m.out).count();
  }

  /** Saves the whole chat as a text file next to the mod's settings and copies its path. */
  void export(ThreadData t) {
    var stamp = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(java.time.ZoneId.systemDefault());
    var out = new StringBuilder();
    for (Message m : t.messages)
      out.append('[').append(stamp.format(java.time.Instant.ofEpochMilli(m.time))).append("] ")
          .append(m.out ? self() : t.name).append(": ").append(m.text.replace(" ↵ ", "\n    "))
          .append(m.failed ? "  (не доставлено)" : "").append('\n');
    var path = root.resolve("export").resolve(t.name + " " + java.time.LocalDate.now() + ".txt");
    try {
      java.nio.file.Files.createDirectories(path.getParent());
      java.nio.file.Files.writeString(path, out);
      minecraft.keyboardHandler.setClipboard(path.toAbsolutePath().toString());
      status("Сохранено, путь к файлу скопирован");
    } catch (java.io.IOException e) {
      org.slf4j.LoggerFactory.getLogger("BanChat").warn("Export failed", e);
      status("Не удалось сохранить файл");
    }
  }

  void statusMenu() {
    openMenu(List.of(
        new Item(opts.dnd ? "bell" : "check", "В сети", false, () -> dnd(false)),
        new Item(opts.dnd ? "check" : "mute", "Не беспокоить: без звука и уведомлений", false, () -> dnd(true))));
  }

  private static void dnd(boolean on) {
    opts.dnd = on;
    Store.save(BanChat.settings, opts);
  }

  /** Right-click on the send button. */
  void sendMenu() {
    if (parts().isEmpty()) return;
    openMenu(List.of(
        new Item("send", "Отправить сейчас", false, this::sendDraft),
        new Item("clock", "Отправить, когда зайдёт на сервер", false, this::holdDraft)));
  }

  void holdDraft() {
    var texts = sendable();
    if (texts == null) return;
    active.later.addAll(texts);
    dirty = true;
    input.setValue("");
    desktop.messages.reset();
  }

  void hold(ThreadData t, Message m) {
    t.messages.remove(m);
    t.later.add(m.text);
    dirty = true;
  }

  void heldMenu(ThreadData t, String text) {
    openMenu(List.of(
        new Item("send", "Отправить сейчас", false, () -> {
          if (t.later.remove(text)) enqueue(t.name, text);
        }),
        new Item("back", "Вернуть в поле ввода", false, () -> {
          if (t.later.remove(text)) input.setValue(text.replace(" ↵ ", "\n") + (input.getValue().isBlank() ? "" : "\n" + input.getValue()));
        }),
        new Item("trash", "Не отправлять", true, () -> t.later.remove(text))));
  }

  static String world() {
    var key = mc().level == null ? null : mc().level.dimension();
    return key == net.minecraft.world.level.Level.OVERWORLD ? "Верхний мир"
        : key == net.minecraft.world.level.Level.NETHER ? "Незер"
        : key == net.minecraft.world.level.Level.END ? "Энд" : "другой мир";
  }

  /** Puts the player's own position into the draft. */
  void place() {
    if (minecraft.player == null) return;
    var p = minecraft.player.blockPosition();
    field().insertText("[" + p.getX() + " " + p.getY() + " " + p.getZ() + ", " + world() + "]");
    setFocused(input);
  }

  record Saved(ThreadData thread, Message message) {}

  /** Starred messages of all chats, newest first. */
  List<Saved> saved() {
    List<Saved> out = new ArrayList<>();
    for (var t : book.threads.values())
      for (var m : t.messages) if (m.star && (contains(m.text, query()) || contains(t.name, query()))) out.add(new Saved(t, m));
    out.sort(Comparator.comparingLong((Saved s) -> s.message.time).reversed());
    return out;
  }

  void chatMenu(ThreadData t) {
    boolean known = book.threads.containsValue(t);
    List<Item> items = new ArrayList<>();
    if (t != active || page != Page.CHAT) items.add(new Item("chat", "Открыть переписку", false, () -> choose(t.name)));
    if (t.unread > 0) items.add(new Item("check", "Пометить прочитанным", false, () -> t.unread = 0));
    if (nearby(t.name)) items.add(new Item("phone", "Позвать в голосовую группу", false, () -> invite(t.name)));
    items.add(new Item("copy", "Копировать ник", false, () -> copy(t.name)));
    if (opts.heads) items.add(new Item("user", "Обновить скин", false, () -> heads.refresh(t.name)));
    if (book.threads.values().stream().filter(a -> a.unread > 0).count() > 1)
      items.add(new Item("check", "Прочитать все чаты", false, () -> book.threads.values().forEach(a -> a.unread = 0)));
    if (known) {
      items.add(new Item("pin", t.pinned ? "Открепить" : "Закрепить", false, () -> t.pinned = !t.pinned));
      items.add(new Item(t.muted ? "bell" : "mute", t.muted ? "Включить уведомления" : "Отключить уведомления", false, () -> t.muted = !t.muted));
      items.add(new Item("eye", t.watch ? "Не сообщать о входе" : "Сообщить, когда зайдёт", false, () -> t.watch = !t.watch));
      if (!t.messages.isEmpty()) items.add(new Item("save", "Сохранить переписку в файл", false, () -> export(t)));
      items.add(null);
      items.add(new Item("archive", t.archived ? "Вернуть из архива" : "Убрать в архив", false, () -> archive(t)));
      items.add(new Item("trash", "Удалить переписку…", true, () -> openMenu(List.of(
          new Item("trash", "Да, удалить навсегда: " + t.name, true, () -> delete(t)),
          new Item("back", "Оставить", false, () -> {})))));
    }
    openMenu(items);
  }

  void archive(ThreadData t) {
    t.archived = !t.archived;
    dirty = true;
    if (t.archived && t == active) leave();
  }

  private void delete(ThreadData t) {
    book.threads.values().remove(t);
    outbox.removeIf(q -> q.peer().equalsIgnoreCase(t.name));
    dirty = true;
    if (t == active) leave();
  }

  /** The open chat is gone from the list: go to the next one. */
  private void leave() {
    active = null;
    book.selected = "";
    var rows = chats();
    if (rows.isEmpty()) {
      input.setValue("");
      show(Page.FRIENDS);
    } else choose(rows.getFirst().name);
  }

  void run(Item item) {
    closePopup();
    item.run.run();
    dirty = true;
  }

  // ---------------- composer ----------------

  /** The draft cut into messages that fit the server's command limit. */
  List<String> parts() {
    List<String> out = new ArrayList<>();
    String rest = input.getValue();
    int max = 255 - book.command.length() - active.name.length() - 2;
    while (!rest.isBlank()) {
      var part = Compose.first(rest, max);
      if (part.wire().isBlank()) break;
      out.add(part.wire());
      rest = part.rest();
    }
    return out;
  }

  /** Checked parts of the draft, or null after telling what is wrong. */
  private List<String> sendable() {
    if (active == null) return null;
    var parts = parts();
    if (parts.isEmpty()) return null;
    if (parts.size() > 5) {
      status("Слишком длинно: выйдет " + parts.size() + " сообщений подряд, можно не больше 5");
      return null;
    }
    for (String s : parts) {
      String problem = problem(active.name, s);
      if (problem != null) {
        status(problem);
        return null;
      }
    }
    return parts;
  }

  void sendDraft() {
    var parts = sendable();
    if (parts == null) return;
    keepUnread = null;
    input.setValue("");
    if (stars || !query().isEmpty()) {
      stars = false;
      search.setValue("");
    }
    fresh = null;
    desktop.messages.reset();
    for (String s : parts) enqueue(active.name, s);
    setFocused(input);
  }

  void insert(String symbol) {
    field().insertText(symbol);
    Emoji.used(symbol);
  }

  private String typedName() {
    String s = input.getValue();
    int cur = field().cursor(), at = cur;
    while (at > 0 && (Character.isLetterOrDigit(s.charAt(at - 1)) || s.charAt(at - 1) == '_')) at--;
    if (at == 0 || s.charAt(at - 1) != ':' || cur - at < 2) return "";
    if (at > 1 && !Character.isWhitespace(s.charAt(at - 2)) && !Emoji.is(s.codePointBefore(at - 1))) return "";
    return s.substring(at, cur);
  }

  void updateSuggestions() {
    String name = active == null || page != Page.CHAT || !input.isFocused() ? "" : typedName();
    if (name.isEmpty()) dismissed = "";
    var found = name.isEmpty() || name.equals(dismissed) ? List.<Emoji.Symbol>of() : Emoji.search(name, 7);
    if (!found.equals(suggestions)) suggestion = 0;
    suggestions = found;
  }

  void complete(Emoji.Symbol s) {
    int n = typedName().length() + 1;
    var f = field();
    f.setSelecting(false);
    f.deleteText(-n);
    insert(s.text());
    suggestions = List.of();
    setFocused(input);
  }

  // ---------------- drawing and input ----------------

  @Override
  void paint() {
    if (active != null && active.unread > 0 && active != keepUnread && reading(active)) {
      active.unread = 0;
      dirty = true;
    }
    updateSuggestions();
    desktop.draw(ui);
  }

  @Override
  public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
    boolean composer = desktop.inComposer(ui.toUnits(e.x()), ui.toUnits(e.y())) && popup != Popup.MENU && popup != Popup.SWITCH;
    if (e.button() == MOUSE_BUTTON_LEFT && composer) {
      ui.mx = ui.toUnits(e.x());
      ui.my = ui.toUnits(e.y());
      if (popup == Popup.EMOJI) closePopup();
      desktop.unmark();
      setFocused(input);
      field().setSelecting(e.hasShiftDown());
      field().seekCursor(Whence.ABSOLUTE, desktop.indexAt(ui.mx, ui.my));
      if (twice) field().selectWordAtCursor();
      desktop.selecting = !twice;
      return true;
    }
    boolean plain = popup == Popup.NONE, done = super.mouseClicked(e, twice);
    if (!done && plain && e.button() == MOUSE_BUTTON_LEFT) {
      focusMain();
      if (desktop.mark(ui.mx, ui.my, e.hasShiftDown(), twice)) {
        // one selection at a time, so Ctrl+C is never ambiguous
        field().setSelecting(false);
        field().seekCursor(Whence.RELATIVE, 0);
      } else desktop.unmark();
    }
    return true;
  }

  @Override
  public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
    if (!desktop.selecting) return super.mouseDragged(e, dx, dy);
    field().setSelecting(true);
    field().seekCursor(Whence.ABSOLUTE, desktop.indexAt(ui.toUnits(e.x()), ui.toUnits(e.y())));
    return true;
  }

  @Override
  public boolean mouseReleased(MouseButtonEvent e) {
    desktop.selecting = false;
    if (e.button() == MOUSE_BUTTON_LEFT) desktop.markDone();
    return super.mouseReleased(e);
  }

  @Override
  public boolean mouseScrolled(double x, double y, double dx, double dy) {
    desktop.wheel(ui.toUnits(x), dy);
    return true;
  }

  @Override
  public boolean keyReleased(KeyEvent e) {
    if (e.key() == KEY_RETURN || e.key() == KEY_NUMPADENTER) enterHeld = false;
    return super.keyReleased(e);
  }

  @Override
  public boolean charTyped(CharacterEvent e) {
    if (getFocused() == null) focusMain();
    return super.charTyped(e);
  }

  @Override
  public boolean keyPressed(KeyEvent e) {
    int k = e.key();
    boolean enter = k == KEY_RETURN || k == KEY_NUMPADENTER;
    if (enter) {
      if (enterHeld) return true;
      enterHeld = true;
    }
    if (k == KEY_ESCAPE) return escape();
    if (e.hasControlDown() && k == KEY_K) {
      if (e.hasShiftDown() || popup == Popup.SWITCH || !(input.isFocused() && field().hasSelection())) {
        if (popup == Popup.SWITCH) closePopup();
        else openSwitch();
        return true;
      }
    }
    if (popup == Popup.SWITCH) {
      var found = found();
      if (k == KEY_UP || k == KEY_DOWN) chosen = found.isEmpty() ? 0 : Math.floorMod(chosen + (k == KEY_UP ? -1 : 1), found.size());
      else if (enter) {
        if (chosen < found.size()) pickFound(found.get(chosen));
      } else pick.keyPressed(e);
      return true;
    }
    if (popup == Popup.EMOJI && pick.isFocused()) {
      if (enter) {
        var found = Emoji.search(pick.getValue(), 1);
        if (!found.isEmpty()) {
          insert(found.getFirst().text());
          closePopup();
        }
      } else pick.keyPressed(e);
      return true;
    }
    if (popup == Popup.MENU) return true;
    if ((e.isCopy() || e.hasControlDown() && k == KEY_C) && desktop.marked() && active != null) {
      copy(desktop.selection(active));
      return true;
    }
    if (e.hasAltDown() && (k == KEY_UP || k == KEY_DOWN)) {
      step(k == KEY_UP ? -1 : 1);
      return true;
    }
    if (e.hasControlDown() && k == KEY_F) {
      setFocused(search);
      return true;
    }
    if (e.hasControlDown() && k == KEY_E && page == Page.CHAT && active != null) {
      toggleEmoji();
      return true;
    }
    if (page == Page.CHAT && (k == KEY_PAGEUP || k == KEY_PAGEDOWN)) {
      desktop.messages.wheel((k == KEY_PAGEUP ? 1 : -1) * desktop.view * .9);
      return true;
    }
    if (search.isFocused() || note.isFocused()) {
      if (enter) focusMain();
      else if (k != KEY_TAB) ((EditBox) getFocused()).keyPressed(e);
      return true;
    }
    if (page != Page.CHAT || active == null) return true;
    if (!suggestions.isEmpty()) {
      if (k == KEY_UP || k == KEY_DOWN) {
        suggestion = Math.floorMod(suggestion + (k == KEY_UP ? -1 : 1), suggestions.size());
        return true;
      }
      if (enter || k == KEY_TAB) {
        complete(suggestions.get(suggestion));
        return true;
      }
    }
    setFocused(input);
    if (enter) {
      if (e.hasShiftDown()) field().insertText("\n");
      else sendDraft();
      return true;
    }
    if (k == KEY_TAB) return true;
    if (k == KEY_UP && input.getValue().isEmpty()) {
      for (Message m : active.messages.reversed())
        if (m.out) {
          input.setValue(m.text.replace(" ↵ ", "\n"));
          break;
        }
      return true;
    }
    if (e.hasControlDown()) {
      String mark = switch (k) {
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
        if (sel.isEmpty()) {
          f.setSelecting(false);
          f.seekCursor(Whence.RELATIVE, -mark.length());
        }
        return true;
      }
    }
    input.keyPressed(e);
    return true;
  }

  private boolean escape() {
    if (popup != Popup.NONE) closePopup();
    else if (desktop.marked()) desktop.unmark();
    else if (!suggestions.isEmpty()) dismissed = typedName();
    else if (!query().isEmpty()) {
      search.setValue("");
      focusMain();
    } else if (stars) stars = false;
    else if ((search.isFocused() || note.isFocused()) && page == Page.CHAT) focusMain();
    else onClose();
    return true;
  }

  @Override
  public void removed() {
    save();
  }
}
