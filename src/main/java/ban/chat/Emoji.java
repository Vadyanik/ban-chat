package ban.chat;

import static ban.chat.BanChat.*;

import com.google.gson.*;
import java.util.*;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.LoggerFactory;

/**
 * Every symbol the player can insert: tabs that Symbol Chat and resource packs (such as PepeLand's)
 * describe in {@code symbol_tabs}, plus emotes that packs add to the default font. Names come from
 * the pack's file names, so emotes can be found and typed as {@code :name:}.
 */
final class Emoji {
  record Symbol(String text, String name) {}

  record Section(String title, List<Symbol> symbols) {}

  record Tab(String title, String icon, boolean pack, boolean wide, List<Section> sections) {}

  /** A bitmap glyph that a font definition declares. */
  record Glyph(String name, String space, int height, int ascent, boolean fromPack) {}

  private static final Map<String, String> TITLES = Map.of(
      "faces_people", "Смайлы и люди", "nature_food", "Природа и еда", "things", "Вещи",
      "activities_transport_places", "Занятия и места", "symbols", "Символы",
      "shapes", "Фигуры и стрелки", "kaomoji", "Каомодзи");
  /** Used when Symbol Chat is not installed. */
  private static final String[][] BUILT_IN = {
    {"Смайлы", "☺", "☹☺☻😀😁😂😃😄😅😆😇😈😉😊😋😌😍😎😏😐😑😒😔😕😖😗😘😙😚😛😜😝😞😟😠😡😢😣😤😥😨😩😪😫😭😮😰😱😲😳😴😵😶🙁🙂🙃🙄🤔🤗🤣👍👎👌👋👏💪🙏"},
    {"Символы", "♥", "♥♡❤💔★☆✓✔✗✘⚠⚡☠☮☯♪♫⌛⌚⚔⛏🏹🛡🗡🔥💧❄☀☁☂"},
    {"Стрелки и фигуры", "→", "←↑→↓↔↕⇄⇐⇒■□▪▫▲△▶▷▼▽◀◁◆◇●○◎½¼¾①②③④⑤⑥⑦⑧⑨"}
  };

  private static List<Tab> tabs = List.of();
  private static Map<Integer, Glyph> glyphs = Map.of();
  private static String loadedFor;

  private Emoji() {}

  /** Private-use characters: resource packs put their emotes there. */
  static boolean pack(int cp) {
    return cp >= 0xe000 && cp <= 0xf8ff || cp >= 0xf0000;
  }

  /** Symbols that packs usually paint in colour; they must not be tinted by the text colour. */
  static boolean is(int cp) {
    if (cp < 0x2190) return false;
    return pack(cp)
        || cp >= 0x1f000 && cp <= 0x1fbff
        || cp >= 0x2600 && cp <= 0x2793
        || cp >= 0x2b00 && cp <= 0x2bff
        || cp >= 0x2300 && cp <= 0x23ff
        || cp == 0xfe0f || cp == 0x200d
        || glyphs.containsKey(cp) && glyphs.get(cp).fromPack;
  }

  static List<Tab> tabs() {
    return tabs;
  }

  static Glyph glyph(String s) {
    return s.isEmpty() ? null : glyphs.get(s.codePointAt(0));
  }

  /** Reads tabs and glyphs again if the set of resource packs changed. */
  static void refresh() {
    String packs = String.join("\n", mc().getResourcePackRepository().getSelectedIds())
        + mc().getLanguageManager().getSelected();
    if (packs.equals(loadedFor)) return;
    loadedFor = packs;
    var rm = mc().getResourceManager();
    glyphs = glyphs(rm);
    tabs = List.of();
    try {
      tabs = load(rm);
    } catch (RuntimeException e) {
      LoggerFactory.getLogger("BanChat").warn("Cannot read symbol tabs", e);
    }
  }

  private static Map<Integer, Glyph> glyphs(ResourceManager rm) {
    Map<Integer, Glyph> out = new LinkedHashMap<>();
    for (var res : rm.getResourceStack(Identifier.withDefaultNamespace("font/default.json"))) {
      boolean pack = res.sourcePackId().startsWith("file/");
      try (var in = res.openAsReader()) {
        for (var e : JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("providers")) {
          var p = e.getAsJsonObject();
          if (!p.has("type") || !p.get("type").getAsString().endsWith("bitmap")) continue;
          int height = p.has("height") ? p.get("height").getAsInt() : 8;
          int ascent = p.get("ascent").getAsInt();
          if (height <= 0 || height > 32) continue;
          String file = p.get("file").getAsString();
          int colon = file.indexOf(':');
          var rows = p.getAsJsonArray("chars");
          String all = "";
          for (var r : rows) all += r.getAsString();
          boolean single = all.codePointCount(0, all.length()) == 1;
          String name = single
              ? file.substring(file.lastIndexOf('/') + 1).replaceAll("\\.png$", "").toLowerCase(Locale.ROOT)
              : "";
          var glyph = new Glyph(name, colon < 0 ? "minecraft" : file.substring(0, colon), height, ascent, pack);
          all.codePoints().filter(cp -> cp > 32).forEach(cp -> out.put(cp, glyph));
        }
      } catch (Exception e) {
        LoggerFactory.getLogger("BanChat").warn("Cannot read font of {}", res.sourcePackId(), e);
      }
    }
    return out;
  }

