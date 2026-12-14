package ban.chat;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

final class Wallpaper {
    private static final int COLUMN_WIDTH = 52;
    private static final int ROW_HEIGHT = 48;
    private static final int COLUMNS = 14;
    private static final int ROWS = 14;
    private static final int TILE_WIDTH = COLUMNS * COLUMN_WIDTH;
    private static final int TILE_HEIGHT = ROWS * ROW_HEIGHT;
    private static final int SYMBOL_MARGIN = 21;

    private static final List<Consumer<Graphics2D>> DOODLES = List.of(
        Wallpaper::kite, Wallpaper::mountains, Wallpaper::cat, Wallpaper::teapot,
        Wallpaper::snail, Wallpaper::sailboat, Wallpaper::bulb, Wallpaper::headphones,
        Wallpaper::leaf, Wallpaper::camera, Wallpaper::pear, Wallpaper::paperPlane,
        Wallpaper::jellyfish, Wallpaper::flower, Wallpaper::bicycle, Wallpaper::planet,
        Wallpaper::umbrella, Wallpaper::fish, Wallpaper::gift, Wallpaper::mushroom,
        Wallpaper::heart, Wallpaper::cups, Wallpaper::balloon, Wallpaper::cloud,
        Wallpaper::pencil, Wallpaper::iceCream, Wallpaper::bird, Wallpaper::telescope,
        Wallpaper::star, Wallpaper::whale, Wallpaper::rainbow, Wallpaper::anchor
    );

    private static final BufferedImage GRADIENT = makeGradient();
    private static BufferedImage pattern;
    private static double patternZoom;

    private Wallpaper() {}

