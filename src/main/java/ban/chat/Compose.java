package ban.chat;

import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

final class Compose {
  private static final Pattern MARK = Pattern.compile("(`|\\*\\*|__|~~|\\*)([^\\n]+?)\\1");

  static Component render(String raw, boolean markdown) {
    String s = raw.replace(" ↵ ", "\n");
    if (!markdown) return Component.literal(s);
    var result = Component.empty();
    var m = MARK.matcher(s);
    int start = 0;
    while (m.find()) {
      result.append(s.substring(start, m.start()));
      result.append(
          Component.literal(m.group(2))
              .withStyle(
                  switch (m.group(1)) {
                    case "**" -> ChatFormatting.BOLD;
                    case "__" -> ChatFormatting.UNDERLINE;
                    case "~~" -> ChatFormatting.STRIKETHROUGH;
                    case "`" -> ChatFormatting.AQUA;
                    default -> ChatFormatting.ITALIC;
                  }));
      start = m.end();
    }
    return result.append(s.substring(start));
  }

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
