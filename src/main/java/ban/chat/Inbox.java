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
    return Presence.describe(name);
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
    desktop = new Desktop(this);
    symbols = null;
    popup = "";
    search =
        box(
            l + 26,
            top + 7,
            split - l - 33,
            mode == 1 ? "Ник игрока" : "Найти беседу",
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
                        active != null ? "Написать @" + active.name : "Написать сообщение…"))
                .build(
                    font,
                    r - split - 80,
                    30,
                    Component.literal(
                        active != null ? "Написать @" + active.name : "Написать сообщение…")));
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
    scroll = offset = 0;
    if (mode != 3) mode = 0;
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
      int bottom = desktop.bottom / desktop.scale - 6, ceiling = desktop.bar / desktop.scale + 6;
      symbols =
          Symbols.create(
              width - Math.max(4, 14 / desktop.scale),
              bottom,
              Math.min(180, bottom - ceiling),
              field(),
              () -> setFocused(input));
      if (symbols != null) addRenderableWidget(symbols);
      else {
        popup = "";
        status("Установите Symbol Chat, чтобы вставлять символы");
      }
    }
  }

  void newChat() {
    mode = mode == 1 ? 0 : 1;
    offset = 0;
    query = "";
    rebuildWidgets();
  }

  void friends() {
    mode = mode == 3 ? 0 : 3;
    offset = 0;
    search.setValue("");
  }

  void archive() {
    mode = mode == 2 ? 0 : 2;
    offset = 0;
    search.setValue("");
  }

  void settings() {
    minecraft.gui.setScreen(new Preferences(this));
  }


  static boolean contains(String value, String q) {
    return value.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT));
  }

  @Override
  boolean custom() {
    return true;
  }

  @Override
  void paint() {
    desktop.render(g, mx, my);
    g.nextStratum();
  }

  @Override
  public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
    if (symbols != null && symbols.isMouseOver(e.x(), e.y())) {
      setFocused(symbols);
      symbols.mouseClicked(e, twice);
      return true;
    }
    desktop.last = 0;
    if (symbols != null) {
      double sx = desktop.smileX / (double) desktop.scale, sy = desktop.smileY / (double) desktop.scale;
      boolean onButton = Math.abs(e.x() - sx) * desktop.scale < 16 && Math.abs(e.y() - sy) * desktop.scale < 16;
      if (!onButton) closePopup();
      if (!onButton) return super.mouseClicked(e, twice);
    }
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
    desktop.close();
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
    } else if (mode == 3) {
      // online first (here, then elsewhere), then by when they were last online
      book.friends.stream()
          .filter(n -> !n.equalsIgnoreCase(self()) && (query.isBlank() || contains(n, query)))
          .map(n -> book.threads.getOrDefault(n.toLowerCase(Locale.ROOT), new ThreadData(n)))
          .sorted(
              Comparator.comparingInt((ThreadData t) -> Presence.state(t.name).ordinal())
                  .thenComparing(Comparator.comparingLong((ThreadData t) -> Presence.lastSeen(t.name)).reversed())
                  .thenComparing(t -> t.name, String.CASE_INSENSITIVE_ORDER))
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
