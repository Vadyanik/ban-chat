package ban.chat;

import static ban.chat.Store.*;
import static com.mojang.blaze3d.platform.InputConstants.*;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.storage.LevelResource;

public final class BanChat implements ClientModInitializer {
  static final Path root = FabricLoader.getInstance().getConfigDir().resolve("banchat");
  static final Path settings = root.resolve("settings.json");
  static Options opts;
  static Book book = new Book();
  static Path file;
  static Heads heads;
  static boolean dirty;
  static String notice = "";
  static long nextSend;
  static KeyMapping key;
  static Message lastCommand;
  static long until;
  private int ticks;

  static Minecraft mc() {
    return Minecraft.getInstance();
  }

  static String self() {
    return mc().getUser().getName();
  }

  static boolean online(String name) {
    return mc().getConnection() != null
        && mc().getConnection().getListedOnlinePlayers().stream().anyMatch(p->p.getProfile().name().equalsIgnoreCase(name));
  }

  static boolean nearby(String name) {
    return online(name)
        && mc().level != null
        && mc().level.players().stream()
            .anyMatch(p -> p.getGameProfile().name().equalsIgnoreCase(name) && p != mc().player);
  }

  static void save() {
    if (dirty && file != null) Store.save(file, book);
    dirty = false;
  }

  static void status(String s) {
    notice = s;
    until = System.currentTimeMillis() + Math.clamp(opts.popupSeconds, 2, 30) * 1000L;
  }

  static String filtered(String s) {
    for (String word : opts.mask)
      if (!word.isBlank()) s = s.replaceAll("(?iu)" + Pattern.quote(word), "***");
    return s;
  }

  static boolean valid(String s) {
    return s.matches("[a-zA-Z0-9_]{1,16}");
  }

  static boolean send(String peer, String text) {
    String command = book.command + " " + peer + " " + text.strip();
    if (!valid(peer)
        || !book.command.matches("[a-zA-Z0-9_:-]+")
        || mc().getConnection() == null
        || command.length() > 255
        || command.matches("(?s).*[\\p{Cntrl}§].*")
        || text.isBlank()) {
      status("Проверьте ник, команду и длину сообщения");
      return false;
    }
    long now = System.nanoTime();
    if (nextSend - now > 0) {
      status("Подождите перед следующим сообщением");
      return false;
    }
    nextSend = now + Math.clamp(opts.cooldownMillis, 1000, 30000) * 1000000L;
    mc().getConnection().sendCommand(command);
    return true;
  }

  static void invite(String peer) {
    if (!nearby(peer)) {
      status("Игрок должен быть виден в этом мире");
      return;
    }
    var connection = mc().getConnection();
    Voice.invite(
        peer,
        opts.voice,
        text -> {
          if (connection == mc().getConnection() && nearby(peer)) send(peer, text);
          else status("Игрок уже недоступен");
        },
        BanChat::status);
  }

