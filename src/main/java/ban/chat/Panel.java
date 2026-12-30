package ban.chat;

import static ban.chat.BanChat.*;
import static com.mojang.blaze3d.platform.InputConstants.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Full-screen window drawn with {@link Ui}. Vanilla text fields only keep text and handle keys. */
abstract class Panel extends Screen {
  final Ui ui = new Ui();
  /** Set by the client test to {total ns, frames} to measure drawing. */
  static long[] cost;

  Panel() {
    super(Component.literal("Ban Chat"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  /** An off-screen text field; {@link Ui#input} draws it. */
  EditBox box(String label, String value, int limit) {
    EditBox f = addWidget(new EditBox(font, -4000, -4000, 200, 12, Component.literal(label)));
    f.setBordered(false);
    f.setMaxLength(limit);
    f.setValue(value);
    return f;
  }

  abstract void paint();

  @Override
  public void extractBackground(GuiGraphicsExtractor gg, int x, int y, float d) {}

  @Override
  public void extractRenderState(GuiGraphicsExtractor gg, int x, int y, float d) {
    var mouse = minecraft.mouseHandler;
    var window = minecraft.getWindow();
    long start = System.nanoTime();
    ui.begin(gg, mouse.getScaledXPos(window), mouse.getScaledYPos(window));
    try {
      paint();
      toast();
      ui.tooltip();
    } finally {
      ui.end();
    }
    if (cost != null) {
      cost[0] += System.nanoTime() - start;
      cost[1]++;
    }
  }

  private void toast() {
    boolean failed = !Store.error.isEmpty();
    if (!failed && System.currentTimeMillis() >= until) return;
    String s = failed ? Store.error : noticeFrom.isEmpty() ? notice : noticeFrom + ": " + notice;
    ui.g.nextStratum();
    s = Ui.cut(s, Math.min(320, ui.W - 40), false);
    int w = Ui.width(s) + 20, x = (ui.W - w) / 2, y = 34;
    ui.box(x, y, w, 19);
    ui.fill(x, y, 2, 19, failed ? Ui.RED : Ui.ACCENT);
    ui.text(s, x + 10, y + 6, Ui.strong);
  }

  @Override
  public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
    ui.mx = ui.toUnits(e.x());
    ui.my = ui.toUnits(e.y());
    if (e.button() != MOUSE_BUTTON_LEFT && e.button() != MOUSE_BUTTON_RIGHT) return false;
    return ui.click(ui.mx, ui.my, e.button() == MOUSE_BUTTON_RIGHT);
  }

  @Override
  public boolean mouseReleased(MouseButtonEvent e) {
    ui.release();
    return true;
  }

  @Override
  public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
    ui.mx = ui.toUnits(e.x());
    if (ui.dragging != null) ui.dragging.box().moveCursorTo(ui.dragging.at(ui.mx), true);
    return true;
  }
}
