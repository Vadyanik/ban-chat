package ban.chat;

import java.util.List;

public final class ParserTest {
  public static void main(String[] args) {
    check(
        "[13:49:23] ✉✉✉ [surqq ➜ Вы]: дарова кстати я тебя видел",
        "surqq",
        "дарова кстати я тебя видел",
        false);
    check("[Вы ➜ Rezeer]: спасиб", "Rezeer", "спасиб", true);
    check("[self_name --> other_name]: hello", "other_name", "hello", true, "self_name");
    check("[player_name ===> You]: привіт", "player_name", "привіт", false, "Me");
    check("From player_2: private message", "player_2", "private message", false);
    check("[To buddy]: hey there", "buddy", "hey there", true);
    check("Player3 whispers to you: secret", "Player3", "secret", false);
    check("You whisper to player_4: hello", "player_4", "hello", true);
    check("обычный публичный чат", null, null, false);
    check("[Alice ➜ Bob]: public-looking", null, null, false, "Me");

    check("[13:49:24] ✉✉✉ [_Danran_ ➜ Вы]: ПривеТЕ!", "_Danran_", "ПривеТЕ!", false);
    check("[13:49:00] ✉✉✉ [astaroth_lakoste ➜ Вы]: привет", "astaroth_lakoste", "привет", false);
    check("§b[Вы ← Steve] тест", "Steve", "тест", false);
    check("[13:48:53] [Мир: Постройки #2] [G] Bob: [Steve ➜ Вы]: нет", null, null, false);
    check("[Steve -> me] hello", "Steve", "hello", false);
    assert Compose.first("один\r\nдва", 200).wire().equals("один ↵ два");
    assert Compose.first("12345😃6789", 6).rest().equals("😃6789");
    assert Compose.first("a".repeat(4000), 205).wire().length() == 205;
    assert Compose.first("привет\n/warp test", 220).wire().indexOf('\n') == -1;
    assert PmParser.template("[12:00] ЛС (Bob) >> привет", "ЛС ({peer}) >> {text}", false)
        .peer()
        .equals("Bob");
    assert PmParser.template("Bob: ЛС (Bob) >> привет", "ЛС ({peer}) >> {text}", false) == null;
    var custom =
        PmParser.parse(
            "PM: hello from Test_User", "Me", List.of("PM: (?<text>.*) from (?<peer>[\\w]+)"));
    assert custom != null
        && custom.peer().equals("Test_User")
        && custom.text().equals("hello")
        && !custom.outgoing();
    assert PepeLand.parse("§bNikolay в сети на сервере Постройки #2.").server().equals("Постройки #2");
    assert PepeLand.parse("Nikolay не в сети").server()==null;
    assert PepeLand.parse("<user> Nikolay не в сети")==null;
    assert PepeLand.parse("[Nikolay ➜ Вы]: Steve не в сети")==null;
    assert PepeLand.NOT_FOUND.matcher("Игрок не найден").matches();
    var online = Friends.entry("[18:27:33] ● Pisdk • Постройки 2 [Удалить]");
    assert online != null && online.name().equals("Pisdk") && "Постройки 2".equals(online.server()) : online;
    var offline = Friends.entry("○ Anskil_Aina • Был в сети 4 дн. назад [Удалить]");
    assert offline != null && offline.name().equals("Anskil_Aina") && offline.server() == null : offline;
    long ago = System.currentTimeMillis() - offline.lastOnline();
    assert Math.abs(ago - 4 * 86_400_000L) < 60_000 : ago;
    var minutes = Friends.entry("○ BuHoDeJluE • Был в сети 22 мин. назад");
    assert minutes != null && Math.abs(System.currentTimeMillis() - minutes.lastOnline() - 22 * 60_000L) < 60_000;
    var odd = Friends.entry("\ue001 Natono_UwUta \u2027 Постройки 1 [Удалить]");
    assert odd != null && odd.name().equals("Natono_UwUta") && "Постройки 1".equals(odd.server()) : odd;
    assert Friends.header("[18:37:40] PepeLand \u2022 Друзья (2 в сети)");
    assert Friends.header("\ue123 Друзья (2 в сети)");
    System.out.println("ParserTest passed");
  }

  private static void check(String input, String peer, String text, boolean outgoing) {
    check(input, peer, text, outgoing, "self_name");
  }

  private static void check(String input, String peer, String text, boolean outgoing, String self) {
    PmParser.Result actual = PmParser.parse(input, self, List.of());
    assert (actual == null) == (peer == null) : input + " => " + actual;
    if (actual != null) {
      assert actual.peer().equals(peer) : input + " peer=" + actual.peer();
      assert actual.text().equals(text) : input + " text=" + actual.text();
      assert actual.outgoing() == outgoing : input + " outgoing=" + actual.outgoing();
    }
  }
}
