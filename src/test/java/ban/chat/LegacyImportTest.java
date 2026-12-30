package ban.chat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

public final class LegacyImportTest {
  private static final String SERVER = "play.example.net";
  private static final String HISTORY =
      """
      {"version":1,"selfAliases":[],"conversations":[
        {"name":"Friend","unread":3,"messages":[
          {"time":300,"kind":"OUT","text":"could not send","status":"FAILED"},
          {"time":100,"kind":"IN","text":"привіт"},
          {"time":100,"kind":"IN","text":"привіт"},
          {"time":400,"kind":"OUT","text":"still unconfirmed","status":"UNCONFIRMED"},
          {"time":500,"kind":"ACTION","text":"waves"},
          {"time":501,"kind":"UNKNOWN","text":"skip"},
          {"time":"502","kind":"IN","text":"skip"}
        ]},
        {"name":"NewFriend","unread":1,"messages":[{"time":102,"kind":"IN","text":"hi"}]},
        {"name":"Owner","messages":[{"time":103,"kind":"IN","text":"self"}]},
        {"name":"?","messages":[{"time":104,"kind":"IN","text":"invalid name"}]}
      ]}
      """;

  public static void main(String[] args) throws Exception {
    Path gameDir = Files.createTempDirectory("banchat-legacy-test");
    try {
      Path legacy = Files.createDirectory(gameDir.resolve("pmessenger"));
      Path source = Files.writeString(legacy.resolve(SERVER + ".json"), HISTORY);
      String original = Files.readString(source);
      var book = new Store.Book();
      var friend = book.thread("FRIEND");
      friend.draft = "keep my draft";
      friend.unread = 2;
      friend.pinned = true;
      var existing = new Store.Message("привіт", false, false);
      existing.time = 100;
      existing.star = true;
      var newer = new Store.Message("Ban Chat message", true, false);
      newer.time = 1000;
      friend.messages.add(existing);
      friend.messages.add(newer);

      check(!LegacyImport.merge(gameDir, "other.example.net", "Owner", book), "different server");
      check(!LegacyImport.merge(gameDir, "../../" + SERVER, "Owner", book), "unsafe server");
      check(!LegacyImport.merge(gameDir, SERVER + ":25566", "Owner", book), "different port");
      check(
          LegacyImport.merge(gameDir, " PLAY.EXAMPLE.NET:25565 ", "Owner", book),
          "matching server");
      check(book.threads.size() == 2, "valid peer threads only");
      check(book.thread("NewFriend").unread == 1,"unread count");
      check(book.thread("friend") == friend, "case-insensitive peer merge");
      check(friend.unread == 2 && friend.pinned && friend.draft.equals("keep my draft"), "metadata");
      check(
          friend.messages.stream().map(message -> message.time).toList()
              .equals(List.of(100L, 100L, 300L, 400L, 500L, 1000L)),
          "chronology and multiset overlap");
      check(friend.messages.getFirst() == existing && existing.star, "existing message retained");
      check(friend.messages.get(2).out && friend.messages.get(2).failed, "failure retained");
      check(friend.messages.get(3).out && friend.messages.get(3).pending, "unconfirmed retained");
      check(Files.readString(source).equals(original), "source history remains intact");
      check(!LegacyImport.merge(gameDir, SERVER, "Owner", book), "same book retry");

      friend.messages.removeFirst();
      book.threads.remove("newfriend");
      var reloaded = Store.JSON.fromJson(Store.JSON.toJson(book), Store.Book.class);
      check(!LegacyImport.merge(gameDir, SERVER, "Owner", reloaded), "saved book retry");
      check(reloaded.threads.size() == 1, "deleted chat stays deleted");
      check(reloaded.thread("friend").messages.size() == 5, "trimmed message stays trimmed");

      Path customPort = legacy.resolve(SERVER + "_25566.json");
      Files.writeString(customPort, HISTORY.replace("\"version\":1", "\"version\":1,\"owner\":\"Owner\""));
      var otherAccount = new Store.Book();
      check(
          !LegacyImport.merge(gameDir, SERVER + ":25566", "Another", otherAccount),
          "explicit owner mismatch");
      check(otherAccount.threads.isEmpty(), "no changes for a mismatched owner");
      check(
          !LegacyImport.merge(gameDir, SERVER + "_25566", "Owner", new Store.Book()),
          "ambiguous filename alias");
      check(
          LegacyImport.merge(gameDir, SERVER + ":25566", "owner", otherAccount),
          "explicit owner and custom port match");

      var corruptBook = new Store.Book();
      Files.writeString(source, "{\"version\":1,\"conversations\":[");
      check(!LegacyImport.merge(gameDir, SERVER, "Owner", corruptBook), "invalid JSON");
      check(corruptBook.threads.isEmpty(), "failed parse leaves the book intact");
      Files.writeString(source, HISTORY);
      check(LegacyImport.merge(gameDir, SERVER, "Owner", corruptBook), "retry after source repair");
      Path old = gameDir.resolve("old.json");
      Files.writeString(old, "{\"threads\":{\"friend\":{\"name\":\"Friend\",\"unread\":1,\"messages\":[]}}}");
      var thread = Store.load(old, new Store.Book()).threads.get("friend");
      check("".equals(thread.note) && "".equals(thread.draft) && thread.unread == 1 && thread.later.isEmpty(), "fields missing from an old file keep defaults");
      System.out.println("LegacyImportTest passed");
    } finally {
      try (var paths = Files.walk(gameDir)) {
        for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
      }
    }
  }

  private static void check(boolean condition, String description) {
    if (!condition) throw new AssertionError(description);
  }
}
