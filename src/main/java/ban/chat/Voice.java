package ban.chat;

import java.lang.reflect.Method;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;

public final class Voice {
  public enum PasswordMode {
    DIGITS_4,
    DIGITS_6,
    PHRASE,
    FIXED
  }

  public static final class Options {
    public PasswordMode passwordMode = PasswordMode.DIGITS_4;
    public String fixedPassword = "";
    public String template = DEFAULT_TEMPLATE;
  }

  private static final String MEMBERS_TOKEN = "{members}";
  private static final String MEMBERS_PREFIX = " • Участники — ";
  private static final String DEFAULT_TEMPLATE =
      "Заходи в мою группу Simple Voice Chat «{group}»! Пароль — {password}" + MEMBERS_TOKEN;
  // Leave space for a 32-character PM command, a 16-character name, and two spaces.
  private static final int MESSAGE_LIMIT = 205;
  private static final String VOICE_PACKAGE = "de.maxhenkel.voicechat.";
  private static final String CREATE_PACKET = VOICE_PACKAGE + "net.CreateGroupPacket";
  private static final String JOIN_PACKET = VOICE_PACKAGE + "net.JoinGroupPacket";
  private static final String JOINED_PACKET = VOICE_PACKAGE + "net.JoinedGroupPacket";
  private static final String CLIENT_MANAGER = VOICE_PACKAGE + "voice.client.ClientManager";
  private static final String UNAVAILABLE =
      "Эта версия Simple Voice Chat несовместима с приглашениями.";
  private static final Pattern PASSWORD = Pattern.compile("[^\\p{C}]{1,256}");
  private static final Pattern PLACEHOLDER = Pattern.compile("\\{group}|\\{password}|\\{members}");
  private static final Pattern INVALID_NAME = Pattern.compile("[\\p{Cntrl}§]");
  private static final String[] WORDS = {
    "amber", "apple", "birch", "bloom", "breeze", "brook", "cedar", "cloud",
    "coral", "crane", "dawn", "dune", "fern", "field", "flame", "frost",
    "glade", "grove", "harbor", "hazel", "hill", "lake", "leaf", "light",
    "maple", "mist", "moon", "moss", "ocean", "olive", "orchid", "pearl",
    "pine", "plum", "rain", "reed", "river", "robin", "rose", "sand",
    "shade", "shore", "snow", "spruce", "star", "stone", "storm", "sun",
    "swan", "thorn", "tide", "trail", "vale", "wave", "willow", "wind"
  };
  private static final long TIMEOUT = 10_000_000_000L;
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final Map<UUID, String> PASSWORDS = new HashMap<>();

  private static PendingInvite pending;
  private static PasswordAttempt attempt;

  private Voice() {}

  public static void invite(
      String peer, Options options, Consumer<String> sendPrivateText, Consumer<String> status) {
    if (!FabricLoader.getInstance().isModLoaded("voicechat")) {
      status.accept("Установите Simple Voice Chat для голосовых приглашений.");
      return;
    }
    if (pending != null) {
      status.accept("Голосовая группа ещё создаётся.");
      return;
    }

    try {
      Object client = staticCall(CLIENT_MANAGER, "getClient");
      Object connection = client == null ? null : call(client, "getConnection");
      if (connection == null || !(boolean) call(connection, "isConnected")) {
        status.accept("Simple Voice Chat не подключён на этом сервере.");
        return;
      }
      if (!(boolean) call(call(connection, "getData"), "groupsEnabled")) {
        status.accept("На этом сервере отключены голосовые группы.");
        return;
      }

      Object state = staticCall(CLIENT_MANAGER, "getPlayerStateManager");
      UUID groupId = (UUID) call(state, "getGroupID");
      String template =
          options.template == null || options.template.isBlank()
              ? DEFAULT_TEMPLATE
              : options.template;
      if (groupId != null) {
        Object group = call(state, "getGroup");
        if (group == null) {
          status.accept("Данные голосовой группы ещё загружаются.");
          return;
        }
        boolean protectedGroup = (boolean) call(group, "hasPassword");
        String password = protectedGroup ? PASSWORDS.get(groupId) : null;
        if (protectedGroup && password == null) {
          status.accept(
              "Введите пароль текущей голосовой группы в настройках Ban Chat и повторите"
                  + " приглашение.");
          return;
        }
        sendPrivateText.accept(
            format(
                template, (String) call(group, "getName"), password, groupMembers(state, groupId)));
        return;
      }

      String password = newPassword(options);
      if (!validPassword(password, 24)) {
        status.accept("Пароль новой группы должен содержать от 1 до 24 допустимых символов.");
        return;
      }
      String name = "BanChat-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
      Class<?> groupType = Class.forName(VOICE_PACKAGE + "api.Group$Type");
      Object packet =
          Class.forName(CREATE_PACKET)
              .getConstructor(String.class, String.class, groupType)
              .newInstance(name, password, groupType.getField("NORMAL").get(null));
      Method send =
          Class.forName(VOICE_PACKAGE + "net.ClientServerNetManager")
              .getMethod("sendToServer", Class.forName(VOICE_PACKAGE + "net.Packet"));
      send.invoke(null, packet);
      pending =
          new PendingInvite(
              peer, name, password, template, sendPrivateText, status, System.nanoTime());
    } catch (ReflectiveOperationException | LinkageError failure) {
      status.accept(UNAVAILABLE);
    }
  }

