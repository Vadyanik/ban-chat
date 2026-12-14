package ban.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

final class LegacyImport {
  private static final Pattern PLAYER = Pattern.compile("[a-zA-Z0-9_]{1,16}");
  private static final String HOST_LABEL = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
  private static final Pattern HOST = Pattern.compile(HOST_LABEL + "(?:\\." + HOST_LABEL + ")*\\.?");
  private static final Pattern PORT = Pattern.compile("[0-9]{1,5}");

  private LegacyImport() {}

  static boolean merge(Path gameDir, String address, String self, Store.Book book) {
    if (book.pmMessengerImported || self == null || !PLAYER.matcher(self).matches()) return false;
    String server = serverKey(address);
    if (server == null) return false;

    Path directory = gameDir.resolve("pmessenger");
    Path source = directory.resolve(server + ".json");
    if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
        || !Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) return false;

    JsonObject history;
    try (var reader = Files.newBufferedReader(source)) {
      JsonElement root = JsonParser.parseReader(reader);
      if (!root.isJsonObject()) return false;
      history = root.getAsJsonObject();
    } catch (IOException | JsonParseException ignored) {
      return false;
    }

    if (number(history, "version") != 1
        || (history.has("owner") && !self.equalsIgnoreCase(string(history, "owner")))) {
      return false;
    }
    JsonArray conversations = array(history, "conversations");
    if (conversations == null) return false;

    boolean foundMessages = false;
    for (JsonElement item : conversations) {
      if (!item.isJsonObject()) continue;
      JsonObject conversation = item.getAsJsonObject();
      String peer = string(conversation, "name");
      if (peer == null || !PLAYER.matcher(peer).matches() || self.equalsIgnoreCase(peer)) continue;
      JsonArray entries = array(conversation, "messages");
      if (entries == null) continue;

      List<Store.Message> messages = new ArrayList<>();
      for (JsonElement entry : entries) {
        if (!entry.isJsonObject()) continue;
        Store.Message message = message(entry.getAsJsonObject());
        if (message != null) messages.add(message);
      }
      if (messages.isEmpty()) continue;
      foundMessages = true;
      boolean fresh = !book.threads.containsKey(peer.toLowerCase(Locale.ROOT));
      Store.ThreadData thread = book.thread(peer);
      if (fresh) thread.unread = Math.clamp(number(conversation, "unread"), 0, messages.size());
      mergeMessages(thread, messages);
    }

    // Persist the one-time migration with the book so retention cannot re-import old messages.
    book.pmMessengerImported = foundMessages;
    return foundMessages;
  }

  private static String serverKey(String address) {
    if (address == null) return null;
    String server = address.trim().toLowerCase(Locale.ROOT);
    int separator = server.indexOf(':');
    String host = separator < 0 ? server : server.substring(0, separator);
    if (host.length() > 253 || !HOST.matcher(host).matches()
        || host.equals("singleplayer") || host.equals("unknown_server") || host.equals("local")) {
      return null;
    }
    if (separator < 0) return host;

    // The original archive key replaces punctuation with underscores. Restrict that
    // mapping to host:port so other addresses cannot resolve to the same filename.
    String port = server.substring(separator + 1);
    if (!PORT.matcher(port).matches()) return null;
    int number = Integer.parseInt(port);
    if (number < 1 || number > 65535) return null;
    return port.equals("25565") ? host : host + "_" + port;
  }

  private static Store.Message message(JsonObject entry) {
    long time = number(entry, "time");
    String text = string(entry, "text");
    String kind = string(entry, "kind");
    if (time <= 0 || text == null || text.isBlank() || kind == null) return null;
    boolean outgoing = kind.equals("OUT");
    if (!outgoing && !kind.equals("IN") && !kind.equals("ACTION")) return null;

    String status = string(entry, "status");
    boolean pending = outgoing && ("PENDING".equals(status) || "UNCONFIRMED".equals(status));
    Store.Message message = new Store.Message(text, outgoing, pending);
    message.time = time;
    message.failed = outgoing && "FAILED".equals(status);
    return message;
  }

  private static void mergeMessages(Store.ThreadData thread, List<Store.Message> messages) {
    Map<MessageKey, Integer> existing = new HashMap<>();
    for (Store.Message message : thread.messages) {
      existing.merge(new MessageKey(message), 1, Integer::sum);
    }
    for (Store.Message message : messages) {
      MessageKey key = new MessageKey(message);
      Integer overlap = existing.get(key);
      if (overlap == null) {
        thread.messages.add(message);
      } else if (overlap == 1) {
        existing.remove(key);
      } else {
        existing.put(key, overlap - 1);
      }
    }
    thread.messages.sort(Comparator.comparingLong(message -> message.time));
  }

  private static JsonArray array(JsonObject object, String field) {
    JsonElement value = object.get(field);
    return value != null && value.isJsonArray() ? value.getAsJsonArray() : null;
  }

  private static String string(JsonObject object, String field) {
    JsonElement value = object.get(field);
    return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
        ? value.getAsString()
        : null;
  }

  private static long number(JsonObject object, String field) {
    JsonElement value = object.get(field);
    if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
      try {
        return Long.parseLong(value.getAsString());
      } catch (NumberFormatException ignored) {
        return 0;
      }
    }
    return 0;
  }

  private record MessageKey(long time, String text, boolean outgoing) {
    MessageKey(Store.Message message) {
      this(message.time, message.text, message.out);
    }
  }
}
