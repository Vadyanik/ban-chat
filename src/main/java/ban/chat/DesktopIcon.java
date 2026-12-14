package ban.chat;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

final class DesktopIcon {
    private DesktopIcon() {
    }

    static void draw(Graphics2D g, String name, int cx, int cy, int size, int rgb) {
        if (size <= 0) {
            return;
        }
        Graphics2D icon = (Graphics2D) g.create();
        try {
            icon.translate(cx - size / 2.0, cy - size / 2.0);
            icon.scale(size / 24.0, size / 24.0);
            icon.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            icon.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            icon.setColor(new Color(rgb));
            icon.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

            switch (name) {
                case "menu" -> {
                    line(icon, 4, 6, 20, 6);
                    line(icon, 4, 12, 20, 12);
                    line(icon, 4, 18, 20, 18);
                }
                case "search" -> {
                    icon.draw(new Ellipse2D.Double(3.5, 3.5, 12.5, 12.5));
                    line(icon, 14.2, 14.2, 20.5, 20.5);
                }
                case "phone" -> phone(icon);
                case "dots" -> {
                    dot(icon, 12, 5, 1.65);
                    dot(icon, 12, 12, 1.65);
                    dot(icon, 12, 19, 1.65);
                }
                case "clip" -> clip(icon);
                case "smile" -> smile(icon);
                case "send" -> send(icon);
                case "pen" -> pen(icon);
                case "archive" -> {
                    icon.draw(new RoundRectangle2D.Double(3, 4, 18, 4.5, 2, 2));
                    icon.draw(polyline(5, 9, 5, 20, 19, 20, 19, 9));
                    line(icon, 10, 12.5, 14, 12.5);
                }
                case "back" -> {
                    line(icon, 4, 12, 20, 12);
                    icon.draw(polyline(11, 5, 4, 12, 11, 19));
                }
                case "plus" -> {
                    line(icon, 5, 12, 19, 12);
                    line(icon, 12, 5, 12, 19);
                }
                case "settings" -> settings(icon);
                case "friends" -> friends(icon);
                case "discord" -> discord(icon);
                case "pin" -> pin(icon);
                case "inbox" -> inbox(icon);
                case "mute" -> bell(icon, true);
                case "star" -> star(icon);
                case "check" -> icon.draw(polyline(4.5, 12, 9.5, 17, 19.5, 7));
                case "doublecheck" -> {
                    icon.draw(polyline(2, 12, 7, 17, 17, 7));
                    icon.draw(polyline(10.5, 15.8, 11.7, 17, 21.7, 7));
                }
                case "close" -> {
                    line(icon, 5, 5, 19, 19);
                    line(icon, 19, 5, 5, 19);
                }
                case "chat" -> chat(icon);
                case "down" -> icon.draw(polyline(5, 9, 12, 16, 19, 9));
                case "bell" -> bell(icon, false);
                case "user" -> user(icon);
                case "palette" -> {
                    icon.draw(new Path2D.Double(new java.awt.geom.Arc2D.Double(3, 3, 18, 18, 300, 300, java.awt.geom.Arc2D.OPEN)));
                    icon.draw(new Ellipse2D.Double(13, 13, 5, 5));
                    dot(icon, 8, 10, 1.5);
                    dot(icon, 12, 7, 1.5);
                    dot(icon, 16.5, 9, 1.5);
                }
                case "lock" -> {
                    icon.draw(new RoundRectangle2D.Double(5, 10.5, 14, 10, 3, 3));
                    icon.draw(new java.awt.geom.Arc2D.Double(8, 3.5, 8, 12, 0, 180, java.awt.geom.Arc2D.OPEN));
                    line(icon, 8, 9.5, 8, 10.5);
                    line(icon, 16, 9.5, 16, 10.5);
                    dot(icon, 12, 15.5, 1.4);
                }
                case "mic" -> {
                    icon.draw(new RoundRectangle2D.Double(9, 3, 6, 11, 6, 6));
                    icon.draw(new java.awt.geom.Arc2D.Double(5.5, 5, 13, 12, 180, 180, java.awt.geom.Arc2D.OPEN));
                    line(icon, 12, 17, 12, 21);
                    line(icon, 8.5, 21, 15.5, 21);
                }
                case "server" -> {
                    icon.draw(new RoundRectangle2D.Double(4, 4, 16, 7, 3, 3));
                    icon.draw(new RoundRectangle2D.Double(4, 13, 16, 7, 3, 3));
                    dot(icon, 8, 7.5, 1.2);
                    dot(icon, 8, 16.5, 1.2);
                }
                default -> { }
            }
        } finally {
            icon.dispose();
        }
    }

    private static void line(Graphics2D g, double x1, double y1, double x2, double y2) {
        g.draw(new Line2D.Double(x1, y1, x2, y2));
    }

    private static void dot(Graphics2D g, double x, double y, double radius) {
        g.fill(new Ellipse2D.Double(x - radius, y - radius, radius * 2, radius * 2));
    }

