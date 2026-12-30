package ban.chat;

import static ban.chat.BanChat.*;
import static ban.chat.Panel.cost;
import static com.mojang.blaze3d.platform.InputConstants.*;

import java.nio.file.*;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.input.*;

/**
 * Checks the messenger in a real client and takes screenshots. Environment: BANCHAT_PACKS adds
 * resource packs, BANCHAT_PART runs only {@code ui} or only {@code world}.
 */
public class UiTest implements FabricClientGameTest {
  private static final long DAY = 86_400_000L;

  /** BANCHAT_PACKS=/a.zip:/b.zip enables real resource packs. */
  private static void packs(ClientGameTestContext c) {
    String list = System.getenv("BANCHAT_PACKS");
    if (list == null || list.isBlank()) return;
    c.runOnClient(mc -> {
      var repo = mc.getResourcePackRepository();
      var ids = new java.util.ArrayList<>(repo.getSelectedIds());
      try {
        for (String path : list.split(":")) {
          var from = Path.of(path);
          var dir = mc.getResourcePackDirectory();
          Files.createDirectories(dir);
          Files.copy(from, dir.resolve(from.getFileName()), StandardCopyOption.REPLACE_EXISTING);
          ids.add("file/" + from.getFileName());
        }
      } catch (java.io.IOException e) {
        throw new java.io.UncheckedIOException(e);
      }
      repo.reload();
      repo.setSelected(ids);
      mc.reloadResourcePacks();
    });
    c.waitTicks(20);
    c.waitFor(mc -> mc.gui.overlay() == null, 1200);
  }

  private static void check(boolean ok, String what) {
    if (!ok) throw new AssertionError(what);
  }

  private static void on(ClientGameTestContext c, Consumer<Inbox> run) {
    c.runOnClient(mc -> run.accept((Inbox) mc.gui.screen()));
  }

  /** Moves the real mouse to a point given in interface units. */
  private static void mouse(ClientGameTestContext c, double x, double y) {
    int scale = c.computeOnClient(mc -> Ui.unit());
    c.getInput().setCursorPos(x * scale, y * scale);
    c.waitTicks(2);
  }

  private static void click(ClientGameTestContext c, double x, double y, int button) {
    mouse(c, x, y);
    c.getInput().pressMouse(button);
    c.waitTicks(3);
  }

  private static void shot(ClientGameTestContext c, String name) {
    c.waitTicks(8);
    c.takeScreenshot(name);
  }

  private static void size(ClientGameTestContext c, int w, int h, int gui) {
    c.getInput().resizeWindow(w, h);
    c.runOnClient(mc -> mc.options.guiScale().set(gui));
    c.waitTicks(4);
  }

  @Override
  public void runTest(ClientGameTestContext c) {
    String part = System.getenv().getOrDefault("BANCHAT_PART", "");
    c.waitTicks(6);
    packs(c);
    history(c);
    if (!part.equals("world")) ui(c);
    if (!part.equals("ui")) world(c);
  }

