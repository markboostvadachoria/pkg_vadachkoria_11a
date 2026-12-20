package org.example;

public class RasterEngine {

    public interface IRasterTarget {
        void setPixel(int x, int y, double intensity);
    }

    public static void clear(int[][] grid) {
        for (int i = 0; i < grid.length; i++) {
            for (int j = 0; j < grid[i].length; j++) {
                grid[i][j] = 0;
            }
        }
    }

    public static void ddaLine(int x0, int y0, int x1, int y1, IRasterTarget t) {
        int dx = x1 - x0;
        int dy = y1 - y0;
        int steps = Math.max(Math.abs(dx), Math.abs(dy));
        if (steps == 0) {
            t.setPixel(x0, y0, 1.0);
            return;
        }
        double xInc = (double) dx / steps;
        double yInc = (double) dy / steps;
        double x = x0;
        double y = y0;
        for (int i = 0; i <= steps; i++) {
            t.setPixel((int) Math.round(x), (int) Math.round(y), 1.0);
            x += xInc;
            y += yInc;
        }
    }

    public static void bresenhamLine(int x0, int y0, int x1, int y1, IRasterTarget t) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        while (true) {
            t.setPixel(x0, y0, 1.0);
            if (x0 == x1 && y0 == y1) break;
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x0 += sx;
            }
            if (e2 < dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    public static void bresenhamCircle(int cx, int cy, int r, IRasterTarget t) {
        int x = 0;
        int y = r;
        int d = 3 - 2 * r;
        while (x <= y) {
            t.setPixel(cx + x, cy + y, 1.0);
            t.setPixel(cx - x, cy + y, 1.0);
            t.setPixel(cx + x, cy - y, 1.0);
            t.setPixel(cx - x, cy - y, 1.0);
            t.setPixel(cx + y, cy + x, 1.0);
            t.setPixel(cx - y, cy + x, 1.0);
            t.setPixel(cx + y, cy - x, 1.0);
            t.setPixel(cx - y, cy - x, 1.0);
            if (d < 0) {
                d += 4 * x + 6;
            } else {
                d += 4 * (x - y) + 10;
                y--;
            }
            x++;
        }
    }

    public static void wuLine(int x0, int y0, int x1, int y1, IRasterTarget t) {
        boolean steep = Math.abs(y1 - y0) > Math.abs(x1 - x0);
        if (steep) {
            int tmp = x0; x0 = y0; y0 = tmp;
            tmp = x1; x1 = y1; y1 = tmp;
        }
        if (x0 > x1) {
            int tmp = x0; x0 = x1; x1 = tmp;
            tmp = y0; y0 = y1; y1 = tmp;
        }
        int dx = x1 - x0;
        int dy = y1 - y0;
        double gradient = dx == 0 ? 1.0 : (double) dy / dx;
        double intery = y0 + gradient;
        t.setPixel(steep ? y0 : x0, steep ? x0 : y0, 1.0);
        for (int x = x0 + 1; x < x1; x++) {
            int y = (int) Math.floor(intery);
            double frac = intery - y;
            if (steep) {
                t.setPixel(y, x, 1.0 - frac);
                t.setPixel(y + 1, x, frac);
            } else {
                t.setPixel(x, y, 1.0 - frac);
                t.setPixel(x, y + 1, frac);
            }
            intery += gradient;
        }
        t.setPixel(steep ? y1 : x1, steep ? x1 : y1, 1.0);
    }

    public static void castlePitwayParabola(int x0, int y0, int x1, int y1, int x2, int y2, IRasterTarget t) {
        int x = x0;
        int y = y0;
        int dx = x1 - x0;
        int dy = y1 - y0;
        int ddx = x2 - 2 * x1 + x0;
        int ddy = y2 - 2 * y1 + y0;
        int err = ddx;
        t.setPixel(x, y, 1.0);
        for (int i = 0; i < Math.abs(x2 - x0); i++) {
            x++;
            if (err < 0) {
                y += Math.signum(dy);
                err += ddy;
            }
            err += ddx;
            t.setPixel(x, y, 1.0);
        }
    }
}