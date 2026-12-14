package ban.chat;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.net.ssl.HttpsURLConnection;

final class Heads implements AutoCloseable {
  private static final int SIZE = 8;
  private static final int PIXELS = SIZE * SIZE;
  private static final int MAX_ENTRIES = 512;
  private static final int JSON_LIMIT = 64 * 1024;
  private static final int PNG_LIMIT = 128 * 1024;
  private static final int TIMEOUT_MS = 5_000;
  private static final long FRESH_MS = Duration.ofHours(1).toMillis();
  private static final long RETRY_MS = Duration.ofMinutes(5).toMillis();
  private static final Pattern PLAYER = Pattern.compile("[A-Za-z0-9_]{1,16}");
  private static final Pattern UUID = Pattern.compile("[0-9a-fA-F]{32}");
  private static final Pattern TEXTURE_PATH = Pattern.compile("/texture/[0-9a-fA-F]{32,64}");
  private static final String TEXTURE_HOST = "textures.minecraft.net";

  private final Path directory;
  private final Map<String, Entry> entries =
      new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Heads.Entry> eldest) {
          return size() > MAX_ENTRIES;
        }
      };
  private final Map<String, Request> pending = new HashMap<>();
  private final ThreadPoolExecutor worker =
      new ThreadPoolExecutor(
          2,
          2,
          0,
          TimeUnit.SECONDS,
          new ArrayBlockingQueue<>(64),
          task -> {
            var thread = new Thread(task, "ban-chat-heads");
            thread.setDaemon(true);
            return thread;
          });

  Heads(Path directory) {
    this.directory = directory;
  }

  /** Returns row-major ARGB pixels when available. Disk and network work run on the workers. */
  synchronized int[] get(String name) {
    String key = normalize(name);
    if (key == null || worker.isShutdown()) {
      return null;
    }
    Entry entry = entries.get(key);
    if (entry == null || System.currentTimeMillis() >= entry.refreshAt()) {
      schedule(key, name, entry == null, false);
    }
    return entry == null || entry.pixels() == null ? null : entry.pixels().clone();
  }

  synchronized void refresh(String name) {
    String key = normalize(name);
    if (key != null && !worker.isShutdown()) {
      schedule(key, name, !entries.containsKey(key), true);
    }
  }

  @Override
  public synchronized void close() {
    worker.shutdownNow();
    entries.clear();
    pending.clear();
  }

  private void schedule(String key, String name, boolean readDisk, boolean force) {
    Request previous = pending.get(key);
    if (previous != null) {
      if (force) {
        if (previous.finished) {
          previous.repeat = true;
        } else {
          previous.force = true;
        }
      }
      return;
    }
    Request request = new Request(force);
    pending.put(key, request);
    try {
      worker.execute(() -> update(key, name, readDisk, request));
    } catch (RejectedExecutionException ignored) {
      // A later view can retry when the queue has room.
      pending.remove(key);
    }
  }

  private void update(String key, String name, boolean readDisk, Request request) {
    Path path = directory.resolve(key + ".argb");
    try {
      if (readDisk) {
        Entry cached = readCached(path);
        if (cached != null) {
          publish(key, cached);
          if (useFreshCache(key, request, cached)) {
            return;
          }
        }
      }
      if (Thread.currentThread().isInterrupted()) {
        return;
      }
      int[] pixels = fetchHead(name);
      markFinished(request);
      if (pixels == null) {
        retryLater(key);
        return;
      }
      publish(key, new Entry(pixels, System.currentTimeMillis() + FRESH_MS));
      if (!Thread.currentThread().isInterrupted()) {
        writeCached(path, pixels);
      }
    } catch (IOException | IllegalArgumentException | JsonParseException ignored) {
      markFinished(request);
      retryLater(key);
    } finally {
      synchronized (this) {
        if (pending.remove(key, request) && request.repeat && !worker.isShutdown()) {
          schedule(key, name, false, true);
        }
      }
    }
  }

  private synchronized void markFinished(Request request) {
    request.finished = true;
  }

  private synchronized boolean useFreshCache(String key, Request request, Entry cached) {
    if (request.force || System.currentTimeMillis() >= cached.refreshAt()) {
      return false;
    }
    pending.remove(key, request);
    return true;
  }

  private synchronized void publish(String key, Entry entry) {
    if (!worker.isShutdown()) {
      entries.put(key, entry);
    }
  }

  private synchronized void retryLater(String key) {
    Entry previous = entries.get(key);
    publish(
        key,
        new Entry(
            previous == null ? null : previous.pixels(), System.currentTimeMillis() + RETRY_MS));
  }

  private static Entry readCached(Path path) {
    try (var input = Files.newInputStream(path)) {
      int expectedSize = PIXELS * Integer.BYTES;
      byte[] bytes = input.readNBytes(expectedSize + 1);
      if (bytes.length != expectedSize) {
        return null;
      }
      int[] pixels = new int[PIXELS];
      ByteBuffer.wrap(bytes).asIntBuffer().get(pixels);
      long fetchedAt =
          Math.min(Files.getLastModifiedTime(path).toMillis(), System.currentTimeMillis());
      return new Entry(pixels, fetchedAt + FRESH_MS);
    } catch (IOException ignored) {
      return null;
    }
  }

  private void writeCached(Path path, int[] pixels) {
    Path temporary = null;
    try {
      Files.createDirectories(directory);
      temporary = Files.createTempFile(directory, "head-", ".tmp");
      ByteBuffer buffer = ByteBuffer.allocate(PIXELS * Integer.BYTES);
      buffer.asIntBuffer().put(pixels);
      Files.write(temporary, buffer.array());
      try {
        Files.move(
            temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException ignored) {
        Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException ignored) {
      // The working copy already lives in memory.
    } finally {
      if (temporary != null) {
        try {
          Files.deleteIfExists(temporary);
        } catch (IOException ignored) {
          // A failed cleanup does not invalidate a fetched head.
        }
      }
    }
  }

  private static int[] fetchHead(String name) throws IOException {
    JsonElement player =
        readJson("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + name);
    String id = string(player, "id");
    if (!UUID.matcher(id).matches() || !name.equalsIgnoreCase(string(player, "name"))) {
      return null;
    }
    JsonElement session =
        readJson("https://sessionserver.mojang.com/session/minecraft/profile/" + id);
    JsonElement properties = member(session, "properties");
    if (!properties.isJsonArray()) {
      return null;
    }
    for (JsonElement property : properties.getAsJsonArray()) {
      if ("textures".equals(string(property, "name"))) {
        byte[] decoded = Base64.getDecoder().decode(string(property, "value"));
        JsonElement textures = member(parseJson(decoded), "textures");
        URI texture = textureUri(string(member(textures, "SKIN"), "url"));
        return texture == null ? null : decodeHead(download(texture, PNG_LIMIT));
      }
    }
    return null;
  }

  private static URI textureUri(String value) {
    URI uri = URI.create(value);
    if (!TEXTURE_HOST.equalsIgnoreCase(uri.getHost())
        || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
        || uri.getRawUserInfo() != null
        || uri.getPort() != -1
        || uri.getRawQuery() != null
        || uri.getRawFragment() != null
        || !TEXTURE_PATH.matcher(uri.getRawPath()).matches()) {
      return null;
    }
    return URI.create("https://" + TEXTURE_HOST + uri.getRawPath());
  }

  private static JsonElement readJson(String url) throws IOException {
    return parseJson(download(URI.create(url), JSON_LIMIT));
  }

  private static JsonElement parseJson(byte[] bytes) {
    return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
  }

  private static String string(JsonElement object, String key) {
    JsonElement value = member(object, key);
    return value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
        ? value.getAsString()
        : "";
  }

  private static JsonElement member(JsonElement object, String key) {
    if (!object.isJsonObject()) {
      return JsonNull.INSTANCE;
    }
    JsonElement value = object.getAsJsonObject().get(key);
    return value == null ? JsonNull.INSTANCE : value;
  }

  private static byte[] download(URI uri, int limit) throws IOException {
    if (Thread.currentThread().isInterrupted()) {
      throw new InterruptedIOException("Head cache is closing");
    }
    HttpsURLConnection connection = (HttpsURLConnection) uri.toURL().openConnection();
    connection.setConnectTimeout(TIMEOUT_MS);
    connection.setReadTimeout(TIMEOUT_MS);
    connection.setInstanceFollowRedirects(false);
    try {
      if (connection.getResponseCode() != 200 || connection.getContentLengthLong() > limit) {
        throw new IOException("Skin endpoint returned no usable response");
      }
      try (var input = connection.getInputStream()) {
        byte[] bytes = input.readNBytes(limit + 1);
        if (bytes.length > limit) {
          throw new IOException("Skin response exceeded size limit");
        }
        return bytes;
      }
    } finally {
      connection.disconnect();
    }
  }

  private static int[] decodeHead(byte[] bytes) throws IOException {
    var readers = ImageIO.getImageReadersByFormatName("png");
    if (!readers.hasNext()) {
      return null;
    }
    var reader = readers.next();
    try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
      reader.setInput(stream, true, true);
      int height = reader.getHeight(0);
      if (reader.getWidth(0) != 64 || (height != 64 && height != 32)) {
        return null;
      }
      BufferedImage skin = reader.read(0);
      int[] base = skin.getRGB(8, 8, SIZE, SIZE, null, 0, SIZE);
      for (int index = 0; index < base.length; index++) {
        base[index] |= 0xff000000;
      }
      BufferedImage head = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
      head.setRGB(0, 0, SIZE, SIZE, base, 0, SIZE);
      if (height == 64 || hasLegacyHat(skin)) {
        Graphics2D graphics = head.createGraphics();
        try {
          graphics.drawImage(skin, 0, 0, SIZE, SIZE, 40, 8, 48, 16, null);
        } finally {
          graphics.dispose();
        }
      }
      return head.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
    } finally {
      reader.dispose();
    }
  }

  private static boolean hasLegacyHat(BufferedImage skin) {
    // Java Edition clears the legacy overlay when the entire upper-right region is opaque.
    for (int y = 0; y < 32; y++) {
      for (int x = 32; x < 64; x++) {
        if ((skin.getRGB(x, y) >>> 24) < 128) {
          return true;
        }
      }
    }
    return false;
  }

  private static String normalize(String name) {
    return name != null && PLAYER.matcher(name).matches() ? name.toLowerCase(Locale.ROOT) : null;
  }

  private record Entry(int[] pixels, long refreshAt) {}

  private static final class Request {
    private boolean force;
    private boolean finished;
    private boolean repeat;

    private Request(boolean force) {
      this.force = force;
    }
  }
}
