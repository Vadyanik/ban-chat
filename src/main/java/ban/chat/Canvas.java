package ban.chat;

import static ban.chat.BanChat.*;

import java.awt.*;
import java.awt.image.*;
import java.util.*;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

/**
 * Java2D surface drawn at the real framebuffer resolution. Layout uses "design" pixels (W x H);
 * the graphics transform maps them onto physical pixels, so text and shapes stay sharp at any GUI
 * scale.
 */
abstract class Canvas {
  static final int WHITE = 0xffffff;

  static Font font(String file, int style) {
    try (var in = Canvas.class.getResourceAsStream("/assets/banchat/font/" + file + ".ttf")) {
      return Font.createFont(Font.TRUETYPE_FONT, in);
    } catch (Exception e) {
      return new Font("SansSerif", style, 14);
    }
  }

  static final Font NORMAL = font("sans", 0), BOLD = font("bold", 1);

  final Panel p;
  final Identifier id;
  final int W, H, scale, pw, ph;
  final double zoom;
  final boolean dc;
  final BufferedImage canvas;
  DynamicTexture texture;
  Graphics2D g;
  int x, y, state;
  long last;
  List<Panel.Hit> areas = List.of();
  Rectangle tipArea;
  String tip = "";

  Canvas(Panel screen, String name) {
    p = screen;
    id = Identifier.fromNamespaceAndPath("banchat", name);
    dc = opts.style == 1;
    int gui = Math.max(1, mc().getWindow().getGuiScale());
    // Design space: comfortable 760..1920 px wide layout. Physical: exact framebuffer pixels.
    int minScale = Math.max(1, (760 + p.width - 1) / p.width);
    scale = Math.clamp(gui, minScale, Math.max(minScale, 1920 / p.width));
    W = p.width * scale;
    H = p.height * scale;
    pw = p.width * gui;
    ph = p.height * gui;
    zoom = gui / (double) scale;
    canvas = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
  }

  abstract void draw();

  /** Everything that should trigger a redraw besides hover and notices. */
  abstract int key();

  void close() {
    if (texture != null) {
      mc().getTextureManager().release(id);
      texture = null;
    }
  }

