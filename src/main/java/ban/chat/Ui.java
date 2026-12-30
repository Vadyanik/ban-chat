package ban.chat;

import static ban.chat.BanChat.*;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.*;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * Immediate-mode drawing on one pixel grid. A unit is exactly one pixel of Minecraft's font and a
 * whole number of screen pixels, so text, icons, heads and boxes always line up and stay sharp.
 * Everything is drawn by the game itself every frame; all corners are square.
 */
final class Ui {
  static final int ACCENT = 0x5865f2, ACCENT_DARK = 0x4752c4, GREEN = 0x23a55a, YELLOW = 0xf0b232,
      RED = 0xda373c, OFF = 0x80848e, LINK = 0x5ea9ff, WHITE = 0xffffff, SELECTION = 0x3b4a8f;

  /** Theme colours, see {@link #theme}. */
  static int base, main, raised, hover, selected, line, pop, field, text, strong, muted, faint;

  static final String[] THEMES = {"Тёмная", "Пепельная", "Чёрная"};

  static void theme(int n) {
    int[] c = switch (n) {
      case 1 -> new int[] {
        0x232428, 0x313338, 0x383a40, 0x2e3035, 0x404249, 0x3f4147, 0x1e1f22, 0x1e1f22, 0xdbdee1, 0xf2f3f5, 0xa3a8b0, 0x858992};
      case 2 -> new int[] {
        0x000000, 0x070709, 0x16161a, 0x101013, 0x222228, 0x202024, 0x121215, 0x16161a, 0xdcdde0, 0xffffff, 0x97989f, 0x707179};
      default -> new int[] {
        0x121214, 0x1a1a1e, 0x222327, 0x1f1f24, 0x2c2c31, 0x2a2a30, 0x111113, 0x111113, 0xdfe0e2, 0xfbfbfb, 0x9b9ca4, 0x777881};
    };
    base = c[0]; main = c[1]; raised = c[2]; hover = c[3]; selected = c[4]; line = c[5];
    pop = c[6]; field = c[7]; text = c[8]; strong = c[9]; muted = c[10]; faint = c[11];
  }

  record Hit(int x, int y, int w, int h, Runnable left, Runnable right) {
    boolean has(double a, double b) {
      return a >= x && a < x + w && b >= y && b < y + h;
    }
  }

  GuiGraphicsExtractor g;
  /** Screen pixels per unit. */
  int scale = 1;
  int W, H;
  double mx, my;
  float dt;
  private long frame;
  final List<Hit> hits = new ArrayList<>();
  private int[] clip;
  /** While a popup is open, everything below it ignores the mouse. */
  boolean modal, overlay;
  private String tip = "";
  private int[] tipArea;

  static Font font() {
    return mc().font;
  }

  /** Screen pixels per unit for the current window: about 540 units of height. */
  static int unit() {
    var w = mc().getWindow();
    int s = Math.max(1, Math.round(w.getHeight() / 540f)) + Math.clamp(opts.uiScale, -1, 1);
    while (s > 1 && w.getWidth() / s < 520) s--;
    return Math.max(1, s);
  }

  static int gui() {
    return Math.max(1, mc().getWindow().getGuiScale());
  }

  /** Starts a full-screen frame. */
  void begin(GuiGraphicsExtractor graphics, double guiX, double guiY) {
    scale = unit();
    begin(graphics, scale, 0, 0);
    var w = mc().getWindow();
    W = Math.ceilDiv(w.getWidth(), scale);
    H = Math.ceilDiv(w.getHeight(), scale);
    mx = toUnits(guiX);
    my = toUnits(guiY);
    long now = System.nanoTime();
    dt = Math.clamp((now - frame) / 1e9f, 0, .1f);
    frame = now;
    hits.clear();
    tip = "";
    tipArea = null;
    overlay = false;
  }

  /** Starts drawing at a GUI position with a given number of screen pixels per unit. */
  void begin(GuiGraphicsExtractor graphics, int pixels, float x, float y) {
    g = graphics;
    scale = pixels;
    clip = null;
    g.pose().pushMatrix();
    g.pose().translate(x, y);
    g.pose().scale(pixels / (float) gui());
  }

  void end() {
    g.pose().popMatrix();
  }

  double toUnits(double guiCoordinate) {
    return guiCoordinate * gui() / scale;
  }

  /** Everything after this is above the page and is the only thing that takes the mouse. */
  void overlay() {
    g.nextStratum();
    overlay = true;
  }