  static boolean accept(PmParser.Result r, boolean local) {
    if (r == null || !valid(r.peer()) || r.peer().equalsIgnoreCase(self())) return true;
    ThreadData t = book.thread(r.peer());
    dirty = true;
    if (r.outgoing() && !local) {
      for (Message m : t.messages)
        if (m.pending
            && m.out
            && m.text.equals(r.text())
            && System.currentTimeMillis() - m.time < 30000) {
          m.failed = false;
          m.pending = false;
          return !opts.hideChat;
        }
    }
    t.archived = false;
    t.messages.add(new Message(r.text(), r.outgoing(), local));
    if (local) lastCommand = t.messages.getLast();
    int excess = t.messages.size() - Math.clamp(opts.maxMessages, 10, 10000);
    if (excess > 0) t.messages.subList(0, excess).clear();
    if (!r.outgoing()) {

      if (!(mc().gui.screen() instanceof Inbox i && i.reading(t))) {
        t.unread++;
        if (!t.muted) {
          if (opts.popups)
            status(opts.discreet ? "Новое личное сообщение" : t.name + "   " + filtered(r.text()));
          if (opts.sound)
            mc().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f));
        }
      }
    }
    return !opts.hideChat;
  }

  static boolean game(String line) {
    if (PepeLand.receive(line)) return true;
    var r = PmParser.template(line, book.incoming, false);
    if (r == null) r = PmParser.template(line, book.outgoing, true);
    if (r == null) r = PmParser.parse(line, self(), book.patterns);
    return accept(r, false);
  }

  @Override
  public void onInitializeClient() {
    opts = Store.load(settings, new Options());
    if (!Files.exists(settings)) Store.save(settings, opts);
    heads = new Heads(root.resolve("heads"));
    key =
        KeyMappingHelper.registerKeyMapping(
            new KeyMapping("Ban Chat", KEY_Y, KeyMapping.Category.MISC));
    ScreenEvents.AFTER_INIT.register(
        (client, screen, w, h) -> {
          if (screen instanceof ChatScreen && opts.chatButton)
            Screens.getWidgets(screen)
                .add(
                    Button.builder(
                            Component.literal("ЛС"), button -> client.gui.setScreen(new Inbox()))
                        .bounds(w - 36, 5, 30, 18)
                        .build());
        });
    ClientPlayConnectionEvents.JOIN.register(
        (listener, sender, client) -> {
          PepeLand.join(listener);
          String addr =
              client.getCurrentServer() != null
                  ? client.getCurrentServer().ip
                  : client.getSingleplayerServer() != null
                      ? client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toString()
                      : "local";
          file =
              root.resolve("history")
                  .resolve(
                      UUID.nameUUIDFromBytes(
                              (self() + "@" + addr)
                                  .getBytes(java.nio.charset.StandardCharsets.UTF_8))
                          + ".json");
          book = Store.load(file, new Book());
          if(LegacyImport.merge(FabricLoader.getInstance().getGameDir(),addr,self(),book)){
            dirty=true;save();status("История PM Messenger перенесена");
          }
        });
    ClientPlayConnectionEvents.DISCONNECT.register(
        (l, c) -> {
          save();
          file = null;
          book = new Book();
          Voice.reset();
          PepeLand.reset();
          lastCommand = null;
          nextSend = 0;
          until = 0;
        });
    ClientLifecycleEvents.CLIENT_STOPPING.register(
        c -> {
          save();
          heads.close();
          Store.stop();
        });
    ClientTickEvents.END_CLIENT_TICK.register(
        c -> {
          while (key.consumeClick())
            if (c.player != null && c.gui.screen() == null) c.gui.setScreen(new Inbox());
          Voice.tick();
          PepeLand.tick();
          if (++ticks % 40 == 0) save();
        });
    ClientReceiveMessageEvents.ALLOW_GAME.register(
        (msg, overlay) -> {
          if (overlay) return true;
          if (lastCommand != null
              && lastCommand.pending
              && System.currentTimeMillis() - lastCommand.time < 4000
              && (msg.getContents()
                          instanceof net.minecraft.network.chat.contents.TranslatableContents tr
                      && tr.getKey().equals("argument.entity.notfound.player")
                  || msg.getString()
                      .matches(
                          "(?iu)^(No player was found|Игрок не найден|Игрок не в сети)[.!]?$"))) {
            lastCommand.failed = true;
            dirty = true;
            status("Игрок не найден");
          }
          return game(msg.getString());
        });
    ClientReceiveMessageEvents.ALLOW_CHAT.register(
        (msg, signed, sender, type, time) -> {
          boolean out = type.chatType().is(ChatType.MSG_COMMAND_OUTGOING);
          if (out || type.chatType().is(ChatType.MSG_COMMAND_INCOMING)) {
            String peer =
                out
                    ? type.targetName().map(Component::getString).orElse("")
                    : sender != null ? sender.name() : type.name().getString();
            String body = msg.getString();
            if (msg.getContents()
                    instanceof net.minecraft.network.chat.contents.TranslatableContents tr
                && tr.getArgs().length >= 2
                && tr.getArgs()[1] instanceof Component content) body = content.getString();
            return accept(new PmParser.Result(peer, body, out), false);
          }
          return signed != null || game(msg.getString());
        });
    ClientSendMessageEvents.COMMAND.register(
        cmd -> {
          // Automatic /find must leave private-message error tracking intact.
          if (PepeLand.sending) return;
          lastCommand = null;
          String[] parts = cmd.split(" +", 3);
          if (parts.length == 3
              && (parts[0].equalsIgnoreCase(book.command)
                  || parts[0].matches("(?i)(minecraft:)?(w|tell|msg|pm|whisper)")))
            accept(new PmParser.Result(parts[1], parts[2], true), true);
        });
    HudElementRegistry.addLast(
        Identifier.fromNamespaceAndPath("banchat", "mail"),
        (g, delta) -> {
          if (mc().gui.screen() instanceof Inbox) return;
          int n =
              book.threads.values().stream().filter(t -> !t.muted).mapToInt(t -> t.unread).sum();
          int x = g.guiWidth() - 6;
          if (opts.counter && n > 0 && !(mc().gui.screen() instanceof ChatScreen)) {
            String s = key.getTranslatedKeyMessage().getString() + "  •  " + n;
            int w = mc().font.width(s);
            g.fill(x - w - 12, 6, x, 24, 0xf018333c);
            g.text(mc().font, s, x - w - 6, 11, 0xff80f0d0, false);
          }
          if (until > System.currentTimeMillis()) {
            String s = mc().font.plainSubstrByWidth(notice, Math.min(240, x - 24));
            int left = x - mc().font.width(s) - 14;
            g.fill(left, 29, x, 49, 0xf0121f2d);
            g.fill(left, 29, left + 2, 49, 0xff61dfc3);
            g.text(mc().font, s, left + 7, 35, 0xfff0fcff, false);
          }
        });
  }
}