  public static void tick() {
    long now = System.nanoTime();
    if (attempt != null && now - attempt.started >= TIMEOUT) {
      attempt = null;
    }
    PendingInvite invite = pending;
    if (invite == null) {
      return;
    }
    try {
      Object state = staticCall(CLIENT_MANAGER, "getPlayerStateManager");
      Object group = call(state, "getGroup");
      if (group != null
          && invite.name.equals(call(group, "getName"))
          && (boolean) call(group, "hasPassword")) {
        UUID groupId = (UUID) call(group, "getId");
        PASSWORDS.put(groupId, invite.password);
        pending = null;
        invite.send.accept(
            format(invite.template, invite.name, invite.password, groupMembers(state, groupId)));
      } else if (now - invite.started >= TIMEOUT) {
        pending = null;
        invite.status.accept(
            "Сервер не подтвердил создание голосовой группы для приглашения " + invite.peer + ".");
      }
    } catch (ReflectiveOperationException | LinkageError failure) {
      pending = null;
      invite.status.accept(UNAVAILABLE);
    }
  }

  public static void reset() {
    pending = null;
    attempt = null;
    PASSWORDS.clear();
  }

  public static boolean supplyPassword(String password) {
    if (!FabricLoader.getInstance().isModLoaded("voicechat") || !validPassword(password, 256)) {
      return false;
    }
    try {
      Object state = staticCall(CLIENT_MANAGER, "getPlayerStateManager");
      Object group = call(state, "getGroup");
      if (group == null || !(boolean) call(group, "hasPassword")) {
        return false;
      }
      PASSWORDS.put((UUID) call(group, "getId"), password);
      return true;
    } catch (ReflectiveOperationException | LinkageError failure) {
      return false;
    }
  }

  public static void onGroupRequest(Object packet) {
    String type = packet.getClass().getName();
    if (!CREATE_PACKET.equals(type) && !JOIN_PACKET.equals(type)) {
      return;
    }
    try {
      String password = (String) call(packet, "getPassword");
      UUID groupId = JOIN_PACKET.equals(type) ? (UUID) call(packet, "getGroup") : null;
      String name = CREATE_PACKET.equals(type) ? (String) call(packet, "getName") : null;
      Object state = staticCall(CLIENT_MANAGER, "getPlayerStateManager");
      if (groupId != null && groupId.equals(call(state, "getGroupID"))) {
        return;
      }
      long now = System.nanoTime();
      if (attempt != null
          && now - attempt.started < TIMEOUT
          && Objects.equals(attempt.id, groupId)
          && Objects.equals(attempt.name, name)
          && !Objects.equals(attempt.password, password)) {
        // Replies identify the group, so simultaneous different passwords are ambiguous.
        password = null;
      }
      attempt = new PasswordAttempt(groupId, name, password, now);
    } catch (ReflectiveOperationException | LinkageError failure) {
      attempt = null;
    }
  }

  public static boolean isGroupResponse(Object packet) {
    return JOINED_PACKET.equals(packet.getClass().getName());
  }