  /** BANCHAT_HISTORY=/dir opens and scrolls every chat of real history files, without saving. */
  private static void history(ClientGameTestContext c) {
    String dir = System.getenv("BANCHAT_HISTORY");
    if (dir == null || dir.isBlank()) return;
    List<Path> files;
    try (var list = Files.list(Path.of(dir))) {
      files = list.filter(f -> f.toString().endsWith(".json")).toList();
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
    for (Path f : files) {
      c.runOnClient(mc -> {
        opts.heads = false; // do not look up real nicks from a test
        book = Store.load(f, new Store.Book());
        check(Store.error.isEmpty(), Store.error);
        mc.gui.setScreen(new Inbox(""));
      });
      c.waitTicks(3);
      var names = c.computeOnClient(mc -> book.threads.values().stream().map(t -> t.name).toList());
      for (String name : names) {
        on(c, i -> i.choose(name));
        c.waitTicks(1);
        on(c, i -> i.desktop.messages.wheel(1e6));
        c.waitTicks(1);
      }
      System.out.println("BANCHAT history file ok, chats: " + names.size());
    }
    c.runOnClient(mc -> {
      mc.gui.setScreen(null);
      book = new Store.Book();
      opts.heads = true;
      dirty = false;
    });
  }

  private static void say(String line, long ago) {
    game(line);
    long t = System.currentTimeMillis() - ago;
    for (var thread : book.threads.values())
      for (var m : thread.messages) if (System.currentTimeMillis() - m.time < 3) m.time = t;
    try {
      Thread.sleep(5);
    } catch (InterruptedException e) {
      throw new IllegalStateException(e);
    }
  }

  private static void ui(ClientGameTestContext c) {
    size(c, 3840, 2160, 4);
    c.runOnClient(mc -> {
      opts.sound = opts.popups = false;
      say("[13:49:23] ✉✉✉ [surqq ➜ Вы]: дарова кстати я тебя видел", DAY * 3);
      say("[Вы ➜ surqq]: Привет! Где встречаемся?", DAY * 3 - 60_000);
      say("[surqq ➜ Вы]: На **спавне**, около *портала* ♥ 😎", DAY * 3 - 120_000);
      say("[surqq ➜ Вы]: карта тут https://map.pepeland.net/#world, смотри", DAY * 3 - 130_000);
      say("[Вы ➜ surqq]: > карта тут, смотри ↵ О, спасибо, `x=120 z=-450` беру \ue0a6", DAY + 60_000);
      say("[Вы ➜ surqq]: 😎\ue0a1\ue0a6", DAY + 50_000);
      say("[surqq ➜ Вы]: Слушай, я там достроил ферму железа, она даёт примерно четыре стака в час, но сундуки уже забиты, надо будет вечером сделать сортировщик и вынести всё на склад, поможешь?", 7_200_000);
      say("[surqq ➜ Вы]: \ue0a2 жду", 7_190_000);
      say("[Notch ➜ Вы]: Уже у портала", 600_000);
      say("[jeb_ ➜ Вы]: Где вы?", 500_000);
      say("[Вы ➜ Very_Long_Nick16]: спасиб", 400_000);
      book.thread("Notch").pinned = true;
      book.thread("jeb_").muted = true;
      book.friends = new java.util.ArrayList<>(java.util.List.of("surqq", "Notch", "Dinnerbone"));
      Presence.report("surqq", "Ванилла-1", "friends", 0);
      Presence.report("Dinnerbone", null, "friends", System.currentTimeMillis() - 7_200_000);
      var i = new Inbox("");
      mc.gui.setScreen(i);
      i.choose("surqq");
      check(i.active.messages.size() == 8, "messages");
      check(i.fresh != null, "unread mark");
      i.input.setValue("Буду через минуту");
      i.keyPressed(new KeyEvent(KEY_RETURN, 0, 0));
      i.keyReleased(new KeyEvent(KEY_RETURN, 0, 0));
      check(i.input.getValue().equals("Буду через минуту"), "draft kept while offline");
      i.field().insertText("\nЖди меня \ue0a6 😎");
      check(Compose.render("**тест** ↵ ~~строка~~", true).getString().equals("тест\nстрока"), "markdown");
      i.choose("Very_Long_Nick16");
      i.choose("surqq");
      check(i.input.getValue().startsWith("Буду через минуту\nЖди меня"), "draft");
      until = 0;
    });
    mouse(c, 940, 530);
    c.waitTicks(60);
    shot(c, "chat");
    // drag over two messages, copy with Ctrl+C; then a double click selects a word
    double[] from = c.computeOnClient(mc -> ((Inbox) mc.gui.screen()).desktop.rowOf(((Inbox) mc.gui.screen()).active.messages.get(1), 0));
    double[] to = c.computeOnClient(mc -> ((Inbox) mc.gui.screen()).desktop.rowOf(((Inbox) mc.gui.screen()).active.messages.get(2), 0));
    mouse(c, from[0] + c.computeOnClient(mc -> Ui.width("Привет! ")) + 1, from[1]);
    c.getInput().holdMouse(MOUSE_BUTTON_LEFT);
    c.waitTicks(2);
    mouse(c, to[0] + 11, to[1]);
    shot(c, "selection");
    c.getInput().releaseMouse(MOUSE_BUTTON_LEFT);
    c.waitTicks(2);
    on(c, i -> {
      String got = i.desktop.selection(i.active);
      check(got.matches("(?s)\\[.*] Player0: Где встречаемся\\?\\n\\[.*] surqq: На"), "selection: " + got);
      i.keyPressed(new KeyEvent(KEY_C, 0, MOD_CONTROL));
      check(mc().keyboardHandler.getClipboard().equals(got), "copied selection");
      i.keyPressed(new KeyEvent(KEY_ESCAPE, 0, 0));
      check(!i.desktop.marked() && mc().gui.screen() == i, "Esc clears the selection first");
      check(i.desktop.mark(from[0] + 3, from[1], false, true) && i.desktop.selection(i.active).equals("Привет!"), "word");
      // a wrapped message is copied without line breaks
      var m = i.active.messages.get(6);
      double[] row = i.desktop.rowOf(m, 0), last = i.desktop.rowOf(m, 1);
      i.desktop.mark(row[0], row[1], false, false);
      i.desktop.mark(last[0] + 2000 > i.desktop.right - 8 ? i.desktop.right - 8 : last[0] + 2000, last[1], true, false);
      check(i.desktop.selection(i.active).equals(m.text), "wrapped: " + i.desktop.selection(i.active));
      i.desktop.unmark();
      until = 0;
    });
    // hover, then the context menu of the same message
    mouse(c, 500, 395);
    shot(c, "hover");
    c.getInput().pressMouse(MOUSE_BUTTON_RIGHT);
    shot(c, "message_menu");
    on(c, i -> {
      check(i.popup == Inbox.Popup.MENU, "message menu");
      i.closePopup();
      i.chatMenu(i.active);
    });
    shot(c, "chat_menu");
    on(c, Inbox::closePopup);
    on(c, Inbox::openSwitch);
    shot(c, "switcher");
    on(c, i -> {
      i.pick.setValue("порт");
      check(i.found().stream().anyMatch(f -> f.message() != null), "text search");
    });
    shot(c, "switcher_text");
    on(c, i -> {
      i.closePopup();
      i.toggleEmoji();
    });
    mouse(c, 700, 300);
    shot(c, "emoji");
    if (System.getenv("BANCHAT_PACKS") != null) {
      on(c, i -> {
        check(Emoji.tabs().getFirst().pack(), "pack tab is first");
        i.pick.setValue("peepo");
        check(!Emoji.search("peepo", 9).isEmpty(), "pack emotes are named");
      });
      shot(c, "emoji_search");
      on(c, i -> {
        i.closePopup();
        i.input.setValue("ура :peepo");
        i.updateSuggestions();
        check(!i.suggestions.isEmpty(), "suggestions");
      });
      shot(c, "suggestions");
      on(c, i -> {
        i.keyPressed(new KeyEvent(KEY_TAB, 0, 0));
        String v = i.input.getValue();
        check(v.startsWith("ура ") && v.length() == 5 && Emoji.pack(v.codePointAt(4)), "completion: " + v);
      });
    }
    on(c, i -> {
      i.closePopup();
      i.search.setValue("ферм");
    });
    shot(c, "search");
    on(c, i -> {
      i.search.setValue("");
      i.quote(i.active.messages.getFirst());
      check(i.input.getValue().startsWith("> дарова"), "quote");
      i.input.setValue("слово ".repeat(80));
      check(i.parts().size() == 2 && i.parts().stream().allMatch(s -> s.length() <= 255), "split");
    });
    shot(c, "long_draft");
    on(c, i -> {
      i.input.setValue("");
      i.active.messages.getLast().failed = false;
      i.friendsTab = 1;
      i.show(Inbox.Page.FRIENDS);
    });
    shot(c, "friends");
    on(c, i -> {
      i.show(Inbox.Page.ARCHIVE);
    });
    shot(c, "archive");
    on(c, i -> {
      var t = book.thread("surqq");
      t.messages.get(3).star = t.messages.get(5).star = t.messages.get(6).star = true;
      i.show(Inbox.Page.SAVED);
      check(i.saved().size() == 3 && i.saved().getFirst().message() == t.messages.get(6), "saved page");
    });
    shot(c, "saved");
    on(c, i -> {
      var t = book.thread("surqq");
      Store.Message m = t.messages.get(6);
      i.choose("surqq");
      i.messageMenu(t, m);
      i.run(i.menu.stream().filter(x -> x != null && x.label().startsWith("Переслать")).findFirst().orElseThrow());
      check(i.popup == Inbox.Popup.SWITCH && m.text.equals(i.forward), "forward asks for a recipient");
      i.pickFound(new Inbox.Found("Notch", "", null));
      check(i.active.name.equals("Notch") && i.input.getValue().equals(m.text), "forward fills the draft");
      i.input.setValue("");
      i.choose("surqq");
      i.messageMenu(t, m);
      i.run(i.menu.stream().filter(x -> x != null && x.label().startsWith("Пометить")).findFirst().orElseThrow());
    });
    c.waitTicks(5);
    on(c, i -> {
      var t = book.thread("surqq");
      check(t.unread == 2, "marked unread stays unread: " + t.unread);
      i.choose("surqq");
      check(t.unread == 0, "opening reads it");
      // join alert: only after a real absence
      until = 0;
      Later.watch(t, false, 1000);
      Later.watch(t, true, 5000);
      check(until == 0, "short absence is quiet");
      Later.watch(t, false, 10_000);
      Later.watch(t, true, 100_000);
      check(until > 0 && noticeFrom.equals("surqq"), "join alert");
      until = 0;
      noticeFrom = "";
      var place = Compose.PLACE;
      check(place.matcher("база [120 64 -450, Незер] тут").find() && place.matcher("иди на 1200 64 -450").find(), "coordinates");
      check(!place.matcher("1 2 3 раз, 30.12.2026, 10 20 30").find(), "not coordinates");
    });
    // a long history keeps its place when new messages come
    on(c, i -> {
      for (int n = 0; n < 60; n++) game("[Notch ➜ Вы]: Сообщение номер " + n);
      i.choose("Notch");
      i.desktop.messages.reset();
    });
    c.waitTicks(4);
    on(c, i -> i.desktop.messages.wheel(500));
    c.waitTicks(20);
    int before = c.computeOnClient(mc -> ((Inbox) mc.gui.screen()).desktop.messages.at());
    c.runOnClient(mc -> {
      game("[Notch ➜ Вы]: Ещё одно");
      game("[Notch ➜ Вы]: И ещё");
    });
    shot(c, "history");
    on(c, i -> {
      check(i.desktop.messages.at() > before, "scroll anchor");
      check(i.active.unread == 2, "unread while scrolled: " + i.active.unread);
      i.desktop.messages.target = 0;
    });
    c.waitTicks(20);
    on(c, i -> check(i.active.unread == 0, "read at the bottom"));
    // a full history of 5000 must stay smooth
    on(c, i -> {
      var t = book.thread("Notch");
      for (int n = 0; n < 5000; n++) t.messages.add(new Store.Message("Длинная история, сообщение " + n + " про ферму и склад", n % 3 == 0, false));
    });
    c.waitTicks(20);
    on(c, i -> cost = new long[] {0, 0});
    c.waitTicks(60);
    on(c, i -> {
      double ms = cost[0] / 1e6 / Math.max(1, cost[1]);
      System.out.println("BANCHAT frame cost with 5000 messages: " + ms + " ms over " + cost[1] + " frames");
      check(ms < 8, "slow frame: " + ms + " ms");
      cost = null;
      book.thread("Notch").messages.clear();
    });
    // the order of many online friends must not depend on the clock
    on(c, i -> {
      var real = book.friends;
      book.friends = new java.util.ArrayList<>();
      for (int n = 0; n < 200; n++) {
        book.friends.add("Friend_" + n * 7919 % 1000);
        Presence.report("Friend_" + n * 7919 % 1000, "X", "friends", 0);
      }
      i.friendsTab = 1;
      var first = i.friends();
      for (int n = 0; n < 2000; n++) check(first.equals(i.friends()), "friends order");
      book.friends = real;
    });
    for (int n = 0; n < Preferences.PAGES.length; n++) {
      int page = n;
      c.runOnClient(mc -> {
        if (!(mc.gui.screen() instanceof Preferences)) mc.gui.setScreen(new Preferences((Inbox) mc.gui.screen()));
        ((Preferences) mc.gui.screen()).page(page);
      });
      shot(c, "settings_" + n);
    }
    c.runOnClient(mc -> ((Preferences) mc.gui.screen()).onClose());
    on(c, i -> i.choose("surqq"));
    for (int n = 1; n < 3; n++) {
      int theme = n;
      c.runOnClient(mc -> Ui.theme(theme));
      shot(c, "theme_" + n);
    }
    c.runOnClient(mc -> Ui.theme(0));
    size(c, 1920, 1080, 4);
    shot(c, "fullhd");
    size(c, 854, 480, 2);
    shot(c, "small");
    c.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen()));
    c.waitTicks(3);
  }

  private static void world(ClientGameTestContext c) {
    try (var world = c.worldBuilder().create()) {
      c.waitFor(mc -> mc.player != null && mc.gui.screen() == null, 600);
      size(c, 3840, 2160, 4);
      c.runOnClient(mc -> {
        opts.sound = false;
        opts.popups = true;
        game("[Notch ➜ Вы]: Заходи на спавн, покажу новую ферму \ue0a6 она уже почти готова, осталось только провести редстоун");
        check(until > System.currentTimeMillis() && noticeFrom.equals("Notch"), "banner " + notice);
      });
      shot(c, "hud");
      c.getInput().pressKey(KEY_T);
      shot(c, "chat_button");
      c.getInput().pressKey(KEY_ESCAPE);
      c.waitTicks(2);
      c.getInput().pressKey(KEY_Y);
      c.waitForScreen(Inbox.class);
      on(c, i -> check(i.active.name.equals("Notch"), "the key opens the chat from the notification"));
      c.runOnClient(mc -> {
        opts.popups = false;
        mc.gui.setScreen(null);
      });
      if (FabricLoader.getInstance().isModLoaded("voicechat")) voice(c);
      c.getInput().pressKey(KEY_Y);
      c.waitForScreen(Inbox.class);
      on(c, i -> {
        i.choose("ExampleUser");
        i.input.setValue("first\nsecond");
        check(!nearby("ExampleUser"), "Offline voice invite");
      });
      c.getInput().pressKey(KEY_RETURN);
      c.waitTicks(6);
      on(c, i -> {
        var t = book.thread("ExampleUser");
        check(t.messages.size() == 1 && t.messages.getFirst().text.equals("first ↵ second"), "Command");
        check(t.messages.getFirst().failed, "Missing failure status");
        check(i.input.getValue().isEmpty(), "Composer is cleared");
      });
      shot(c, "failed");
      c.waitTicks(40);
      // two at once: the second one waits for the pause and goes by itself
      on(c, i -> {
        i.input.setValue("one");
        i.sendDraft();
        i.input.setValue("two");
        i.sendDraft();
        check(outbox.size() == 1, "queue " + outbox.size());
      });
      shot(c, "queued");
      c.waitTicks(50);
      on(c, i -> {
        var t = book.thread("ExampleUser");
        check(outbox.isEmpty() && t.messages.size() == 3 && t.messages.getLast().text.equals("two"), "queue is sent");
        game("[Вы ➜ ExampleUser]: two");
        check(t.messages.size() == 3 && !t.messages.getLast().pending, "Echo");
        i.input.setValue("three");
        i.sendDraft();
        i.input.setValue("four");
        i.sendDraft();
      });
      // held until the player joins, then sent by itself
      on(c, i -> {
        i.input.setValue("позже");
        i.holdDraft();
        i.input.setValue("база тут: ");
        i.place();
        check(i.input.getValue().matches("база тут: \\[-?\\d+ -?\\d+ -?\\d+, Верхний мир]"), "place " + i.input.getValue());
        game("[ExampleUser ➜ Вы]: приходи [1200 70 -1200, Верхний мир]");
        opts.dnd = true;
        var t = book.thread("ExampleUser");
        check(t.later.size() == 1, "held");
        check(Desktop.distance("[1200 70 -1200, Верхний мир]").contains("северо-восток"), Desktop.distance("[1200 70 -1200, Верхний мир]"));
        check(!Desktop.distance("[1200 70 -1200, Незер]").contains("Расстояние"), "other world");
      });
      shot(c, "held");
      on(c, i -> {
        opts.dnd = false;
        var t = book.thread("ExampleUser");
        int before = t.messages.size();
        Later.deliver(t, true);
        check(t.later.size() == 1, "waits for a second check");
        Later.deliver(t, true);
        check(t.later.isEmpty() && t.messages.size() + outbox.size() > before, "delivered");
        var m = t.messages.getFirst();
        m.remind = 1;
        until = 0;
        Later.tick();
        check(m.remind == 0 && until > 0 && notice.startsWith("Напоминание"), "reminder");
        i.export(t);
        check(mc().keyboardHandler.getClipboard().endsWith(".txt") && Files.exists(Path.of(mc().keyboardHandler.getClipboard())), "export");
      });
      // composer: mouse puts the cursor and selects
      c.waitTicks(50);
      on(c, i -> i.input.setValue("hello world"));
      c.waitTicks(3);
      int[] at = c.computeOnClient(mc -> {
        var d = ((Inbox) mc.gui.screen()).desktop;
        return new int[] {d.left + 16 + Ui.width("hello") + 1, d.bottom + 13};
      });
      click(c, at[0], at[1], MOUSE_BUTTON_LEFT);
      on(c, i -> {
        check(i.field().cursor() == 5, "cursor " + i.field().cursor());
      });
      c.getInput().holdMouse(MOUSE_BUTTON_LEFT);
      c.waitTicks(2);
      mouse(c, at[0] + 200, at[1]);
      c.getInput().releaseMouse(MOUSE_BUTTON_LEFT);
      c.waitTicks(2);
      on(c, i -> {
        check(i.field().getSelectedText().equals(" world"), "composer drag: " + i.field().getSelectedText());
        mc().gui.setScreen(null);
      });
    }
  }

  private static void voice(ClientGameTestContext c) {
    c.waitTicks(35);
    var result = new java.util.concurrent.atomic.AtomicReference<String>();
    var error = new java.util.concurrent.atomic.AtomicReference<String>();
    c.runOnClient(mc -> Voice.invite("ExampleUser", opts.voice, result::set, error::set));
    c.waitFor(mc -> result.get() != null || error.get() != null, 300);
    if (error.get() != null) throw new AssertionError(error.get());
    check(result.get().matches(".*BanChat-[a-f0-9]{16}.*[0-9]{4}$"), "Group creation");
    String initial = result.get();
    result.set(null);
    c.runOnClient(mc -> Voice.invite("ExampleUser", opts.voice, result::set, error::set));
    check(initial.equals(result.get()), "Existing group password");
  }
}
