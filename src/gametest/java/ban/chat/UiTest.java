package ban.chat;

import static ban.chat.BanChat.*;
import static com.mojang.blaze3d.platform.InputConstants.*;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

public class UiTest implements FabricClientGameTest {
  static void clickSmile(Inbox i) {
    i.mouseClicked(
        new net.minecraft.client.input.MouseButtonEvent(
            (double) i.desktop.smileX / i.desktop.scale,
            (double) i.desktop.smileY / i.desktop.scale,
            new net.minecraft.client.input.MouseButtonInfo(MOUSE_BUTTON_LEFT, 0)),
        false);
    if (FabricLoader.getInstance().isModLoaded("symbol-chat") && i.symbols == null)
      throw new AssertionError("Symbol Chat panel did not open");
  }

  public void runTest(ClientGameTestContext c) {
    c.waitTicks(6);
    c.getInput().resizeWindow(1920, 1080);
    c.waitTicks(4);
    c.runOnClient(
        mc -> {
          opts.sound = opts.popups = false;
          opts.style = 1;
          game("[Notch ➜ Вы]: Уже у портала");
          game("[jeb_ ➜ Вы]: Где вы?");
          game("[13:49:23] ✉✉✉ [surqq ➜ Вы]: дарова кстати я тебя видел");
          game("[Вы ➜ Rezeer]: спасиб");
          game("[Вы ➜ surqq]: Привет! Где встречаемся?");
          game("[surqq ➜ Вы]: На **спавне**, около *портала* ♥");
          var i = new Inbox();
          mc.gui.setScreen(i);
          i.choose("surqq");
          if (i.active.messages.size() != 3) throw new AssertionError();
          i.input.setValue("Буду через минуту");
          i.keyPressed(new net.minecraft.client.input.KeyEvent(KEY_RETURN, 0, 1));
          i.field().insertText("Жди меня");
          if (!Compose.render("**тест** ↵ ~~строка~~", true).getString().equals("тест\nстрока"))
            throw new AssertionError("markdown");
          i.choose("Rezeer");
          i.choose("surqq");
          if (!i.input.getValue().equals("Буду через минуту\nЖди меня")) throw new AssertionError();
        });
    c.waitTicks(35);
    c.takeScreenshot("discord");
    c.runOnClient(mc -> ((Inbox) mc.gui.screen()).toggle("menu"));
    c.waitTicks(4);
    c.takeScreenshot("discord_menu");
    c.runOnClient(
        mc -> {
          ((Inbox) mc.gui.screen()).closePopup();
        });
    c.waitTicks(3);
    c.runOnClient(mc -> clickSmile((Inbox) mc.gui.screen()));
    c.waitTicks(6);
    c.takeScreenshot("discord_symbols");
    c.runOnClient(
        mc -> {
          opts.style = 0;
          var i = (Inbox) mc.gui.screen();
          i.closePopup();
          i.choose("surqq");
        });
    c.waitTicks(6);
    c.takeScreenshot("telegram");
    c.runOnClient(mc -> ((Inbox) mc.gui.screen()).toggle("menu"));
    c.waitTicks(4);
    c.takeScreenshot("telegram_menu");
    c.runOnClient(
        mc -> {
          ((Inbox) mc.gui.screen()).closePopup();
        });
    c.waitTicks(3);
    c.runOnClient(mc -> clickSmile((Inbox) mc.gui.screen()));
    c.waitTicks(6);
    c.takeScreenshot("symbols");
    c.runOnClient(
        mc -> {
          var i = (Inbox) mc.gui.screen();
          if (i.symbols != null) {
            var panel = i.symbols;
            String before = i.input.getValue();
            i.mouseClicked(
                new net.minecraft.client.input.MouseButtonEvent(
                    panel.getX() + 7,
                    panel.getY() + 32,
                    new net.minecraft.client.input.MouseButtonInfo(MOUSE_BUTTON_LEFT, 0)),
                false);
            if (before.equals(i.input.getValue()))
              throw new AssertionError("Symbol insertion failed");
          }
          var p = new Preferences(i);
          mc.gui.setScreen(p);
        });
    c.waitTicks(6);
    c.takeScreenshot("settings_telegram");
    c.runOnClient(
        mc -> {
          opts.style = 1;
          var p = (Preferences) mc.gui.screen();
          p.page(0);
        });
    c.waitTicks(6);
    c.takeScreenshot("settings_discord");
    c.runOnClient(mc -> ((Preferences) mc.gui.screen()).page(3));
    c.waitTicks(6);
    c.takeScreenshot("settings_voice");
    c.getInput().resizeWindow(854, 480);
    c.waitTicks(4);
    c.takeScreenshot("settings_small");
    c.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen()));
    c.waitTicks(3);
    try (var world = c.worldBuilder().create()) {
      c.waitFor(mc -> mc.player != null && mc.gui.screen() == null, 600);
      c.getInput().resizeWindow(1920, 1080);
      c.waitTicks(4);
      c.runOnClient(
          mc -> {
            opts.popups = true;
            opts.style = 1;
            game("[Notch ➜ Вы]: Заходи на спавн, покажу новую ферму");
            if (until < System.currentTimeMillis() || !noticeFrom.equals("Notch"))
              throw new AssertionError("Banner state " + notice + " / " + noticeFrom + " / " + opts.popups);
          });
      c.waitTicks(5);
      c.takeScreenshot("hud_discord");
      c.getInput().pressKey(KEY_T);
      c.waitTicks(5);
      c.takeScreenshot("chat_button");
      c.getInput().pressKey(KEY_ESCAPE);
      c.runOnClient(
          mc -> {
            opts.style = 0;
            game("[jeb_ ➜ Вы]: Telegram-уведомление");
          });
      c.waitTicks(5);
      c.takeScreenshot("hud_telegram");
      c.runOnClient(mc -> opts.popups = false);
      if (FabricLoader.getInstance().isModLoaded("voicechat")) {
        c.waitTicks(35);
        var result = new java.util.concurrent.atomic.AtomicReference<String>();
        var error = new java.util.concurrent.atomic.AtomicReference<String>();
        c.runOnClient(mc -> Voice.invite("ExampleUser", opts.voice, result::set, error::set));
        c.waitFor(mc -> result.get() != null || error.get() != null, 300);
        if (error.get() != null) throw new AssertionError(error.get());
        if (!result.get().matches(".*BanChat-[a-f0-9]{16}.*[0-9]{4}$"))
          throw new AssertionError("Group creation");
        String initial = result.get();
        result.set(null);
        c.runOnClient(mc -> Voice.invite("ExampleUser", opts.voice, result::set, error::set));
        if (!initial.equals(result.get())) throw new AssertionError("Existing group password");
      }
      c.getInput().pressKey(KEY_Y);
      c.waitForScreen(Inbox.class);
      c.runOnClient(
          mc -> {
            var i = (Inbox) mc.gui.screen();
            i.choose("ExampleUser");
            i.input.setValue("first\nsecond");
            if (nearby("ExampleUser")) throw new AssertionError("Offline voice invite");
          });
      c.getInput().pressKey(KEY_RETURN);
      c.waitTicks(6);
      c.runOnClient(
          mc -> {
            var t = book.thread("ExampleUser");
            if (t.messages.size() != 1 || !t.messages.getFirst().text.equals("first ↵ second"))
              throw new AssertionError("Command");
            if (!t.messages.getFirst().failed) throw new AssertionError("Missing failure status");
            game("[Вы ➜ ExampleUser]: first ↵ second");
            if (t.messages.size() != 1 || t.messages.getFirst().pending)
              throw new AssertionError("Echo");
            mc.gui.setScreen(null);
          });
    }
  }
}