  private static Symbol symbol(String s) {
    int cp = s.codePointAt(0);
    Glyph g = glyphs.get(cp);
    if (g != null && !g.name.isEmpty()) return new Symbol(s, g.name);
    String n = Character.getName(cp);
    return new Symbol(s, n == null ? "" : n.toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_'));
  }

  private static List<Tab> load(ResourceManager rm) {
    record Raw(int order, Tab tab) {}
    List<Raw> raw = new ArrayList<>();
    Set<String> used = new HashSet<>();
    for (var e : rm.listResources("symbol_tabs", id -> id.getPath().endsWith(".json")).entrySet()) {
      String path = e.getKey().getPath();
      String key = path.substring(path.lastIndexOf('/') + 1, path.length() - 5);
      if (key.equals("all") || key.equals("favorites")) continue;
      try (var in = e.getValue().openAsReader()) {
        var json = JsonParser.parseReader(in).getAsJsonObject();
        boolean wide = json.has("type") && json.get("type").getAsString().equals("kaomojis");
        List<Section> sections = new ArrayList<>();
        for (var s : json.getAsJsonArray("symbols")) {
          String id = s.isJsonObject() ? s.getAsJsonObject().get("id").getAsString() : s.getAsString();
          var at = Identifier.parse(id);
          var file = rm.getResource(Identifier.fromNamespaceAndPath(at.getNamespace(), "symbols/" + at.getPath() + ".txt"));
          if (file.isEmpty()) continue;
          try (var reader = file.get().openAsReader()) {
            sections.addAll(parse(reader.lines().collect(java.util.stream.Collectors.joining("\n")), wide));
          }
        }
        sections.removeIf(s -> s.symbols.isEmpty());
        if (sections.isEmpty()) continue;
        for (var s : sections) for (var c : s.symbols) used.add(c.text);
        boolean pack = sections.stream().flatMap(s -> s.symbols.stream()).anyMatch(s -> pack(s.text.codePointAt(0)));
        String lang = "symbolchat.tab." + e.getKey().getNamespace() + "." + key;
        String title = TITLES.getOrDefault(key, net.minecraft.locale.Language.getInstance().has(lang) ? I18n.get(lang) : key);
        raw.add(new Raw(json.has("order") ? json.get("order").getAsInt() : 50,
            new Tab(title, sections.getFirst().symbols.getFirst().text, pack, wide, sections)));
      } catch (Exception ex) {
        LoggerFactory.getLogger("BanChat").warn("Cannot read {}", e.getKey(), ex);
      }
    }
    raw.sort(Comparator.comparing((Raw r) -> !r.tab.pack).thenComparingInt(Raw::order));
    List<Tab> out = new ArrayList<>(raw.stream().map(Raw::tab).toList());
    // Emotes that a pack has in its font but forgot to list in a tab.
    List<Symbol> rest = new ArrayList<>();
    glyphs.forEach((cp, g) -> {
      String s = Character.toString(cp);
      if (g.fromPack && pack(cp) && !g.name.isEmpty() && g.height >= 7 && !used.contains(s)) rest.add(new Symbol(s, g.name));
    });
    if (!rest.isEmpty()) {
      if (!out.isEmpty() && out.getFirst().pack) out.getFirst().sections.add(new Section("Остальное", rest));
      else out.addFirst(new Tab("Ресурспак", rest.getFirst().text, true, false, new ArrayList<>(List.of(new Section("", rest)))));
    }
    if (raw.stream().allMatch(r -> r.tab.pack))
      for (String[] b : BUILT_IN)
        out.add(new Tab(b[0], b[1], false, false, new ArrayList<>(parse(b[2], false))));
    return out;
  }

  /** Splits a symbol list; plain words inside it (as in PepeLand's pack) are section titles. */
  private static List<Section> parse(String s, boolean lines) {
    List<Section> out = new ArrayList<>();
    List<Symbol> now = new ArrayList<>();
    out.add(new Section("", now));
    if (lines) {
      for (String l : s.lines().map(String::strip).filter(v -> !v.isEmpty()).toList()) now.add(new Symbol(l, ""));
      return out;
    }
    for (int i = 0; i < s.length(); ) {
      int cp = s.codePointAt(i), n = Character.charCount(cp);
      if (cp < 128 && Character.isLetter(cp)) {
        int end = i;
        while (end < s.length() && s.charAt(end) < 128 && Character.isLetterOrDigit(s.charAt(end))) end++;
        if (end - i > 1) {
          now = new ArrayList<>();
          out.add(new Section(s.substring(i, end), now));
          i = end;
          continue;
        }
      }
      if (!Character.isWhitespace(cp) && !Character.isSpaceChar(cp) && cp != 0xfe0f && cp != 0x200d)
        now.add(symbol(s.substring(i, i + n)));
      i += n;
    }
    return out;
  }

  /** Symbols whose name contains the query: packs first, then names that start with it. */
  static List<Symbol> search(String query, int limit) {
    String q = query.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
    if (q.isEmpty()) return List.of();
    Map<String, Symbol> starts = new LinkedHashMap<>(), rest = new LinkedHashMap<>();
    for (var t : tabs)
      for (var s : t.sections)
        for (var c : s.symbols)
          if (c.name.startsWith(q)) starts.putIfAbsent(c.text, c);
          else if (c.name.contains(q) || c.text.equals(query)) rest.putIfAbsent(c.text, c);
    List<Symbol> out = new ArrayList<>(starts.values());
    rest.values().stream().filter(c -> !starts.containsKey(c.text)).forEach(out::add);
    out.sort(Comparator.comparing(c -> !pack(c.text.codePointAt(0))));
    return out.size() > limit ? out.subList(0, limit) : out;
  }

  /** Remembers what was used, newest first. */
  static void used(String s) {
    opts.recent.remove(s);
    opts.recent.addFirst(s);
    while (opts.recent.size() > 27) opts.recent.removeLast();
    Store.save(settings, opts);
  }

  static List<Symbol> recent() {
    return opts.recent.stream().filter(s -> !s.isEmpty()).map(Emoji::symbol).toList();
  }
}