  public static void onGroupResponse(Object packet) {
    PasswordAttempt request = attempt;
    if (request == null) {
      return;
    }
    if (System.nanoTime() - request.started >= TIMEOUT) {
      attempt = null;
      return;
    }
    try {
      if ((boolean) call(packet, "isWrongPassword")) {
        attempt = null;
        return;
      }
      UUID id = (UUID) call(packet, "getGroup");
      Object state = staticCall(CLIENT_MANAGER, "getPlayerStateManager");
      Object group = call(state, "getGroup");
      if (id != null
          && group != null
          && id.equals(call(group, "getId"))
          && (id.equals(request.id)
              || (request.name != null && request.name.equals(call(group, "getName"))))) {
        attempt = null;
        if (request.password != null && (boolean) call(group, "hasPassword")) {
          PASSWORDS.put(id, request.password);
        }
      }
    } catch (ReflectiveOperationException | LinkageError failure) {
      attempt = null;
    }
  }

  private static String newPassword(Options options) {
    PasswordMode mode = options.passwordMode == null ? PasswordMode.DIGITS_4 : options.passwordMode;
    return switch (mode) {
      case DIGITS_4 -> digits(4);
      case DIGITS_6 -> digits(6);
      case PHRASE -> randomWord() + "-" + randomWord() + "-" + randomWord();
      case FIXED -> options.fixedPassword;
    };
  }

  private static String digits(int length) {
    StringBuilder result = new StringBuilder(length);
    for (int i = 0; i < length; i++) {
      result.append(RANDOM.nextInt(10));
    }
    return result.toString();
  }

  private static String randomWord() {
    return WORDS[RANDOM.nextInt(WORDS.length)];
  }

  private static boolean validPassword(String password, int maxLength) {
    return password != null
        && password.length() <= maxLength
        && !password.isBlank()
        && PASSWORD.matcher(password).matches();
  }

  private static List<String> groupMembers(Object state, UUID groupId)
      throws ReflectiveOperationException {
    // Simple Voice Chat excludes the local player's UUID when includeSelf is false.
    List<?> players =
        (List<?>) state.getClass().getMethod("getPlayerStates", boolean.class).invoke(state, false);
    var names = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
    for (Object player : players) {
      if (!groupId.equals(call(player, "getGroup")) || (boolean) call(player, "isDisconnected")) {
        continue;
      }
      String name = (String) call(player, "getName");
      if (name != null && !name.isBlank() && !INVALID_NAME.matcher(name).find()) {
        names.add(name);
      }
    }
    return List.copyOf(names);
  }

  private static String format(
      String template, String group, String password, List<String> members) {
    int locations =
        (int)
            PLACEHOLDER
                .matcher(template)
                .results()
                .filter(match -> MEMBERS_TOKEN.equals(match.group()))
                .count();
    if (locations == 0) {
      template += MEMBERS_TOKEN;
      locations = 1;
    }
    String base = substitute(template, group, password, "");
    if (members.isEmpty()) {
      return base;
    }
    int available = (MESSAGE_LIMIT - base.length()) / locations;
    return substitute(template, group, password, membersClause(members, available));
  }

  private static String membersClause(List<String> members, int available) {
    if (available <= MEMBERS_PREFIX.length()) {
      return "";
    }
    String complete = MEMBERS_PREFIX + String.join(", ", members);
    if (complete.length() <= available) {
      return complete;
    }
    StringBuilder shortened = new StringBuilder(MEMBERS_PREFIX);
    for (String member : members) {
      if (shortened.length() + member.length() + ", …".length() > available) {
        break;
      }
      shortened.append(member).append(", ");
    }
    return shortened.append('…').toString();
  }

  private static String substitute(String template, String group, String password, String members) {
    return PLACEHOLDER
        .matcher(template)
        .replaceAll(
            match ->
                Matcher.quoteReplacement(
                    switch (match.group()) {
                      case "{group}" -> group;
                      case "{password}" -> Objects.requireNonNullElse(password, "не нужен");
                      default -> members;
                    }));
  }

  private static Object staticCall(String className, String method)
      throws ReflectiveOperationException {
    return Class.forName(className).getMethod(method).invoke(null);
  }

  private static Object call(Object instance, String method) throws ReflectiveOperationException {
    return instance.getClass().getMethod(method).invoke(instance);
  }

  private record PendingInvite(
      String peer,
      String name,
      String password,
      String template,
      Consumer<String> send,
      Consumer<String> status,
      long started) {}

  private record PasswordAttempt(UUID id, String name, String password, long started) {}
}
