package ban.chat;

import java.net.URI;
import java.util.regex.Pattern;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

final class Compose {
  private static final Pattern MARK = Pattern.compile("(`|\\*\\*|__|~~|\\*)([^\\n]+?)\\1");
  /** Coordinates: "[120 64 -450, Незер]" as the button inserts them, or just "120 64 -450". */
  static final Pattern PLACE = Pattern.compile(
      "\\[(-?\\d{1,8}) (-?\\d{1,4}) (-?\\d{1,8})(?:, ([^\\]\\n]{1,24}))?]"
          + "|(?<![\\w.,-])-?\\d{3,8} -?\\d{1,3} -?\\d{3,8}(?![\\w.-])");
  private static final Pattern LINK = Pattern.compile("https?://[^\\s<>\"]*[^\\s<>\".,;:!?)\\]}'»]");

  /** Message text with links, Markdown and untinted resource-pack glyphs. */
  static Component render(String raw, boolean markdown) {
    String s = raw.replace(" ↵ ", "\n");
    var out = Component.empty();
    var m = LINK.matcher(s);
    int start = 0;
    while (m.find()) {
      places(out, s.substring(start, m.start()), markdown);
      Style style = Style.EMPTY.withColor(Ui.LINK).withUnderlined(true);
      try {
        style = style.withClickEvent(new ClickEvent.OpenUrl(URI.create(m.group())));
      } catch (IllegalArgumentException ignored) {
        // Not a valid address after all: show it, but do not open it.
      }
      out.append(Component.literal(m.group()).withStyle(style));
      start = m.end();
    }
    places(out, s.substring(start), markdown);
    return out;
  }

  private static void places(MutableComponent out, String s, boolean markdown) {
    var m = PLACE.matcher(s);
    int start = 0;
    while (m.find()) {
      marks(out, s.substring(start, m.start()), markdown);
      out.append(Component.literal(m.group()).withStyle(
          Style.EMPTY.withColor(0x57c7a5).withClickEvent(new ClickEvent.CopyToClipboard(m.group()))));
      start = m.end();
    }
    marks(out, s.substring(start), markdown);
  }

  private static void marks(MutableComponent out, String s, boolean markdown) {
    int start = 0;
    if (markdown) {
      var m = MARK.matcher(s);
      while (m.find()) {
        plain(out, s.substring(start, m.start()), Style.EMPTY);
        plain(out, m.group(2), switch (m.group(1)) {
          case "**" -> Style.EMPTY.withBold(true);
          case "__" -> Style.EMPTY.withUnderlined(true);
          case "~~" -> Style.EMPTY.withStrikethrough(true);
          case "`" -> Style.EMPTY.withColor(0xe3a66b);
          default -> Style.EMPTY.withItalic(true);
        });
        start = m.end();
      }
    }
    plain(out, s.substring(start), Style.EMPTY);
  }

  /** Emoji and pack emotes keep their own colours whatever the style around them is. */
  private static void plain(MutableComponent out, String s, Style style) {
    int from = 0;
    boolean emoji = false;
    for (int i = 0; i < s.length(); ) {
      int cp = s.codePointAt(i);
      if (Emoji.is(cp) != emoji) {
        if (i > from) out.append(Component.literal(s.substring(from, i)).withStyle(emoji ? WHITE : style));
        from = i;
        emoji = !emoji;
      }
      i += Character.charCount(cp);
    }
    if (from < s.length()) out.append(Component.literal(s.substring(from)).withStyle(emoji ? WHITE : style));
  }

  private static final Style WHITE = Style.EMPTY.withColor(0xffffff);

  record Part(String wire, String rest) {}

  static Part first(String draft, int max) {
    String s = draft.strip().replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ');
    int used = 0, end = 0, word = 0;
    while (end < s.length()) {
      int cp = s.codePointAt(end);
      int size = Character.charCount(cp);
      if (used + (cp == '\n' ? 3 : size) > max) break;
      used += cp == '\n' ? 3 : size;
      if (Character.isWhitespace(cp)) word = end;
      end += size;
    }
    if (end < s.length() && word > max / 2) end = word;
    return new Part(
        s.substring(0, end).stripTrailing().replace("\n", " ↵ "), s.substring(end).stripLeading());
  }
}