  // ---------------- shapes ----------------

  static int argb(int c) {
    return (c >>> 24) == 0 ? 0xff000000 | c : c;
  }

  void fill(int x, int y, int w, int h, int c) {
    if (w > 0 && h > 0) g.fill(x, y, x + w, y + h, argb(c));
  }

  void frame(int x, int y, int w, int h, int c) {
    fill(x, y, w, 1, c);
    fill(x, y + h - 1, w, 1, c);
    fill(x, y + 1, 1, h - 2, c);
    fill(x + w - 1, y + 1, 1, h - 2, c);
  }

  /** A floating box: hard shadow, body and border. */
  void box(int x, int y, int w, int h) {
    fill(x + 2, y + 2, w, h, 0x70000000);
    fill(x, y, w, h, pop);
    frame(x, y, w, h, line);
  }

  void clip(int x, int y, int w, int h) {
    clip = new int[] {x, y, x + w, y + h};
    g.enableScissor(x, y, x + w, y + h);
  }

  void unclip() {
    clip = null;
    g.disableScissor();
  }

  void icon(String name, int x, int y, int color) {
    Icons.draw(g, name, x, y, argb(color));
  }

  // ---------------- text ----------------

  /** Interface text: pack glyphs and emoji keep their own colours and are never emboldened. */
  static Component styled(String s, boolean bold) {
    var out = Component.empty();
    int from = 0;
    boolean emoji = false;
    for (int i = 0; i <= s.length(); ) {
      boolean end = i == s.length();
      int cp = end ? 0 : s.codePointAt(i);
      boolean e = !end && Emoji.is(cp);
      if (end || e != emoji) {
        if (i > from) {
          Style st = emoji ? Style.EMPTY.withColor(WHITE) : bold ? Style.EMPTY.withBold(true) : Style.EMPTY;
          out.append(Component.literal(s.substring(from, i)).withStyle(st));
        }
        from = i;
        emoji = e;
      }
      if (end) break;
      i += Character.charCount(cp);
    }
    return out;
  }

  static int width(String s, boolean bold) {
    return font().width(styled(s, bold));
  }

  static int width(String s) {
    return width(s, false);
  }

  static String cut(String s, int max, boolean bold) {
    if (width(s, bold) <= max) return s;
    int end = 0;
    while (end < s.length()) {
      int next = s.offsetByCodePoints(end, 1);
      if (width(s.substring(0, next) + "…", bold) > max) break;
      end = next;
    }
    return s.substring(0, end).stripTrailing() + "…";
  }

  /** y is the top of the letters; capitals are 7 units tall. */
  void text(String s, int x, int y, int c) {
    g.text(font(), styled(s, false), x, y, argb(c), false);
  }

  void bold(String s, int x, int y, int c) {
    g.text(font(), styled(s, true), x, y, argb(c), false);
  }

  void text(FormattedCharSequence s, int x, int y, int c) {
    g.text(font(), s, x, y, argb(c), false);
  }

  void big(FormattedCharSequence s, int x, int y, int k, int c) {
    g.pose().pushMatrix();
    g.pose().translate(x, y);
    g.pose().scale(k);
    g.text(font(), s, 0, 0, argb(c), false);
    g.pose().popMatrix();
  }

  void big(String s, int x, int y, int k, int c) {
    big(styled(s, false).getVisualOrderText(), x, y, k, c);
  }

  /** Wrapped paragraph; returns its height. */
  int paragraph(String s, int x, int y, int w, int c) {
    var lines = font().split(styled(s, false), w);
    for (int i = 0; i < lines.size(); i++) text(lines.get(i), x, y + i * 11, c);
    return lines.size() * 11;
  }

  // ---------------- mouse ----------------

  boolean over(int x, int y, int w, int h) {
    if (modal && !overlay) return false;
    if (clip != null && (mx < clip[0] || my < clip[1] || mx >= clip[2] || my >= clip[3])) return false;
    return mx >= x && my >= y && mx < x + w && my < y + h;
  }

