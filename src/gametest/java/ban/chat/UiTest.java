package ban.chat;

import static ban.chat.BanChat.*;
import static com.mojang.blaze3d.platform.InputConstants.*;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

public class UiTest implements FabricClientGameTest {
  public void runTest(ClientGameTestContext c) {
    c.waitTicks(6);
    c.runOnClient(
        mc -> {
          opts.sound = opts.popups = false;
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
    c.takeScreenshot("telegram");
    c.runOnClient(
        mc -> {
          opts.theme = 1;
          var i = (Inbox) mc.gui.screen();
          i.choose("surqq");
        });
    c.waitTicks(6);
    c.takeScreenshot("discord");
    c.runOnClient(
        mc -> {
          opts.theme = 0;
          var i = (Inbox) mc.gui.screen();
          i.choose("surqq");
        });
    c.waitTicks(4);
    c.runOnClient(
        mc -> {
          var i = (Inbox) mc.gui.screen();
          i.mouseClicked(
              new net.minecraft.client.input.MouseButtonEvent(
                  (double)i.desktop.smileX/i.desktop.scale,
                  (double)i.desktop.smileY/i.desktop.scale,
                  new net.minecraft.client.input.MouseButtonInfo(MOUSE_BUTTON_LEFT, 0)),
              false);
          if (FabricLoader.getInstance().isModLoaded("symbol-chat") && i.symbols == null)
            throw new AssertionError();
        });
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
          p.tab = 1;
          mc.gui.setScreen(p);
        });
    c.waitTicks(6);
    c.takeScreenshot("voice");
    c.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen()));
    c.waitTicks(3);
    try (var world = c.worldBuilder().create()) {
      c.waitFor(mc -> mc.player != null && mc.gui.screen() == null, 600);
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
