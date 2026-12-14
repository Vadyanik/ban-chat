package ban.chat;

import static ban.chat.BanChat.*;
import static com.mojang.blaze3d.platform.InputConstants.*;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

abstract class Panel extends Screen {
  static final int PAPER = 0xff0e1621,
      SIDE = 0xff17212b,
      TILE = 0xff243140,
      HOVER = 0xff202b36,
      FG = 0xfff5f5f5,
      MUTED = 0xff8b9eaf,
      INK = 0xff242f3d;
  int accent, tint, mx, my, l, r, top, b;
  String hint;
  GuiGraphicsExtractor g;

  record Hit(int x, int y, int w, int h, Runnable left, Runnable right) {
    boolean has(double a, double b) {
      return x <= a && a < x + w && y <= b && b < y + h;
    }
  }

  final List<Hit> hits = new ArrayList<>();

  Panel() {
    super(Component.literal("Ban Chat"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  protected void init() {
    int w = Math.min(width - 12, 650), h = Math.min(height - 12, 396);
    l = (width - w) / 2;
    r = l + w;
    top = (height - h) / 2;
    b = top + h;
  }

  EditBox box(int x, int y, int w, String label, String value, int limit) {
    EditBox f =
        addRenderableWidget(new EditBox(font, x + 5, y + 5, w - 10, 12, Component.literal(label)));
    f.setBordered(false);
    f.setTextShadow(false);
    f.setTextColor(FG);
    f.setMaxLength(limit);
    f.setValue(value);
    f.setHint(ui(Component.literal(label).withColor(0x98a9bc)));
    f.moveCursorToStart(false);
    return f;
  }

  void rect(int x, int y, int w, int h, int c) {
    g.fill(x, y, x + w, y + h, c);
  }

  void tile(int x, int y, int w, int h, int c) {
    rounded(x, y, w, h, 4, c);
  }

  void rounded(int x, int y, int w, int h, int radius, int color) {
    int d = Math.min(radius, Math.min(w, h) / 2);
    if (h > 2 * d) rect(x, y + d, w, h - 2 * d, color);
    for (int i = 0; i < d; i++) {
      int inset = (int) Math.round(d - Math.sqrt(d * d - Math.pow(d - i - .5, 2)));
      rect(x + inset, y + i, w - 2 * inset, 1, color);
      rect(x + inset, y + h - i - 1, w - 2 * inset, 1, color);
    }
  }

  static final FontDescription UI =
      new FontDescription.Resource(Identifier.fromNamespaceAndPath("banchat", "ui"));

  Component ui(Component c) {
    return c.copy().withStyle(style -> style.withFont(UI));
  }

  int measure(String s) {
    return font.width(ui(Component.literal(s)));
  }

  void text(String s, int x, int y, int c) {
    g.text(font, ui(Component.literal(s)), x, y, c, false);
  }

  String trim(String s, int w) {
    return measure(s) <= w
        ? s
        : font.substrByWidth(ui(Component.literal(s)), Math.max(0, w - 9)).getString() + "…";
  }

  void center(String s, int x, int y, int color) {
    text(s, x - measure(s) / 2, y, color);
  }

  boolean hit(int x, int y, int w, int h, String tip, Runnable a, Runnable alt) {
    Hit h1 = new Hit(x, y, w, h, a, alt);
    hits.add(h1);
    if (h1.has(mx, my)) {
      hint = tip;
      return true;
    }
    return false;
  }

  void button(int x, int y, int w, String label, String tip, boolean on, Runnable a) {
    boolean over = hit(x, y, w, 18, tip, a, null);
    tile(x, y, w, 18, over ? 0xffacd9ff : on ? accent : TILE);
    center(trim(label, w - 4), x + w / 2, y + 5, on || over ? INK : FG);
  }

  @Override
  public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
    for (Hit h : hits.reversed())
      if (h.has(e.x(), e.y())) {
        Runnable action =
            e.button() == MOUSE_BUTTON_LEFT
                ? h.left
                : e.button() == MOUSE_BUTTON_RIGHT ? h.right : null;
        if (action != null) {
          action.run();
          return true;
        }
      }
    return super.mouseClicked(e, twice);
  }

  abstract void paint();

  /** Screens drawn entirely on a {@link Canvas}: text widgets stay functional but invisible. */
  boolean custom() {
    return false;
  }

  @Override
  public void extractBackground(GuiGraphicsExtractor gg, int x, int y, float d) {}

  @Override
  public void extractRenderState(GuiGraphicsExtractor gg, int x, int y, float d) {
    g = gg;
    mx = x;
    my = y;
    hits.clear();
    hint = "";
    if (custom()) {
      paint();
      List<net.minecraft.client.gui.components.AbstractWidget> hidden = new ArrayList<>();
      for (var widget : children())
        if ((widget instanceof EditBox
                || widget instanceof net.minecraft.client.gui.components.MultiLineEditBox)
            && widget instanceof net.minecraft.client.gui.components.AbstractWidget w
            && w.visible) {
          w.visible = false;
          hidden.add(w);
        }
      super.extractRenderState(gg, x, y, d);
      hidden.forEach(w -> w.visible = true);
      return;
    }
    accent =
        switch (opts.style) {
          case 1 -> 0xff8795ff;
          case 2 -> 0xffffbe80;
          default -> 0xff64b5ef;
        };
    tint =
        switch (opts.style) {
          case 1 -> 0xff5865f2;
          case 2 -> 0xff5e4035;
          default -> 0xff2b5278;
        };
    rect(0, 0, width, height, 0xa0050a12);
    tile(l - 1, top - 1, r - l + 2, b - top + 2, 0xff415064);
    rect(l, top, r - l, b - top, opts.style == 1 ? 0xff313338 : PAPER);
    paint();
    for (var widget : children())
      if (widget instanceof EditBox f && f.visible) {
        rounded(f.getX() - 5, f.getY() - 5, f.getWidth() + 10, 18, 8, INK);
        if (f.isFocused()) rect(f.getX(), f.getY() + 12, f.getWidth(), 1, accent);
      }
    super.extractRenderState(gg, x, y, d);
    String msg =
        Store.error.isEmpty() ? System.currentTimeMillis() < until ? notice : "" : Store.error;
    if (!hint.isEmpty() || !msg.isEmpty()) {
      g.nextStratum();
      String s = trim(!msg.isEmpty() ? msg : hint, width - 18);
      int w = measure(s) + 10,
          xx = Math.clamp(mx - w / 2, 2, width - w - 2),
          yy = my < 32 ? my + 14 : my - 22;
      tile(xx, yy, w, 16, 0xff050d18);
      text(s, xx + 5, yy + 4, accent);
    }
  }
}