  /** Registers a clickable area and tells whether the mouse is over it. */
  boolean hit(int x, int y, int w, int h, String tooltip, Runnable left, Runnable right) {
    if (modal && !overlay) return false;
    int l = x, t = y, r = x + w, b = y + h;
    if (clip != null) {
      l = Math.max(l, clip[0]);
      t = Math.max(t, clip[1]);
      r = Math.min(r, clip[2]);
      b = Math.min(b, clip[3]);
    }
    if (r <= l || b <= t) return false;
    hits.add(new Hit(l, t, r - l, b - t, left, right));
    boolean over = over(x, y, w, h);
    if (over) {
      tip = tooltip == null ? "" : tooltip;
      tipArea = new int[] {x, y, w, h};
      if (left != null) g.requestCursor(CursorTypes.POINTING_HAND);
    }
    return over;
  }

  boolean hit(int x, int y, int w, int h, Runnable left) {
    return hit(x, y, w, h, "", left, null);
  }

  /** Swallows the mouse so nothing underneath reacts. */
  void block(int x, int y, int w, int h, Runnable click) {
    hits.add(new Hit(x, y, w, h, click, click));
    if (over(x, y, w, h)) {
      tip = "";
      tipArea = null;
      g.requestCursor(CursorTypes.ARROW);
    }
  }

  boolean click(double x, double y, boolean right) {
    for (Hit h : List.copyOf(hits).reversed())
      if (h.has(x, y)) {
        Runnable r = right ? h.right : h.left;
        if (r != null) {
          r.run();
          return true;
        }
      }
    return false;
  }

  /** A 11×11 icon in a 16×16 clickable cell. */
  void button(String icon, int x, int y, int color, String tooltip, Runnable run) {
    boolean over = hit(x, y, 16, 16, tooltip, run, null);
    if (over) fill(x, y, 16, 16, selected);
    icon(icon, x + 3, y + 3, over ? strong : color);
  }

  /** Filled button with a label; returns its width. */
  int action(String label, int x, int y, int h, int color, int overColor, Runnable run) {
    int w = width(label) + 16;
    boolean over = hit(x, y, w, h, run);
    fill(x, y, w, h, over ? overColor : color);
    text(label, x + 8, y + (h - 7) / 2, WHITE);
    return w;
  }

  void tooltip() {
    if (tipArea == null || tip.isEmpty()) return;
    g.nextStratum();
    var lines = font().split(styled(tip, false), 220);
    int w = lines.stream().mapToInt(font()::width).max().orElse(0) + 10, h = lines.size() * 11 + 7;
    int x = Math.clamp(tipArea[0] + (tipArea[2] - w) / 2, 3, Math.max(3, W - w - 4));
    int y = tipArea[1] - h - 3;
    if (y < 2) y = tipArea[1] + tipArea[3] + 3;
    box(x, y, w, h);
    for (int i = 0; i < lines.size(); i++) text(lines.get(i), x + 5, y + 5 + i * 11, text);
  }

  // ---------------- players ----------------

  static int nickColor(String name) {
    return new int[] {0x5865f2, 0x3ba55c, 0xc27c0e, 0xc03537, 0xb83b82, 0x3f87b8}[
        Math.floorMod(name.toLowerCase(Locale.ROOT).hashCode(), 6)];
  }

  void head(String name, int x, int y, int d) {
    int slot = opts.heads ? Icons.head(name) : -1;
    if (slot >= 0) {
      Icons.drawHead(g, slot, x, y, d);
      return;
    }
    fill(x, y, d, d, nickColor(name));
    String s = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
    int k = Math.max(1, d / 16);
    big(s, x + (d - width(s) * k + k) / 2, y + (d - 7 * k) / 2, k, WHITE);
  }

  static int statusColor(String name) {
    return switch (Presence.state(name)) {
      case HERE -> GREEN;
      case ELSEWHERE -> YELLOW;
      default -> OFF;
    };
  }

  /** Square mark: filled green (here), notched yellow (other server), hollow grey (offline). */
  void status(String name, int x, int y, int d, int bg) {
    if (opts.dnd && name.equalsIgnoreCase(self())) {
      fill(x, y, d, d, RED);
      fill(x + 1, y + d / 2 - 1, d - 2, 2, bg);
      return;
    }
    int c = statusColor(name);
    fill(x, y, d, d, c);
    if (c == OFF) fill(x + d / 3, y + d / 3, d - d / 3 * 2, d - d / 3 * 2, bg);
    if (c == YELLOW) fill(x, y, d / 2, d / 2, bg);
  }

