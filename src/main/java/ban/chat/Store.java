package ban.chat;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.slf4j.LoggerFactory;

final class Store {
  static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
  private static final ExecutorService writer =
      Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory());
  static volatile String error = "";

  static class Options {
    boolean chatButton = true,
        markdown = true,
        sound = true,
        popups = true,
        counter = true,
        heads = true,
        hideChat,
        discreet,
        compact,
        profile = true,
        jumbo = true,
        dnd;
    /** Index in {@link BanChat#SOUNDS}. */
    int tone;
    /** Colour theme and interface size step (-1, 0, 1). */
    int theme, uiScale;
    /** Recently used symbols, newest first. */
    List<String> recent = new ArrayList<>();
    int cooldownMillis = 1500, maxMessages = 1000, popupSeconds = 5;
    List<String> mask = new ArrayList<>();
    Voice.Options voice = new Voice.Options();
  }

  static class Book {
    boolean pmMessengerImported;
    String command = "msg", selected = "", incoming = "", outgoing = "";
    List<String> patterns = new ArrayList<>();
    Map<String, ThreadData> threads = new LinkedHashMap<>();
    /** Friends from /friend list, as the server spells the nicks. */
    List<String> friends = new ArrayList<>();
    /** Last known presence per player, keyed by lower-case nick. */
    Map<String, Seen> seen = new HashMap<>();

    ThreadData thread(String name) {
      return threads.computeIfAbsent(name.toLowerCase(Locale.ROOT), k -> new ThreadData(name));
    }
  }

  static class ThreadData {
    String name, draft = "", note = "";
    int unread;
    /** {@code watch}: tell when the player comes online. */
    boolean pinned, muted, archived, watch;
    /** Messages to send when the player joins the server. */
    List<String> later = new ArrayList<>();
    List<Message> messages = new ArrayList<>();

    /** For Gson: without it, fields missing from an older file would load as null. */
    ThreadData() {}

    ThreadData(String name) {
      this.name = name;
    }

    long last() {
      return messages.isEmpty() ? 0 : messages.getLast().time;
    }
  }

  static class Seen {
    /** Epoch ms when the player was last known to be online; 0 if never. */
    long last;
    /** Server the player was on at {@link #at}, or null if they were offline then. */
    String server;
    /** Epoch ms when {@link #server} was learned; 0 if the state was never learned. */
    long at;
    /** Who told us: tab, site, friends or find. */
    String source;
  }

  static class Message {
    long time = System.currentTimeMillis();
    String text;
    boolean out, pending, star, failed;
    /** When to remind about this message (epoch ms), 0 for never. */
    long remind;

    Message(String text, boolean out, boolean pending) {
      this.text = text;
      this.out = out;
      this.pending = pending;
    }
  }

  @SuppressWarnings("unchecked")
  static <T> T load(Path file, T fallback) {
    if (Files.exists(file))
      try {
        return Objects.requireNonNull(
            (T) JSON.fromJson(Files.readString(file), fallback.getClass()));
      } catch (Exception ex) {
        error = "Ошибка чтения " + file.getFileName();
        LoggerFactory.getLogger("BanChat").warn(error, ex);
        try {
          Files.copy(
              file, file.resolveSibling(file.getFileName() + ".bak-" + System.currentTimeMillis()));
        } catch (IOException e) {
          throw new IllegalStateException(e);
        }
      }
    return fallback;
  }

  static void save(Path file, Object value) {
    String data = JSON.toJson(value);
    writer.submit(
        () -> {
          try {
            Files.createDirectories(file.getParent());
            Path tmp = Files.createTempFile(file.getParent(), "ban", ".tmp");
            Files.writeString(tmp, data);
            Files.move(
                tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
          } catch (IOException e) {
            error = "Не удалось сохранить " + file.getFileName();
            LoggerFactory.getLogger("BanChat").warn(error, e);
          }
        });
  }

  static void stop() {
    writer.close();
  }
}
