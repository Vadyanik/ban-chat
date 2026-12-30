package ban.chat;

import static ban.chat.BanChat.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** What is drawn outside the messenger: notification, unread counter, button in the chat. */
final class Hud {
  private Hud() {}

  private static final Ui ui = new Ui();

  static void draw(GuiGraphicsExtractor g, int unread, boolean counter) {
    int scale = Ui.unit();
    // Leave room for Symbol Chat's font bar at the top of the open chat.
    float top = mc().gui.screen() instanceof ChatScreen ? 24 : 4;
    ui.begin(g, scale, 0, top);
    try {
      int right = mc().getWindow().getWidth() / scale - 4, y = 0;
      String key = BanChat.key.getTranslatedKeyMessage().getString();
      long now = System.currentTimeMillis();
      if (until > now) {
        // slides in from the edge and back out
        double in = Math.clamp((now - noticeAt) / 160.0, 0, 1), out = Math.clamp((until - now) / 160.0, 0, 1);
        double part = Math.min(in, out);
        int w = noticeFrom.isEmpty() ? Math.min(210, Ui.width(notice) + 30) : 210;
        int shift = (int) Math.round((w + 8) * (1 - part) * (1 - part));
        y += banner(right - w + shift, w, key) + 4;
      }
      if (counter) {
        int bw = Math.max(11, Ui.width(unread > 99 ? "99+" : "" + unread) + 5);
        int w = 17 + bw + 5 + Ui.width(key) + 5;
        ui.fill(right - w, y, w, 17, 0xe0000000 | Ui.pop);
        ui.icon("chat", right - w + 4, y + 3, Ui.text);
        ui.badge(right - w + 18 + bw, y + 3, unread);
        ui.text(key, right - 5 - Ui.width(key), y + 5, Ui.muted);
      }
    } finally {
      ui.end();
    }
  }

  private static int banner(int x, int w, String key) {
    if (noticeFrom.isEmpty()) {
      ui.fill(x, 0, w, 19, 0xf0000000 | Ui.pop);
      ui.fill(x, 0, 2, 19, Ui.ACCENT);
      ui.icon("bell", x + 7, 4, Ui.ACCENT);
      ui.text(Ui.cut(notice, w - 28, false), x + 23, 6, Ui.text);
      return 19;
    }
    var lines = Ui.font().split(Compose.render(notice.replace(" ↵ ", " "), opts.markdown), w - 42);
    int n = Math.min(3, lines.size()), h = Math.max(36, 21 + n * 12 + 2);
    ui.fill(x, 0, w, h, 0xf0000000 | Ui.pop);
    ui.fill(x, 0, 2, h, Ui.ACCENT);
    ui.head(noticeFrom, x + 7, 6, 24);
    String hint = key + " — ответить";
    boolean room = Ui.width(noticeFrom, true) + Ui.width(hint) + 52 < w;
    ui.bold(Ui.cut(noticeFrom, w - 44, true), x + 37, 7, Ui.strong);
    if (room) ui.text(hint, x + w - 6 - Ui.width(hint), 7, Ui.faint);
    for (int i = 0; i < n; i++) {
      ui.text(lines.get(i), x + 37, 20 + i * 12, Ui.text);
      if (i == n - 1 && n < lines.size()) ui.text("…", x + 37 + Ui.font().width(lines.get(i)), 20 + i * 12, Ui.text);
    }
    return h;
  }

  /** Opens the messenger from the vanilla chat. */
  static final class ChatButton extends AbstractButton {
    private final Ui ui = new Ui();
    private final Runnable open;

    ChatButton(int x, int y, Runnable open) {
      super(x, y, 17, 17, Component.literal("Ban Chat"));
      this.open = open;
    }

    @Override
    public void onPress(InputWithModifiers input) {
      open.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
      boolean over = isHoveredOrFocused();
      int unread = book.threads.values().stream().filter(t -> !t.muted).mapToInt(t -> t.unread).sum();
      ui.begin(g, Ui.gui(), getX(), getY());
      ui.fill(0, 0, 17, 17, over ? Ui.ACCENT : 0xe0000000 | Ui.pop);
      ui.icon("chat", 3, 3, over ? Ui.WHITE : Ui.text);
      if (unread > 0) {
        int w = Math.max(11, Ui.width(unread > 99 ? "99+" : "" + unread) + 5);
        ui.badge(19 + w, 3, unread);
      }
      ui.end();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
      defaultButtonNarrationText(out);
    }
  }
}