    private static Path2D.Double polyline(double... points) {
        var path = new Path2D.Double();
        path.moveTo(points[0], points[1]);
        for (int point = 2; point < points.length; point += 2) {
            path.lineTo(points[point], points[point + 1]);
        }
        return path;
    }

    private static void phone(Graphics2D g) {
        var path = new Path2D.Double();
        path.moveTo(7.5, 3.3);
        path.quadTo(6.4, 2.7, 5.4, 3.7);
        path.lineTo(3.7, 5.5);
        path.curveTo(1.2, 8, 5.1, 14, 7.7, 16.6);
        path.curveTo(10.5, 19.4, 16.1, 22.7, 18.6, 20.2);
        path.lineTo(20.3, 18.4);
        path.quadTo(21.2, 17.4, 20.6, 16.4);
        path.lineTo(17.4, 13.7);
        path.quadTo(16.5, 13, 15.7, 13.8);
        path.lineTo(14, 15.4);
        path.quadTo(10.5, 13.6, 8.6, 10);
        path.lineTo(10.2, 8.3);
        path.quadTo(11, 7.4, 10.3, 6.6);
        path.closePath();
        g.fill(path);
    }

    private static void clip(Graphics2D g) {
        var path = new Path2D.Double();
        path.moveTo(15.5, 8.5);
        path.lineTo(8.3, 15.7);
        path.curveTo(6.2, 17.8, 9.4, 21, 11.5, 18.9);
        path.lineTo(19.4, 11);
        path.curveTo(24.1, 6.3, 17.5, 0, 13.1, 4.3);
        path.lineTo(4.6, 12.8);
        path.curveTo(-0.6, 18, 7.3, 25.9, 12.5, 20.7);
        path.lineTo(19, 14.2);
        g.draw(path);
    }

    private static void smile(Graphics2D g) {
        g.draw(new Ellipse2D.Double(3, 3, 18, 18));
        dot(g, 8.5, 9.4, 1.15);
        dot(g, 15.5, 9.4, 1.15);
        var mouth = new Path2D.Double();
        mouth.moveTo(8.3, 13.5);
        mouth.curveTo(9.5, 16.4, 14.5, 16.4, 15.7, 13.5);
        g.draw(mouth);
    }

    private static void send(Graphics2D g) {
        var path = new Path2D.Double();
        path.moveTo(21.4, 3.5);
        path.quadTo(22.5, 3.1, 22.2, 4.5);
        path.lineTo(19.2, 20.4);
        path.quadTo(19, 21.5, 17.9, 20.9);
        path.lineTo(11.8, 16.6);
        path.lineTo(9.2, 19.1);
        path.quadTo(8.5, 19.7, 8.5, 18.7);
        path.lineTo(8.9, 14.6);
        path.lineTo(17.8, 6.9);
        path.lineTo(7.2, 13.5);
        path.lineTo(2.3, 12);
        path.quadTo(1, 11.5, 2.4, 10.9);
        path.closePath();
        g.fill(path);
    }

    private static void pen(Graphics2D g) {
        var body = polyline(3.2, 20.8, 4.4, 15.2, 14.8, 4.8, 19.2, 9.2, 8.8, 19.6);
        body.closePath();
        g.fill(body);

        var cap = polyline(15.9, 3.8, 17, 2.8);
        cap.quadTo(18.2, 1.6, 19.4, 2.8);
        cap.lineTo(21.2, 4.6);
        cap.quadTo(22.4, 5.8, 21.2, 7);
        cap.lineTo(20.2, 8.1);
        cap.closePath();
        g.fill(cap);
    }

    private static void settings(Graphics2D g) {
        var gear = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        gear.moveTo(10.2, 2.4);
        gear.lineTo(13.8, 2.4);
        gear.lineTo(14.4, 5);
        gear.lineTo(16, 5.9);
        gear.lineTo(18.6, 5.1);
        gear.lineTo(20.4, 8.2);
        gear.lineTo(18.5, 10.1);
        gear.lineTo(18.5, 13.9);
        gear.lineTo(20.4, 15.8);
        gear.lineTo(18.6, 18.9);
        gear.lineTo(16, 18.1);
        gear.lineTo(14.4, 19);
        gear.lineTo(13.8, 21.6);
        gear.lineTo(10.2, 21.6);
        gear.lineTo(9.6, 19);
        gear.lineTo(8, 18.1);
        gear.lineTo(5.4, 18.9);
        gear.lineTo(3.6, 15.8);
        gear.lineTo(5.5, 13.9);
        gear.lineTo(5.5, 10.1);
        gear.lineTo(3.6, 8.2);
        gear.lineTo(5.4, 5.1);
        gear.lineTo(8, 5.9);
        gear.lineTo(9.6, 5);
        gear.closePath();
        gear.append(new Ellipse2D.Double(8.7, 8.7, 6.6, 6.6), false);
        g.fill(gear);
    }