  void render(GuiGraphicsExtractor gg, int mx, int my) {
    x = mx * scale;
    y = my * scale;
    long now = System.currentTimeMillis();
    int hover = -1;
    for (int i = areas.size() - 1; i >= 0; i--)
      if (areas.get(i).has(mx, my)) {
        hover = i;
        break;
      }
    boolean toast = now < until || !Store.error.isEmpty();
    int k = Objects.hash(hover, key(), toast, notice, Store.error, dirty);
    if (texture == null || k != state || now - last >= 1000) {
      state = k;
      last = now;
      tipArea = null;
      tip = "";
      g = canvas.createGraphics();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(
            RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(
            RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.scale(zoom, zoom);
        draw();
        if (toast) toast();
        if (tipArea != null && !tip.isEmpty()) tooltip();
        areas = List.copyOf(p.hits);
      } finally {
        g.dispose();
      }
      upload();
    } else p.hits.addAll(areas);
    p.hint = "";
    gg.blit(id, 0, 0, p.width, p.height, 0, 1, 0, 1);
  }

  private void upload() {
    if (texture == null) {
      texture = new DynamicTexture("Ban Chat " + id.getPath(), pw, ph, false);
      mc().getTextureManager().register(id, texture);
    }
    int[] src = ((DataBufferInt) canvas.getRaster().getDataBuffer()).getData();
    var dst = MemoryUtil.memIntBuffer(texture.getPixels().getPointer(), src.length);
    for (int i = 0; i < src.length; i++) {
      int c = src[i];
      dst.put(i, (c & 0xff00ff00) | (c >>> 16 & 0xff) | (c & 0xff) << 16);
    }
    texture.upload();
  }

  // ---------- primitives (design pixels) ----------

  void fill(int l, int t, int w, int h, int radius, int color) {
    g.setColor(new Color(color, (color >>> 24) != 0));
    if (radius <= 0) g.fillRect(l, t, w, h);
    else g.fillRoundRect(l, t, w, h, radius * 2, radius * 2);
  }

  void stroke(int l, int t, int w, int h, int radius, int color) {
    g.setColor(new Color(color, (color >>> 24) != 0));
    g.setStroke(new BasicStroke(1.5f));
    g.drawRoundRect(l, t, w, h, radius * 2, radius * 2);
  }

  void circle(int cx, int cy, int r, int color) {
    g.setColor(new Color(color, (color >>> 24) != 0));
    g.fillOval(cx - r, cy - r, r * 2, r * 2);
  }

  void line(int a, int b, int c, int d, int rgb) {
    g.setColor(new Color(rgb));
    g.setStroke(new BasicStroke(1));
    g.drawLine(a, b, c, d);
  }

  Font face(int size) {
    return (size < 0 ? BOLD : NORMAL).deriveFont((float) Math.abs(size));
  }

  int width(String s, int size) {
    return g.getFontMetrics(face(size)).stringWidth(s);
  }

  String cut(String s, int size, int max) {
    if (width(s, size) <= max) return s;
    int end = 0;
    while (end < s.length()) {
      int next = s.offsetByCodePoints(end, 1);
      if (width(s.substring(0, next) + "…", size) > max) break;
      end = next;
    }
    return s.substring(0, end) + "…";
  }

  void label(String s, int xx, int yy, int size, int color) {
    g.setColor(new Color(color));
    g.setFont(face(size));
    g.drawString(s, xx, yy);
  }

  boolean hit(int a, int t, int w, int h, String tipText, Runnable click, Runnable alt) {
    int l = Math.round((float) a / scale), top = Math.round((float) t / scale);
    int r = Math.round((float) (a + w) / scale), b = Math.round((float) (t + h) / scale);
    boolean over = p.hit(l, top, r - l, b - top, tipText, click, alt);
    if (over) {
      tip = tipText == null ? "" : tipText;
      tipArea = new Rectangle(a, t, w, h);
    }
    return over;
  }

  /** Captures clicks over an area without a tooltip, e.g. under popups. */
  void block(int a, int t, int w, int h, Runnable click) {
    p.hit(a / scale, t / scale, (w + scale - 1) / scale, (h + scale - 1) / scale, "", click, click);
    if (x >= a && x < a + w && y >= t && y < t + h) {
      tip = "";
      tipArea = null;
    }
  }

  void icon(String name, int cx, int cy, int size, int color, int hoverColor, String t, Runnable click) {
    boolean over = hit(cx - 16, cy - 16, 32, 32, t, click, null);
    DesktopIcon.draw(g, name, cx, cy, size, over ? hoverColor : color);
  }

  /** Square Minecraft head, pixel-sharp. */
  void avatar(String name, int xx, int yy, int d) {
    int[] a = opts.heads ? heads.get(name) : null;
    if (a == null) {
      int color =
          new int[] {0x5865f2, 0x3ba55c, 0xfaa61a, 0xed4245, 0xeb459e, 0x4f9fdc}[
              Math.floorMod(name.toLowerCase(Locale.ROOT).hashCode(), 6)];
      fill(xx, yy, d, d, 0, color);
      String letter = name.substring(0, 1).toUpperCase(Locale.ROOT);
      int size = -Math.max(9, d * 9 / 20);
      label(letter, xx + (d - width(letter, size)) / 2, yy + d / 2 + Math.abs(size) * 7 / 20, size, WHITE);
      return;
    }
    var im = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
    im.setRGB(0, 0, 8, 8, a, 0, 8);
    var old = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    g.drawImage(im, xx, yy, d, d, null);
    if (old != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
  }

  void badge(int right, int cy, int count, int rgb) {
    String s = count > 99 ? "99+" : "" + count;
    int w = Math.max(18, width(s, -11) + 10);
    fill(right - w, cy - 9, w, 18, 9, rgb);
    label(s, right - (w + width(s, -11)) / 2, cy + 4, -11, WHITE);
  }

  /** Switch styled after the active theme. */
  void toggle(int xx, int yy, boolean on) {
    if (dc) {
      fill(xx, yy, 40, 24, 12, on ? 0x23a55a : 0x80848e);
      circle(on ? xx + 28 : xx + 12, yy + 12, 9, WHITE);
      DesktopIcon.draw(g, on ? "check" : "close", on ? xx + 28 : xx + 12, yy + 12, on ? 12 : 10, on ? 0x23a55a : 0x80848e);
    } else {
      fill(xx + 2, yy + 5, 34, 14, 7, on ? 0x5288c1 : 0x3d4d5d);
      circle(on ? xx + 29 : xx + 9, yy + 12, 9, on ? 0x6ab2f2 : 0x17212b);
      g.setColor(new Color(on ? 0x6ab2f2 : 0x6c7883));
      g.setStroke(new BasicStroke(2));
      g.drawOval((on ? xx + 29 : xx + 9) - 8, yy + 4, 16, 16);
    }
  }

  void tooltip() {
    String s = cut(tip, -13, 420);
    int w = width(s, -13) + 20, h = 30;
    int cx = tipArea.x + tipArea.width / 2;
    int l = Math.clamp(cx - w / 2, 6, W - w - 6);
    int t = tipArea.y - h - 6;
    if (t < 4) t = tipArea.y + tipArea.height + 6;
    int bg = dc ? 0x111214 : 0x242f3d;
    g.setColor(new Color(0x40000000, true));
    g.fillRoundRect(l, t + 2, w, h, 10, 10);
    fill(l, t, w, h, 5, bg);
    if (dc) {
      int ax = Math.clamp(cx, l + 8, l + w - 8);
      boolean below = t > tipArea.y;
      g.setColor(new Color(bg));
      g.fillPolygon(
          new int[] {ax - 5, ax + 5, ax},
          below ? new int[] {t, t, t - 5} : new int[] {t + h, t + h, t + h + 5},
          3);
    }
    label(s, l + 10, t + 20, -13, dc ? 0xdbdee1 : 0xf5f5f5);
  }

  void toast() {
    String s = cut(Store.error.isEmpty() ? notice : Store.error, 14, Math.min(560, W - 80));
    int w = width(s, 14) + 36, h = 40, l = (W - w) / 2, t = H - 150;
    g.setColor(new Color(0x50000000, true));
    g.fillRoundRect(l, t + 3, w, h, 16, 16);
    fill(l, t, w, h, dc ? 8 : 10, dc ? 0x111214 : 0xe6182533);
    label(s, l + 18, t + 25, 14, Store.error.isEmpty() ? (dc ? 0xdbdee1 : WHITE) : 0xff8a80);
  }
}
