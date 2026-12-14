package ban.chat;

import static ban.chat.BanChat.*;

import java.awt.*;
import java.awt.image.*;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

/**
 * A small Java2D-painted texture shown at native resolution. Painters work in "half GUI pixels":
 * a sprite w×h GUI pixels has a (2w)×(2h) design canvas.
 */
final class Sprite {
  final Identifier id;
  DynamicTexture texture;
  BufferedImage image;
  int key = -1, pw, ph;

  Sprite(String name) {
    id = Identifier.fromNamespaceAndPath("banchat", name);
  }

  void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int k, Consumer<Graphics2D> painter) {
    int gui = Math.max(1, mc().getWindow().getGuiScale());
    if (texture == null || w * gui != pw || h * gui != ph) {
      close();
      pw = w * gui;
      ph = h * gui;
      image = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
      texture = new DynamicTexture("Ban Chat " + id.getPath(), pw, ph, false);
      mc().getTextureManager().register(id, texture);
      key = -1;
    }
    if (k != key) {
      key = k;
      Graphics2D gr = image.createGraphics();
      try {
        gr.setComposite(AlphaComposite.Clear);
        gr.fillRect(0, 0, pw, ph);
        gr.setComposite(AlphaComposite.SrcOver);
        gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        gr.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        gr.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        gr.scale(gui / 2.0, gui / 2.0);
        painter.accept(gr);
      } catch (RuntimeException e) {
        org.slf4j.LoggerFactory.getLogger("BanChat").warn("Sprite {} failed", id, e);
      } finally {
        gr.dispose();
      }
      int[] src = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
      var dst = MemoryUtil.memIntBuffer(texture.getPixels().getPointer(), src.length);
      for (int i = 0; i < src.length; i++) {
        int c = src[i];
        dst.put(i, (c & 0xff00ff00) | (c >>> 16 & 0xff) | (c & 0xff) << 16);
      }
      texture.upload();
    }
    g.blit(id, x, y, x + w, y + h, 0, 1, 0, 1);
  }

  void close() {
    if (texture != null) {
      mc().getTextureManager().release(id);
      texture = null;
    }
  }

  // ---------------- shared painting helpers ----------------

  static void label(Graphics2D g, String s, int x, int y, int size, int rgb) {
    g.setColor(new Color(rgb));
    g.setFont((size < 0 ? Canvas.BOLD : Canvas.NORMAL).deriveFont((float) Math.abs(size)));
    g.drawString(s, x, y);
  }

  static int width(Graphics2D g, String s, int size) {
    return g.getFontMetrics((size < 0 ? Canvas.BOLD : Canvas.NORMAL).deriveFont((float) Math.abs(size))).stringWidth(s);
  }

  static String cut(Graphics2D g, String s, int size, int max) {
    if (width(g, s, size) <= max) return s;
    int end = 0;
    while (end < s.length()) {
      int next = s.offsetByCodePoints(end, 1);
      if (width(g, s.substring(0, next) + "…", size) > max) break;
      end = next;
    }
    return s.substring(0, end) + "…";
  }

  private static final Graphics2D MEASURE =
      new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();

  static {
    MEASURE.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
  }

  static int measure(String s, int size) {
    return width(MEASURE, s, size);
  }

  static void round(Graphics2D g, int x, int y, int w, int h, int r, int argb) {
    g.setColor(new Color(argb, true));
    g.fillRoundRect(x, y, w, h, r * 2, r * 2);
  }

  static void head(Graphics2D g, String name, int x, int y, int d) {
    int[] a = opts.heads ? heads.get(name) : null;
    if (a == null) {
      int color = new int[] {0x5865f2, 0x3ba55c, 0xfaa61a, 0xed4245, 0xeb459e, 0x4f9fdc}[
          Math.floorMod(name.toLowerCase(Locale.ROOT).hashCode(), 6)];
      g.setColor(new Color(color));
      g.fillRect(x, y, d, d);
      String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
      int size = -Math.max(9, d * 9 / 20);
      label(g, letter, x + (d - width(g, letter, size)) / 2, y + d / 2 + Math.abs(size) * 7 / 20, size, 0xffffff);
      return;
    }
    var im = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
    im.setRGB(0, 0, 8, 8, a, 0, 8);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    g.drawImage(im, x, y, d, d, null);
  }

  // ---------------- HUD: unread counter + notification banner ----------------

  static final Sprite COUNTER = new Sprite("hud_counter"), BANNER = new Sprite("hud_banner");

  static void hud(GuiGraphicsExtractor g, int unread, boolean counter) {
    boolean dc = opts.style == 1;
    int right = g.guiWidth() - 4;
    // Leave room for Symbol Chat's font bar at the top of the open chat.
    int top = mc().gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen ? 24 : 4;
    if (counter) {
      String keyName = BanChat.key.getTranslatedKeyMessage().getString();
      String num = unread > 99 ? "99+" : String.valueOf(unread);
      int w = (int) Math.ceil((40 + Math.max(20, measure(num, -12) + 10) + 8 + measure(keyName, 12) + 14) / 2.0);
      COUNTER.draw(g, right - w, top, w, 16, java.util.Objects.hash(unread, keyName, dc, w), gr -> {
        int W = w * 2, H = 32;
        round(gr, 0, 0, W, H, dc ? 8 : 16, dc ? 0xf0111214 : 0xf017212b);
        DesktopIcon.draw(gr, "chat", 18, 16, 18, dc ? 0xdbdee1 : 0x6ab2f2);
        String n = unread > 99 ? "99+" : String.valueOf(unread);
        int bw = Math.max(20, width(gr, n, -12) + 10);
        round(gr, 32, 6, bw, 20, 10, dc ? 0xfff23f43 : 0xff3e6a99);
        label(gr, n, 32 + (bw - width(gr, n, -12)) / 2, 21, -12, 0xffffff);
        label(gr, keyName, 40 + bw, 21, 12, dc ? 0x949ba4 : 0x7f91a4);
      });
      top += 20;
    }
    if (until > System.currentTimeMillis()) {
      int w = Math.min(190, g.guiWidth() - 8), h = noticeFrom.isEmpty() ? 22 : 34;
      boolean hasHead = !noticeFrom.isEmpty() && opts.heads && heads.get(noticeFrom) != null;
      BANNER.draw(g, right - w, top, w, h, java.util.Objects.hash(notice, noticeFrom, dc, w, h, hasHead), gr -> {
        int W = w * 2, H = h * 2;
        gr.setColor(new Color(0x50000000, true));
        gr.fillRoundRect(2, 4, W - 4, H - 4, 16, 16);
        round(gr, 0, 0, W - 2, H - 4, dc ? 8 : 10, dc ? 0xf8111214 : 0xf817212b);
        if (noticeFrom.isEmpty()) {
          DesktopIcon.draw(gr, "bell", 20, (H - 4) / 2, 18, dc ? 0x5865f2 : 0x6ab2f2);
          label(gr, cut(gr, notice, 13, W - 50), 38, (H - 4) / 2 + 5, 13, dc ? 0xdbdee1 : 0xf5f5f5);
        } else {
          head(gr, noticeFrom, 12, 12, 40);
          label(gr, cut(gr, noticeFrom, -14, W - 80), 64, 28, -14, dc ? 0xf2f3f5 : 0xffffff);
          String body = notice.startsWith(noticeFrom) ? notice.substring(noticeFrom.length()).strip() : notice;
          label(gr, cut(gr, body, 13, W - 80), 64, 50, 13, dc ? 0xb5bac1 : 0x9fb0c1);
          if (dc) {
            round(gr, 0, 0, 4, H - 4, 2, 0xff5865f2);
          }
        }
      });
    }
  }

  // ---------------- "ЛС" button in the vanilla chat ----------------

  static final class ChatButton extends AbstractButton {
    static final Sprite sprite = new Sprite("chat_button");
    final Runnable open;

    ChatButton(int x, int y, Runnable open) {
      super(x, y, 22, 16, Component.literal("Ban Chat"));
      this.open = open;
    }

    @Override
    public void onPress(InputWithModifiers input) {
      open.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
      boolean dc = opts.style == 1, over = isHoveredOrFocused();
      int unread = book.threads.values().stream().filter(t -> !t.muted).mapToInt(t -> t.unread).sum();
      sprite.draw(g, getX(), getY(), width, height, java.util.Objects.hash(dc, over, unread), gr -> {
        round(gr, 0, 0, 44, 32, dc ? 10 : 16, over ? (dc ? 0xff5865f2 : 0xff2b5278) : (dc ? 0xf02b2d31 : 0xf017212b));
        DesktopIcon.draw(gr, "chat", 22, 16, 20, over ? 0xffffff : dc ? 0xdbdee1 : 0x6ab2f2);
        if (unread > 0) {
          gr.setColor(new Color(0xf23f43));
          gr.fillOval(30, 2, 12, 12);
        }
      });
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
      defaultButtonNarrationText(out);
    }
  }
}