  void avatar(String name, int x, int y, int d, int bg) {
    head(name, x, y, d);
    int s = d >= 48 ? 10 : 6, ring = d >= 48 ? 2 : 1;
    int sx = x + d - s + ring + (d >= 48 ? 0 : 1), sy = y + d - s + ring + (d >= 48 ? 0 : 1);
    fill(sx - ring, sy - ring, s + ring * 2, s + ring * 2, bg);
    status(name, sx, sy, s, bg);
  }

  /** Red counter; returns its width. */
  int badge(int right, int y, int count) {
    String s = count > 99 ? "99+" : "" + count;
    int w = Math.max(11, width(s) + 5);
    fill(right - w, y, w, 11, RED);
    text(s, right - w + (w - width(s) + 1) / 2, y + 2, WHITE);
    return w;
  }

  // ---------------- text fields ----------------

  static boolean blink() {
    return System.currentTimeMillis() / 530 % 2 == 0;
  }

  /** The single-line field being drawn last frame, for mouse selection. */
  record Line(EditBox box, int x, int shift) {
    int at(double mouse) {
      return font().getSplitter().plainIndexAtWidth(
          box.getValue(), Math.max(0, (int) Math.round(mouse - x + shift + 1)), Style.EMPTY);
    }
  }

  Line dragging;

  /** Draws an EditBox: the widget keeps the text and handles keys, the look is ours. */
  void input(EditBox f, int x, int y, int w, int h, String hint, Runnable focus) {
    boolean on = f.isFocused();
    fill(x, y, w, h, field);
    frame(x, y, w, h, on ? ACCENT : line);
    String v = f.getValue();
    int cur = Math.min(f.getCursorPosition(), v.length());
    int hl = Math.min(((ban.chat.mixin.EditBoxAccess) f).banChat$highlight(), v.length());
    int tx = x + 6, inner = w - 12, ty = y + (h - 7) / 2;
    int shift = Math.max(0, width(v.substring(0, cur)) - inner + 2);
    int[] outer = clip;
    clip(x + 3, y, w - 6, h);
    if (v.isEmpty()) text(cut(hint, inner, false), tx, ty, faint);
    if (on && hl != cur) {
      int a = width(v.substring(0, Math.min(hl, cur))), b = width(v.substring(0, Math.max(hl, cur)));
      fill(tx - shift + a, ty - 2, b - a, 11, SELECTION);
    }
    text(v, tx - shift, ty, text);
    if (on && blink()) fill(tx - shift + width(v.substring(0, cur)), ty - 2, 1, 11, strong);
    unclip();
    clip = outer;
    var line = new Line(f, tx, shift);
    if (hit(x, y, w, h, () -> {
      focus.run();
      f.moveCursorTo(line.at(mx), false);
      dragging = line;
    })) g.requestCursor(CursorTypes.IBEAM);
  }

  // ---------------- scrolling ----------------

  /** Smooth scroll position; 0 is the start of the list. */
  static final class Scroll {
    double target, pos;
    int max;
    private boolean held;
    private double grab;

    int at() {
      return (int) Math.round(pos);
    }

    void wheel(double by) {
      target = Math.clamp(target + by, 0, max);
    }

    void reset() {
      target = pos = 0;
    }

    void update(int limit, float dt) {
      max = Math.max(0, limit);
      target = Math.clamp(target, 0, max);
      pos += (target - pos) * (1 - Math.exp(-dt * 22));
      if (Math.abs(target - pos) < .5) pos = target;
      pos = Math.clamp(pos, 0, max);
    }
  }

  private Scroll held;

  /** Scroll bar for a list {@code view} tall; {@code fromEnd}: 0 means the bottom. */
  void bar(Scroll s, int x, int y, int view, boolean fromEnd) {
    if (s.max <= 0 || view < 20) return;
    int h = Math.max(14, (int) ((long) view * view / (view + s.max)));
    double part = s.pos / s.max;
    int ty = y + (int) Math.round((view - h) * (fromEnd ? 1 - part : part));
    boolean over = hit(x - 1, y, 5, view, () -> {
      held = s;
      s.held = true;
      s.grab = my >= ty && my < ty + h ? my - ty : h / 2.0;
    });
    if (held == s && s.held && view > h) {
      double p = Math.clamp((my - s.grab - y) / (view - h), 0, 1);
      s.target = s.pos = s.max * (fromEnd ? 1 - p : p);
    }
    fill(x, ty, 3, h, over || held == s ? muted : selected);
  }

  void release() {
    if (held != null) held.held = false;
    held = null;
    dragging = null;
  }
}
