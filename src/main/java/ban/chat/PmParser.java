package ban.chat;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses common private-message lines from Minecraft chat logs. */
public final class PmParser {
  private static final Pattern TIMESTAMP =
      Pattern.compile("^\\s*\\[(?:\\d{1,2}:)?\\d{1,2}:\\d{2}(?:\\.\\d+)?]\\s*");
  private static final Pattern ROUTE =
      Pattern.compile(
          "^\\s*[\\p{S}\\p{Co}\\p{M}\\p{Punct}\\s]*\\[([^\\[\\]]{1,64}?)\\]\\s*[:：]?\\s*(.*)$");
  private static final Pattern ARROW =
      Pattern.compile("(?:[-=]+>|<[-=]*|[➜➝➞➟➠➡➤➔➙➛➥➨→⟶⟵←⇢⇒]+|[»›]+)");
  private static final Pattern FROM =
      Pattern.compile(
          "(?iu)^\\s*(?:\\[?from\\s+([^\\]:]+)]?|(?:сообщение|месседж)\\s+от\\s+([^:]+))\\s*[:：]?\\s*(.+)$");
  private static final Pattern TO =
      Pattern.compile(
          "(?iu)^\\s*(?:\\[?to\\s+([^\\]:]+)]?|(?:сообщение|месседж)\\s+для\\s+([^:]+))\\s*[:：]?\\s*(.+)$");
  private static final Pattern WHISPER_IN =
      Pattern.compile(
          "(?iu)^\\s*(?:([^:]{1,40})\\s+(?:whispers?\\s+to\\s+you|tells you|шепчет вам|говорит"
              + " вам|пише вам|надсилає вам)|(?:you have a message from|вам пишет|вам"
              + " шепчет)\\s+([^:]{1,40}))\\s*[:：]\\s*(.+)$");
  private static final Pattern WHISPER_OUT =
      Pattern.compile(
          "(?iu)^\\s*(?:you\\s+(?:whisper(?:s|ed)?\\s+to|tell)|(?:вы|ти)\\s+(?:шепчете|шепчешь|пишете|пишешь)\\s+(?:игроку\\s+)?)([^:]{1,40})\\s*[:：]\\s*(.+)$");
  private static final Pattern PEER = Pattern.compile("[\\p{L}\\p{N}_][\\p{L}\\p{N}_ .'-]{0,39}");

  private PmParser() {}

  public record Result(String peer, String text, boolean outgoing) {}

  static Result template(String line, String format, boolean outgoing) {
    if (format == null || format.isEmpty()) return null;
    int nick = format.indexOf("{peer}"), text = format.indexOf("{text}");
    if (nick < 0 || text < nick + 6) return null;
    String regex =
        Pattern.quote(format.substring(0, nick))
            + "([a-zA-Z0-9_]{1,16})"
            + Pattern.quote(format.substring(nick + 6, text))
            + "(.+)"
            + Pattern.quote(format.substring(text + 6));
    Matcher m =
        Pattern.compile(regex)
            .matcher(TIMESTAMP.matcher(line.replaceAll("§.", "")).replaceFirst("").strip());
    return m.matches() ? new Result(m.group(1), m.group(2), outgoing) : null;
  }

  public static Result parse(String line, String self, List<String> customPatterns) {
    if (line == null) return null;
    String s =
        TIMESTAMP.matcher(line.replaceAll("§.", "").replace('\u00a0', ' ')).replaceFirst("").trim();
    if (s.isEmpty()) return null;
    if (customPatterns != null)
      for (String expression : customPatterns) {
        try {
          Matcher m = Pattern.compile(expression).matcher(s);
          if (m.find()) {
            String peer = group(m, "peer"), message = group(m, "text"), out = group(m, "out");
            if (valid(peer) && nonempty(message))
              return new Result(cleanPeer(peer), message.trim(), truthy(out));
          }
        } catch (IllegalArgumentException ignored) {
        }
      }
    Matcher route = ROUTE.matcher(s);
    if (route.matches()) {
      Matcher arrow = ARROW.matcher(route.group(1));
      if (arrow.find()) {
        String left = route.group(1).substring(0, arrow.start()).trim();
        String right = route.group(1).substring(arrow.end()).trim();
        String message = route.group(2).trim();
        if (valid(left) && valid(right) && nonempty(message)) {
          boolean lo = isSelf(left, self), ro = isSelf(right, self);
          if (lo ^ ro)
            return new Result(
                cleanPeer(lo ? right : left),
                message,
                lo ^ "<←⟵".indexOf(arrow.group().charAt(0)) >= 0);
        }
      }
    }
    Matcher m = FROM.matcher(s);
    if (m.matches()) return result(first(m, 1, 2), m.group(3), false);
    m = TO.matcher(s);
    if (m.matches()) return result(first(m, 1, 2), m.group(3), true);
    m = WHISPER_IN.matcher(s);
    if (m.matches()) return result(first(m, 1, 2), m.group(3), false);
    m = WHISPER_OUT.matcher(s);
    if (m.matches()) return result(m.group(1), m.group(2), true);
    m =
        Pattern.compile(
                "(?iu)^\\s*([^:]{1,40})\\s+(?:whispers?|шепчет|шепчёт|пише)\\s*[:：]\\s*(.+)$")
            .matcher(s);
    if (m.matches()) return result(m.group(1), m.group(2), false);
    return null;
  }

  private static String group(Matcher m, String name) {
    try {
      return m.group(name);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private static boolean truthy(String s) {
    return s != null
        && (s.equalsIgnoreCase("true")
            || s.equals("1")
            || s.equalsIgnoreCase("out")
            || s.equalsIgnoreCase("outgoing"));
  }

  private static boolean nonempty(String s) {
    return s != null && !s.trim().isEmpty();
  }

  private static String first(Matcher m, int a, int b) {
    return m.group(a) != null ? m.group(a) : m.group(b);
  }

  private static Result result(String peer, String text, boolean out) {
    return valid(peer) && nonempty(text) ? new Result(cleanPeer(peer), text.trim(), out) : null;
  }

  private static String cleanPeer(String s) {
    return s.trim().replaceAll("^[\\[\\]()]+|[\\[\\]()]+$", "").trim();
  }

  private static boolean valid(String s) {
    return s != null && PEER.matcher(cleanPeer(s)).matches() && !cleanPeer(s).isBlank();
  }

  private static boolean isSelf(String candidate, String self) {
    String c = normalize(candidate);
    return c.equals("вы")
        || c.equals("you")
        || c.equals("me")
        || c.equals("я")
        || c.equals("ви")
        || c.equals("ти")
        || (self != null && !self.isBlank() && c.equals(normalize(self)));
  }

  private static String normalize(String s) {
    return s.trim().toLowerCase(Locale.ROOT).replaceAll("[§&][0-9a-fk-or]", "");
  }
}