    private static void friends(Graphics2D g) {
        dot(g, 9, 7, 3.45);
        dot(g, 17.1, 8, 2.7);

        var front = new Path2D.Double();
        front.moveTo(2.5, 19.6);
        front.lineTo(2.5, 16.9);
        front.curveTo(2.5, 11, 15.5, 11, 15.5, 16.9);
        front.lineTo(15.5, 19.6);
        front.closePath();
        g.fill(front);

        var back = new Path2D.Double();
        back.moveTo(16.8, 19.6);
        back.lineTo(16.8, 16.9);
        back.quadTo(16.8, 14.7, 15, 12.9);
        back.curveTo(18.3, 12, 21.5, 13.8, 21.5, 16.4);
        back.lineTo(21.5, 19.6);
        back.closePath();
        g.fill(back);
    }

    private static void discord(Graphics2D g) {
        var mark = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        mark.moveTo(5.1, 6.1);
        mark.quadTo(7.2, 5, 9.4, 4.7);
        mark.lineTo(10, 6);
        mark.quadTo(12, 5.7, 14, 6);
        mark.lineTo(14.6, 4.7);
        mark.quadTo(16.8, 5, 18.9, 6.1);
        mark.quadTo(22.4, 11.4, 22.1, 16.6);
        mark.quadTo(20, 18.4, 16.9, 19.3);
        mark.lineTo(15.8, 17.6);
        mark.quadTo(17.2, 17, 18, 16.4);
        mark.quadTo(12, 19.2, 6, 16.4);
        mark.quadTo(6.8, 17, 8.2, 17.6);
        mark.lineTo(7.1, 19.3);
        mark.quadTo(4, 18.4, 1.9, 16.6);
        mark.quadTo(1.6, 11.4, 5.1, 6.1);
        mark.closePath();
        mark.append(new Ellipse2D.Double(6.9, 10.6, 3.5, 3.9), false);
        mark.append(new Ellipse2D.Double(13.6, 10.6, 3.5, 3.9), false);
        g.fill(mark);
    }

    private static void pin(Graphics2D g) {
        var shape = polyline(13, 3, 21, 11, 18.1, 11.5, 14.2, 15.4, 13.6, 18.1, 5.9, 10.4, 8.6, 9.8, 12.5, 5.9);
        shape.closePath();
        g.fill(shape);
        line(g, 9.5, 14.5, 3.6, 20.4);
    }

    private static void inbox(Graphics2D g) {
        var tray = polyline(3, 13, 6.2, 4.5, 17.8, 4.5, 21, 13, 21, 19.5, 3, 19.5);
        tray.closePath();
        g.draw(tray);
        g.draw(polyline(3, 13, 8.1, 13, 9.6, 16, 14.4, 16, 15.9, 13, 21, 13));
    }

    private static void star(Graphics2D g) {
        var shape = polyline(12, 2.5, 14.9, 8.6, 21.6, 9.5, 16.7, 14.2, 17.9, 20.9,
            12, 17.7, 6.1, 20.9, 7.3, 14.2, 2.4, 9.5, 9.1, 8.6);
        shape.closePath();
        g.fill(shape);
    }

    private static void chat(Graphics2D g) {
        var bubble = new Path2D.Double();
        bubble.moveTo(12, 3.6);
        bubble.curveTo(6.7, 3.6, 3.3, 6.9, 3.3, 11.1);
        bubble.quadTo(3.3, 14, 5.8, 16.2);
        bubble.lineTo(4.4, 20.4);
        bubble.lineTo(9.1, 18.4);
        bubble.quadTo(10.6, 18.7, 12, 18.7);
        bubble.curveTo(17.3, 18.7, 20.7, 15.4, 20.7, 11.1);
        bubble.curveTo(20.7, 6.9, 17.3, 3.6, 12, 3.6);
        bubble.closePath();
        g.draw(bubble);
    }

    private static void bell(Graphics2D g, boolean muted) {
        var body = new Path2D.Double();
        if (muted) {
            body.moveTo(10, 4.4);
            body.curveTo(13.3, 2.9, 17.1, 5.3, 17.1, 9.3);
            body.lineTo(17.1, 11.6);
            body.quadTo(17.1, 13.5, 17.8, 14.6);
            body.moveTo(6.9, 9.3);
            body.lineTo(6.9, 11.6);
        } else {
            body.moveTo(21, 17);
            body.quadTo(17.1, 15.8, 17.1, 11.6);
            body.lineTo(17.1, 9.3);
            body.curveTo(17.1, 2.3, 6.9, 2.3, 6.9, 9.3);
            body.lineTo(6.9, 11.6);
        }
        body.quadTo(6.9, 15.8, 3, 17);
        body.lineTo(muted ? 16 : 21, 17);
        body.moveTo(9.8, 20);
        body.quadTo(12, 22, 14.2, 20);
        g.draw(body);
        if (muted) {
            line(g, 3.5, 3.5, 20.5, 20.5);
        }
    }

    private static void user(Graphics2D g) {
        dot(g, 12, 7.2, 4);
        var shoulders = new Path2D.Double();
        shoulders.moveTo(4.5, 20.2);
        shoulders.lineTo(4.5, 17.8);
        shoulders.curveTo(4.5, 11, 19.5, 11, 19.5, 17.8);
        shoulders.lineTo(19.5, 20.2);
        shoulders.closePath();
        g.fill(shoulders);
    }
}