    static void draw(Graphics2D g, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;

        Graphics2D canvas = (Graphics2D) g.create();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            canvas.drawImage(GRADIENT, x, y, w, h, null);
            double zoom = Math.abs(g.getTransform().getScaleX());
            if (pattern == null || patternZoom != zoom) {
                pattern = makePattern(zoom);
                patternZoom = zoom;
            }
            canvas.setPaint(new TexturePaint(pattern, new Rectangle(x, y, TILE_WIDTH, TILE_HEIGHT)));
            canvas.fillRect(x, y, w, h);
        } finally {
            canvas.dispose();
        }
    }

    private record Tint(double x, double y, int red, int green, int blue) {}

    private static BufferedImage makeGradient() {
        List<Tint> tints = List.of(
            new Tint(0.03, 0.06, 14, 24, 36),
            new Tint(0.89, 0.11, 18, 31, 45),
            new Tint(0.50, 0.53, 13, 23, 35),
            new Tint(0.04, 0.93, 13, 26, 38),
            new Tint(0.96, 0.95, 17, 27, 44)
        );
        int size = 64;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double red = 0;
                double green = 0;
                double blue = 0;
                double weightSum = 0;
                for (Tint tint : tints) {
                    double dx = tint.x - x / (double) (size - 1);
                    double dy = tint.y - y / (double) (size - 1);
                    double weight = Math.exp(-7 * (dx * dx + dy * dy));
                    red += tint.red * weight;
                    green += tint.green * weight;
                    blue += tint.blue * weight;
                    weightSum += weight;
                }
                int r = (int) Math.round(red / weightSum);
                int g = (int) Math.round(green / weightSum);
                int b = (int) Math.round(blue / weightSum);
                image.setRGB(x, y, (r << 16) | (g << 8) | b);
            }
        }
        return image;
    }

    private static BufferedImage makePattern(double zoom) {
        BufferedImage image = new BufferedImage((int) Math.round(TILE_WIDTH * zoom),
            (int) Math.round(TILE_HEIGHT * zoom), BufferedImage.TYPE_INT_ARGB);
        Graphics2D tile = image.createGraphics();
        try {
            tile.scale(zoom, zoom);
            tile.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            tile.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            tile.setStroke(new BasicStroke(1.05f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Random random = new Random(4102L);
            List<Consumer<Graphics2D>> order = new ArrayList<>(DOODLES);

            int index = 0;
            for (int row = 0; row < ROWS; row++) {
                int stagger = (row % 2 == 0 ? 0 : 16) + random.nextInt(9) - 4;
                for (int column = 0; column < COLUMNS; column++) {
                    double x = column * COLUMN_WIDTH + 22 + stagger + random.nextInt(23) - 11;
                    double y = row * ROW_HEIGHT + 23 + random.nextInt(23) - 11;
                    double angle = (random.nextDouble() - .5) * 1.06;
                    double scale = .59 + random.nextDouble() * .45;
                    Color stroke = new Color(116, 154, 186, 19 + random.nextInt(9));
                    if (index == 0) Collections.shuffle(order, random);
                    Consumer<Graphics2D> symbol = order.get(index);
                    index = (index + 1) % order.size();

                    paintWrappedSymbol(tile, symbol, x, y, angle, scale, stroke);

                    double dotX = column * COLUMN_WIDTH + (row % 2 == 0 ? 9 : 26) + random.nextInt(12);
                    double dotY = row * ROW_HEIGHT + 3 + random.nextInt(6);
                    tile.setColor(new Color(116, 154, 186, 14 + random.nextInt(8)));
                    decoration(tile, dotX, dotY, random.nextInt(4));
                }
            }
        } finally {
            tile.dispose();
        }
        return image;
    }

    private static void paintWrappedSymbol(Graphics2D tile, Consumer<Graphics2D> symbol,
                                           double x, double y, double angle, double scale, Color stroke) {
        paintSymbol(tile, symbol, x, y, angle, scale, stroke);
        int offsetX = wrapOffset(x, TILE_WIDTH);
        int offsetY = wrapOffset(y, TILE_HEIGHT);
        if (offsetX != 0) paintSymbol(tile, symbol, x + offsetX, y, angle, scale, stroke);
        if (offsetY != 0) paintSymbol(tile, symbol, x, y + offsetY, angle, scale, stroke);
        if (offsetX != 0 && offsetY != 0) {
            paintSymbol(tile, symbol, x + offsetX, y + offsetY, angle, scale, stroke);
        }
    }

    private static int wrapOffset(double position, int size) {
        if (position < SYMBOL_MARGIN) return size;
        if (position > size - SYMBOL_MARGIN) return -size;
        return 0;
    }

    private static void paintSymbol(Graphics2D tile, Consumer<Graphics2D> symbol,
                                    double x, double y, double angle, double scale, Color stroke) {
        Graphics2D g = (Graphics2D) tile.create();
        try {
            g.translate(x, y);
            g.rotate(angle);
            g.scale(scale, scale);
            g.setColor(stroke);
            symbol.accept(g);
        } finally {
            g.dispose();
        }
    }

    private static void decoration(Graphics2D g, double x, double y, int kind) {
        switch (kind) {
            case 0 -> oval(g, x, y, 2.7, 2.7);
            case 1 -> {
                line(g, x - 2, y, x + 2, y);
                line(g, x, y - 2, x, y + 2);
            }
            case 2 -> {
                line(g, x - 2, y + 1, x, y - 1);
                line(g, x + 1, y + 2, x + 3, y);
            }
            case 3 -> {
                dot(g, x - 2, y);
                dot(g, x + 2, y + 2);
            }
        }
    }

    private static void kite(Graphics2D g) {
        line(g, -13, -3, 1, -16, 12, -3, 0, 8, -13, -3, 12, -3);
        line(g, 1, -16, 0, 8);
        curve(g, 0, 8, -6, 13, 8, 11, 3, 17);
        line(g, 1, 11, -4, 12, -2, 15);
    }

    private static void mountains(Graphics2D g) {
        line(g, -16, 10, -4, -9, 2, 0, 7, -6, 16, 10, -16, 10);
        line(g, -8, -2, -5, 0, -2, -3, 0, -3);
        oval(g, 3, -13, 5, 5);
    }

    private static void cat(Graphics2D g) {
        Path2D path = new Path2D.Double();
        path.moveTo(-11, 0);
        path.lineTo(-11, -11);
        path.lineTo(-4, -7);
        path.quadTo(0, -8, 4, -7);
        path.lineTo(11, -11);
        path.lineTo(11, 0);
        path.curveTo(14, 12, -14, 12, -11, 0);
        g.draw(path);
        dot(g, -4, 0);
        dot(g, 4, 0);
        line(g, -2, 3, 0, 4, 2, 3);
        line(g, -10, 3, -15, 2);
        line(g, 10, 3, 15, 2);
    }

    private static void teapot(Graphics2D g) {
        Path2D path = new Path2D.Double();
        path.moveTo(-10, -4);
        path.curveTo(-15, 3, -10, 10, 0, 10);
        path.curveTo(11, 10, 13, 4, 10, -4);
        path.closePath();
        g.draw(path);
        line(g, -11, -4, -12, -7, 11, -7, 11, -4);
        arc(g, 1, -8, 4, 3, 0, 180);
        curve(g, 11, -2, 17, -5, 18, 6, 11, 5);
        line(g, -11, 3, -16, -3, -16, -6, -12, -5);
    }

    private static void snail(Graphics2D g) {
        oval(g, 1, -2, 18, 18);
        curve(g, 5, -3, 8, -9, -6, -9, -4, -1);
        curve(g, -4, -1, -3, 5, 7, 4, 5, -3);
        curve(g, -8, 3, -9, -5, -14, -5, -14, 5);
        curve(g, -14, 5, -17, 12, 11, 13, 14, 8);
        line(g, -12, -2, -14, -9);
        line(g, -11, -2, -9, -7);
        dot(g, -13, 1);
    }

    private static void sailboat(Graphics2D g) {
        line(g, -14, 6, 14, 6, 9, 11, -9, 11, -14, 6);
        line(g, -1, -13, -1, 6);
        line(g, -3, -10, -12, 3, -3, 3);
        line(g, 1, -8, 10, 3, 1, 3);
        curve(g, -13, 14, -9, 11, -6, 17, -2, 14);
        curve(g, 2, 14, 6, 11, 9, 17, 13, 14);
    }

    private static void bulb(Graphics2D g) {
        Path2D path = new Path2D.Double();
        path.moveTo(-4, 8);
        path.curveTo(-4, 4, -9, 2, -9, -4);
        path.curveTo(-9, -15, 9, -15, 9, -4);
        path.curveTo(9, 2, 4, 4, 4, 8);
        path.closePath();
        g.draw(path);
        line(g, -4, 10, 4, 10);
        line(g, -3, 12, 3, 12);
        line(g, -2, 7, -3, 0, 0, 2, 3, 0, 2, 7);
        line(g, -12, -9, -15, -10);
        line(g, 12, -9, 15, -10);
    }

    private static void headphones(Graphics2D g) {
        arc(g, 0, 0, 24, 26, 0, 180);
        arc(g, 0, 0, 19, 21, 0, 180);
        oval(g, -10, 4, 7, 12);
        oval(g, 10, 4, 7, 12);
        curve(g, 10, 10, 8, 13, 5, 14, 2, 14);
    }

    private static void leaf(Graphics2D g) {
        curve(g, -10, 8, -17, -2, -4, -10, 13, -12);
        curve(g, 13, -12, 13, 5, -1, 14, -10, 8);
        line(g, -14, 12, 8, -7);
        line(g, -6, 5, -6, -2);
        line(g, 1, -1, 7, 0);
    }

    private static void camera(Graphics2D g) {
        line(g, -13, -5, -6, -5, -3, -9, 5, -9, 8, -5, 13, -5,
            13, 10, -13, 10, -13, -5);
        oval(g, 1, 2, 11, 11);
        oval(g, 1, 2, 6, 6);
        dot(g, 10, -2);
    }

    private static void pear(Graphics2D g) {
        Path2D path = new Path2D.Double();
        path.moveTo(0, -9);
        path.curveTo(-7, -9, -4, -3, -8, 1);
        path.curveTo(-21, 18, 21, 18, 8, 1);
        path.curveTo(4, -3, 7, -9, 0, -9);
        g.draw(path);
        curve(g, 0, -9, 0, -12, 1, -15, 3, -16);
        curve(g, 2, -13, 6, -16, 11, -14, 11, -14);
        curve(g, 11, -14, 9, -9, 4, -10, 2, -13);
        curve(g, -7, 4, -10, 8, -6, 11, -3, 11);
    }

    private static void paperPlane(Graphics2D g) {
        line(g, -15, -3, 15, -12, 8, 13, -15, -3);
        line(g, -5, 4, -5, 12, 0, 8);
        line(g, -5, 12, -1, 3, 15, -12, -5, 4);
    }

    private static void jellyfish(Graphics2D g) {
        arc(g, 0, 0, 25, 22, 0, 180);
        curve(g, -12.5, 0, -10, 5, -8, -4, -4, 0);
        curve(g, -4, 0, -1, 5, 2, -4, 5, 0);
        curve(g, 5, 0, 9, 5, 10, -4, 12.5, 0);
        curve(g, -8, 3, -5, 5, -12, 9, -8, 12);
        curve(g, 0, 3, 4, 7, -4, 10, 0, 15);
        curve(g, 7, 3, 10, 5, 5, 8, 8, 12);
        dot(g, -4, -4);
        dot(g, 4, -4);
    }

    private static void flower(Graphics2D g) {
        oval(g, 0, -3, 5, 5);
        oval(g, 0, -11, 6, 10);
        oval(g, 0, 5, 6, 10);
        oval(g, -8, -3, 10, 6);
        oval(g, 8, -3, 10, 6);
        curve(g, 1, 11, 3, 14, 4, 15, 8, 16);
    }

    private static void bicycle(Graphics2D g) {
        oval(g, -10, 5, 12, 12);
        oval(g, 10, 5, 12, 12);
        line(g, -10, 5, -5, -4, 5, -4, 0, 5, -10, 5);
        line(g, -6, -7, 0, 5);
        line(g, -8, -7, -3, -7);
        line(g, 10, 5, 5, -9, 10, -9);
    }

    private static void planet(Graphics2D g) {
        oval(g, 0, 0, 20, 20);
        curve(g, -9, -5, -28, 4, -7, 12, 11, -4);
        curve(g, 11, -4, 19, -11, 13, -12, 8, -8);
        arc(g, -1, -1, 12, 12, 98, 63);
        dot(g, 13, 8);
        dot(g, -12, -11);
    }

    private static void umbrella(Graphics2D g) {
        arc(g, 0, -2, 29, 23, 0, 180);
        line(g, -14.5, -2, 14.5, -2);
        curve(g, -6, -2, -7, -8, -3, -13, 0, -13.5);
        curve(g, 6, -2, 7, -8, 3, -13, 0, -13.5);
        line(g, 0, -2, 0, 10);
        arc(g, 4, 10, 8, 8, 180, 180);
        line(g, 0, -14, 0, -17);
    }

    private static void fish(Graphics2D g) {
        curve(g, -15, 0, -8, -10, 1, -10, 8, 0);
        curve(g, -15, 0, -8, 10, 1, 10, 8, 0);
        line(g, 8, 0, 15, -5, 15, 5, 8, 0);
        curve(g, -7, -5, -4, -2, -4, 2, -7, 5);
        dot(g, -10, -1);
    }

    private static void gift(Graphics2D g) {
        line(g, -11, -2, -11, 12, 11, 12, 11, -2);
        line(g, -13, -2, -13, -7, 13, -7, 13, -2, -13, -2);
        line(g, 0, -7, 0, 12);
        curve(g, 0, -7, -11, -8, -10, -17, -4, -13);
        curve(g, -4, -13, -2, -12, -1, -9, 0, -7);
        curve(g, 0, -7, 11, -8, 10, -17, 4, -13);
        curve(g, 4, -13, 2, -12, 1, -9, 0, -7);
    }

    private static void mushroom(Graphics2D g) {
        arc(g, 0, 1, 26, 25, 0, 180);
        line(g, -13, 1, 13, 1);
        curve(g, -4, 1, -4, 8, -10, 13, -1, 13);
        curve(g, -1, 13, 8, 14, 5, 8, 4, 1);
        oval(g, -4, -5, 4, 4);
        oval(g, 4, -7, 3, 3);
        dot(g, 8, -3);
    }

    private static void heart(Graphics2D g) {
        Path2D path = new Path2D.Double();
        path.moveTo(0, 11);
        path.curveTo(-21, -3, -11, -17, 0, -7);
        path.curveTo(11, -17, 21, -3, 0, 11);
        g.draw(path);
        line(g, -6, -2, -3, -2, -1, -5, 2, 3, 4, -2, 7, -2);
    }

    private static void cups(Graphics2D g) {
        line(g, -11, -5, 7, -5, 5, 9, -9, 9, -11, -5);
        curve(g, 7, -3, 17, -6, 13, 7, 6, 4);
        line(g, -14, 12, 9, 12);
        curve(g, -6, -8, -9, -11, -3, -11, -6, -15);
        curve(g, 1, -8, -2, -11, 4, -11, 1, -15);
    }

    private static void balloon(Graphics2D g) {
        oval(g, 0, -5, 18, 21);
        arc(g, 0, -5, 12, 15, 110, 70);
        line(g, 0, 5.5, -2, 8, 2, 8, 0, 5.5);
        curve(g, 0, 8, -4, 12, 7, 10, 2, 17);
    }

    private static void cloud(Graphics2D g) {
        Path2D path = new Path2D.Double();
        path.moveTo(-10, 6);
        path.curveTo(-20, 6, -17, -5, -10, -4);
        path.curveTo(-10, -12, 4, -13, 6, -4);
        path.curveTo(16, -8, 19, 6, 10, 6);
        path.closePath();
        g.draw(path);
        line(g, -8, 9, -10, 12);
        line(g, 0, 9, -2, 12);
        line(g, 8, 9, 6, 12);
    }

    private static void pencil(Graphics2D g) {
        line(g, -13, 13, -11, 5, 7, -13, 13, -7, -5, 11, -13, 13);
        line(g, -11, 5, -5, 11);
        line(g, 4, -10, 10, -4);
        line(g, -8, 8, 7, -7);
    }

    private static void iceCream(Graphics2D g) {
        line(g, -8, 1, 0, 15, 8, 1);
        curve(g, -8, 1, -16, -1, -9, -9, -6, -8);
        curve(g, -6, -8, -5, -17, 8, -15, 8, -7);
        curve(g, 8, -7, 16, -4, 13, 3, 8, 1);
        curve(g, -8, 1, -3, 3, 4, 4, 8, 1);
        line(g, -4, 7, 4, 5);
        line(g, -1, 11, 2, 10);
    }

    private static void bird(Graphics2D g) {
        Path2D path = new Path2D.Double();
        path.moveTo(-15, 3);
        path.lineTo(-9, 3);
        path.curveTo(-3, 0, -6, -9, 2, -9);
        path.curveTo(9, -9, 11, -4, 9, 2);
        path.curveTo(7, 11, -6, 13, -15, 3);
        g.draw(path);
        line(g, 9, -5, 15, -2, 9, 0);
        curve(g, 2, 2, -1, 6, -5, 7, -7, 5);
        dot(g, 5, -4);
    }

    private static void telescope(Graphics2D g) {
        line(g, -13, 0, 9, -10, 13, -3, -10, 6, -13, 0);
        line(g, -13, 0, -16, 2, -13, 8, -10, 6);
        line(g, 6, -9, 10, -2);
        line(g, 0, 3, 0, 13);
        line(g, -1, 4, -6, 13);
        line(g, 1, 4, 7, 13);
    }

    private static void star(Graphics2D g) {
        line(g, 0, -12, 3.5, -4, 12, -3, 6, 3, 7, 11,
            0, 7, -7, 11, -6, 3, -12, -3, -3.5, -4, 0, -12);
        dot(g, -2, 1);
        dot(g, 2, 1);
        arc(g, 0, 3, 4, 3, 190, 160);
    }

    private static void whale(Graphics2D g) {
        Path2D path = new Path2D.Double();
        path.moveTo(-14, 3);
        path.curveTo(-14, -7, -4, -10, 2, -3);
        path.curveTo(5, 0, 8, 0, 9, -2);
        path.quadTo(7, -7, 10, -8);
        path.lineTo(11, -4);
        path.lineTo(16, -6);
        path.quadTo(17, -1, 12, 1);
        path.curveTo(6, 14, -14, 11, -14, 3);
        g.draw(path);
        dot(g, -9, 0);
        arc(g, -9, 2, 6, 4, 210, 120);
        curve(g, -7, -9, -8, -13, -11, -13, -12, -12);
        curve(g, -6, -9, -5, -13, -2, -13, -1, -12);
    }

    private static void rainbow(Graphics2D g) {
        arc(g, 0, 7, 28, 32, 0, 180);
        arc(g, 0, 7, 21, 25, 0, 180);
        arc(g, 0, 7, 14, 18, 0, 180);
        line(g, -14, 7, -7, 7);
        line(g, 7, 7, 14, 7);
        dot(g, -14, -5);
        dot(g, 14, -5);
    }

    private static void anchor(Graphics2D g) {
        oval(g, 0, -10, 6, 6);
        line(g, 0, -7, 0, 12);
        line(g, -6, -3, 6, -3);
        arc(g, 0, 3, 22, 18, 180, 180);
        line(g, -12, 7, -11, 3, -7, 5);
        line(g, 12, 7, 11, 3, 7, 5);
    }

    private static void oval(Graphics2D g, double x, double y, double w, double h) {
        g.draw(new Ellipse2D.Double(x - w / 2, y - h / 2, w, h));
    }

    private static void arc(Graphics2D g, double x, double y, double w, double h,
                            double start, double extent) {
        g.draw(new Arc2D.Double(x - w / 2, y - h / 2, w, h, start, extent, Arc2D.OPEN));
    }

    private static void dot(Graphics2D g, double x, double y) {
        g.fill(new Ellipse2D.Double(x - .7, y - .7, 1.4, 1.4));
    }

    private static void line(Graphics2D g, double... points) {
        Path2D path = new Path2D.Double();
        path.moveTo(points[0], points[1]);
        for (int point = 2; point < points.length; point += 2) {
            path.lineTo(points[point], points[point + 1]);
        }
        g.draw(path);
    }

    private static void curve(Graphics2D g, double x, double y, double x1, double y1,
                              double x2, double y2, double endX, double endY) {
        Path2D path = new Path2D.Double();
        path.moveTo(x, y);
        path.curveTo(x1, y1, x2, y2, endX, endY);
        g.draw(path);
    }
}
