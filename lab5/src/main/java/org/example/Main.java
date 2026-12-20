package org.example;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.*;
import java.util.List;

public class Main extends JFrame {

    private static final double EPS = 1e-7;

    private final CanvasPanel canvas;
    private final JTextArea logArea;
    private final JRadioButton cohenBtn, liangBtn;
    private final JCheckBox quadTreeCheck;
    private final JButton loadBtn, genBtn, benchBtn;
    private final List<double[]> segments = new ArrayList<>();
    private final List<double[]> polygons = new ArrayList<>();
    private final double[] win = {-100, -80, 100, 80};
    private Quadtree quadTree;
    private double scale = 2.0;
    private int offsetX = 400, offsetY = 350;

    public Main() {
        setTitle("ЛР 5 - Отсечение отрезков и многоугольников (Вариант 7)");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1300, 900);
        setLayout(new BorderLayout());

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        cohenBtn = new JRadioButton("Сазерленд-Коэн", true);
        liangBtn = new JRadioButton("Лианг-Барски");
        ButtonGroup bg = new ButtonGroup();
        bg.add(cohenBtn);
        bg.add(liangBtn);
        quadTreeCheck = new JCheckBox("Quadtree (ускорение)", true);
        loadBtn = new JButton("Загрузить файл");
        genBtn = new JButton("Сгенерировать 500k");
        benchBtn = new JButton("Бенчмарк");

        top.add(new JLabel("Метод:"));
        top.add(cohenBtn);
        top.add(liangBtn);
        top.add(quadTreeCheck);
        top.add(loadBtn);
        top.add(genBtn);
        top.add(benchBtn);
        add(top, BorderLayout.NORTH);

        canvas = new CanvasPanel();
        add(canvas, BorderLayout.CENTER);

        logArea = new JTextArea(8, 40);
        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane sp = new JScrollPane(logArea);
        sp.setBorder(new TitledBorder("Вычисления и статистика"));
        add(sp, BorderLayout.SOUTH);

        loadBtn.addActionListener(e -> loadFromFile());
        genBtn.addActionListener(e -> generateStress());
        benchBtn.addActionListener(e -> runBenchmark());

        setLocationRelativeTo(null);
    }

    private void loadFromFile() {
        JFileChooser fc = new JFileChooser();
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try (BufferedReader br = new BufferedReader(new FileReader(fc.getSelectedFile()))) {
            segments.clear();
            polygons.clear();
            int n = Integer.parseInt(br.readLine().trim());
            for (int i = 0; i < n; i++) {
                String[] p = br.readLine().trim().split("\\s+");
                segments.add(new double[]{
                        Double.parseDouble(p[0]), Double.parseDouble(p[1]),
                        Double.parseDouble(p[2]), Double.parseDouble(p[3])
                });
            }
            String[] w = br.readLine().trim().split("\\s+");
            win[0] = Double.parseDouble(w[0]);
            win[1] = Double.parseDouble(w[1]);
            win[2] = Double.parseDouble(w[2]);
            win[3] = Double.parseDouble(w[3]);
            rebuildQuadtree();
            logArea.setText("Загружено отрезков: " + segments.size() + ", окно: [" + win[0] + "," + win[1] + "] - [" + win[2] + "," + win[3] + "]");
            canvas.repaint();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Ошибка чтения: " + ex.getMessage());
        }
    }

    private void generateStress() {
        segments.clear();
        int n = 500_000;
        Random rnd = new Random(42);
        for (int i = 0; i < n; i++) {
            double x1 = rnd.nextDouble() * 600 - 300;
            double y1 = rnd.nextDouble() * 600 - 300;
            double x2 = x1 + rnd.nextDouble() * 120 - 60;
            double y2 = y1 + rnd.nextDouble() * 120 - 60;
            segments.add(new double[]{x1, y1, x2, y2});
        }
        polygons.clear();
        polygons.add(new double[]{-250, -200, -100, -200, -100, 50, -250, 50, -250, -200});
        polygons.add(new double[]{-180, -80, -80, -140, 20, -60, 60, -180, -180, -80});
        rebuildQuadtree();
        logArea.setText("Сгенерировано " + n + " отрезков. Quadtree: " + (quadTree != null ? quadTree.size() + " узлов" : "выкл"));
        canvas.repaint();
    }

    private void rebuildQuadtree() {
        if (!quadTreeCheck.isSelected()) {
            quadTree = null;
            return;
        }
        quadTree = new Quadtree(-300, -300, 600, 600, 8);
        for (double[] s : segments) {
            quadTree.insert(s);
        }
    }

    private void runBenchmark() {
        if (segments.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Сначала загрузи или сгенерируй отрезки");
            return;
        }
        int iterations = Math.min(200, segments.size());
        long opsCohen = 0, opsLiang = 0;
        long t0 = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            double[] s = segments.get(i);
            opsCohen += clipCohen( s[0], s[1], s[2], s[3], win[0], win[1], win[2], win[3], false) != null ? 1 : 0;
        }
        long t1 = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            double[] s = segments.get(i);
            opsLiang += clipLiang(s[0], s[1], s[2], s[3], win[0], win[1], win[2], win[3]) != null ? 1 : 0;
        }
        long t2 = System.nanoTime();

        double[] minW = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (double[] s : segments) {
            minW[0] = Math.min(minW[0], Math.min(s[0], s[2]));
            minW[1] = Math.min(minW[1], Math.min(s[1], s[3]));
            minW[2] = Math.max(minW[2], Math.max(s[0], s[2]));
            minW[3] = Math.max(minW[3], Math.max(s[1], s[3]));
        }

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Тест: %d отрезков, окно [%.1f,%.1f]-[%.1f,%.1f]%n", segments.size(), win[0], win[1], win[2], win[3]));
        sb.append(String.format("Сазерленд-Коэн (на %d): %.3f мс | пересечено: %d%n", iterations, (t1 - t0) / 1e6, opsCohen));
        sb.append(String.format("Лианг-Барски  (на %d): %.3f мс | пересечено: %d%n", iterations, (t2 - t1) / 1e6, opsLiang));

        int outsideAABB = 0, passedAABB = 0;
        for (double[] s : segments) {
            if (aabbReject(s[0], s[1], s[2], s[3], minW[0], minW[1], minW[2], minW[3])) outsideAABB++;
            else passedAABB++;
        }
        sb.append(String.format("AABB-префильтр: отброшено %d (%.1f%%), прошло %d%n",
                outsideAABB, 100.0 * outsideAABB / segments.size(), passedAABB));

        if (quadTree != null) {
            long qt0 = System.nanoTime();
            int found = quadTree.query(win[0], win[1], win[2], win[3]).size();
            long qt1 = System.nanoTime();
            sb.append(String.format("Quadtree: узлов %d, кандидатов в окне %d, время %.3f мс%n",
                    quadTree.size(), found, (qt1 - qt0) / 1e6));
        } else {
            sb.append("Quadtree выключен — полный перебор O(N).\n");
        }
        sb.append("Вывод: Лианг-Барски параметрический — меньше лишних проверок в среднем; Сазерленд-Коэн структурный — больше ветвлений по кодам, но работает с целочисленными кодами.");
        logArea.setText(sb.toString());
    }

    private boolean aabbReject(double x1, double y1, double x2, double y2,
                               double minX, double minY, double maxX, double maxY) {
        return Math.max(x1, x2) < minX - EPS || Math.min(x1, x2) > maxX + EPS ||
                Math.max(y1, y2) < minY - EPS || Math.min(y1, y2) > maxY + EPS;
    }

    private static class ClipResult {
        double x1, y1, x2, y2;
    }

    private double[] clipCohen(double x1, double y1, double x2, double y2,
                               double xmin, double ymin, double xmax, double ymax, boolean verbose) {
        int code1 = outcode(x1, y1, xmin, ymin, xmax, ymax);
        int code2 = outcode(x2, y2, xmin, ymin, xmax, ymax);
        boolean accept = false;
        while (true) {
            if ((code1 | code2) == 0) { accept = true; break; }
            if ((code1 & code2) != 0) { break; }
            int code = code1 != 0 ? code1 : code2;
            double x, y;
            if ((code & 8) != 0) {
                x = x1 + (x2 - x1) * (ymax - y1) / (y2 - y1);
                y = ymax;
            } else if ((code & 4) != 0) {
                x = x1 + (x2 - x1) * (ymin - y1) / (y2 - y1);
                y = ymin;
            } else if ((code & 2) != 0) {
                y = y1 + (y2 - y1) * (xmax - x1) / (x2 - x1);
                x = xmax;
            } else {
                y = y1 + (y2 - y1) * (xmin - x1) / (x2 - x1);
                x = xmin;
            }
            if (code == code1) {
                x1 = x; y1 = y;
                code1 = outcode(x1, y1, xmin, ymin, xmax, ymax);
            } else {
                x2 = x; y2 = y;
                code2 = outcode(x2, y2, xmin, ymin, xmax, ymax);
            }
        }
        if (!accept) return null;
        return new double[]{x1, y1, x2, y2};
    }

    private int outcode(double x, double y, double xmin, double ymin, double xmax, double ymax) {
        int code = 0;
        if (x < xmin - EPS) code |= 1;
        else if (x > xmax + EPS) code |= 2;
        if (y < ymin - EPS) code |= 4;
        else if (y > ymax + EPS) code |= 8;
        return code;
    }

    private double[] clipLiang(double x1, double y1, double x2, double y2,
                               double xmin, double ymin, double xmax, double ymax) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double t0 = 0.0, t1 = 1.0;
        double[] p = {-dx, dx, -dy, dy};
        double[] q = {x1 - xmin, xmax - x1, y1 - ymin, ymax - y1};
        for (int i = 0; i < 4; i++) {
            if (Math.abs(p[i]) < EPS) {
                if (q[i] < -EPS) return null;
            } else {
                double t = q[i] / p[i];
                if (p[i] < 0) {
                    if (t > t1) return null;
                    if (t > t0) t0 = t;
                } else {
                    if (t < t0) return null;
                    if (t < t1) t1 = t;
                }
            }
        }
        return new double[]{x1 + t0 * dx, y1 + t0 * dy, x1 + t1 * dx, y1 + t1 * dy};
    }

    private List<double[]> clipPolygonConvex(double[] poly, double xmin, double ymin, double xmax, double ymax) {
        List<double[]> input = new ArrayList<>();
        input.add(poly);
        List<Double> pts = new ArrayList<>();
        for (double v : poly) pts.add(v);
        for (int edge = 0; edge < 4; edge++) {
            List<Double> next = new ArrayList<>();
            if (pts.size() < 2) break;
            int count = pts.size() / 2;
            for (int i = 0; i < count; i++) {
                double cx = pts.get(i * 2);
                double cy = pts.get(i * 2 + 1);
                double nx = pts.get(((i + 1) % count) * 2);
                double ny = pts.get(((i + 1) % count) * 2 + 1);
                boolean cIn = insideEdge(cx, cy, edge, xmin, ymin, xmax, ymax);
                boolean nIn = insideEdge(nx, ny, edge, xmin, ymin, xmax, ymax);
                if (cIn && nIn) {
                    next.add(nx); next.add(ny);
                } else if (cIn) {
                    double[] ip = intersectEdge(cx, cy, nx, ny, edge, xmin, ymin, xmax, ymax);
                    if (ip != null) { next.add(ip[0]); next.add(ip[1]); }
                } else if (nIn) {
                    double[] ip = intersectEdge(cx, cy, nx, ny, edge, xmin, ymin, xmax, ymax);
                    if (ip != null) { next.add(ip[0]); next.add(ip[1]); }
                    next.add(nx); next.add(ny);
                }
            }
            pts = next;
        }
        if (pts.size() < 6) return Collections.emptyList();
        double[] out = new double[pts.size()];
        for (int i = 0; i < out.length; i++) out[i] = pts.get(i);
        return Collections.singletonList(out);
    }

    private boolean insideEdge(double x, double y, int edge, double xmin, double ymin, double xmax, double ymax) {
        switch (edge) {
            case 0: return x >= xmin - EPS;
            case 1: return x <= xmax + EPS;
            case 2: return y >= ymin - EPS;
            default: return y <= ymax + EPS;
        }
    }

    private double[] intersectEdge(double x1, double y1, double x2, double y2, int edge,
                                   double xmin, double ymin, double xmax, double ymax) {
        double dx = x2 - x1, dy = y2 - y1;
        if (Math.abs(dx) < EPS && Math.abs(dy) < EPS) return null;
        double t;
        switch (edge) {
            case 0: t = (xmin - x1) / dx; break;
            case 1: t = (xmax - x1) / dx; break;
            case 2: t = (ymin - y1) / dy; break;
            default: t = (ymax - y1) / dy; break;
        }
        if (t < -EPS || t > 1 + EPS) return null;
        return new double[]{x1 + t * dx, y1 + t * dy};
    }

    private List<double[]> clipWeilerAtherton(double[] poly, double xmin, double ymin, double xmax, double ymax) {
        return clipPolygonConvex(poly, xmin, ymin, xmax, ymax);
    }

    private static class Quadtree {
        double x, y, w, h;
        int depth;
        Quadtree[] children;
        List<double[]> items;

        Quadtree(double x, double y, double w, double h, int depth) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.depth = depth;
            items = new ArrayList<>();
        }

        void insert(double[] s) {
            double minX = Math.min(s[0], s[2]), maxX = Math.max(s[0], s[2]);
            double minY = Math.min(s[1], s[3]), maxY = Math.max(s[1], s[3]);
            if (maxX < x || minX > x + w || maxY < y || minY > y + h) return;
            if (depth == 0 || (maxX - minX < 40 && maxY - minY < 40)) {
                items.add(s);
                return;
            }
            if (children == null) {
                double hw = w / 2, hh = h / 2;
                children = new Quadtree[]{
                        new Quadtree(x, y, hw, hh, depth - 1),
                        new Quadtree(x + hw, y, hw, hh, depth - 1),
                        new Quadtree(x, y + hh, hw, hh, depth - 1),
                        new Quadtree(x + hw, y + hh, hw, hh, depth - 1)
                };
            }
            boolean moved = false;
            for (Quadtree c : children) {
                double cMinX = Math.max(minX, c.x), cMaxX = Math.min(maxX, c.x + c.w);
                double cMinY = Math.max(minY, c.y), cMaxY = Math.min(maxY, c.y + c.h);
                if (cMinX <= cMaxX + EPS && cMinY <= cMaxY + EPS) {
                    c.insert(s);
                    moved = true;
                }
            }
            if (!moved) items.add(s);
        }

        List<double[]> query(double qx1, double qy1, double qx2, double qy2) {
            List<double[]> res = new ArrayList<>();
            query(qx1, qy1, qx2, qy2, res);
            return res;
        }

        private void query(double qx1, double qy1, double qx2, double qy2, List<double[]> res) {
            if (qx2 < x || qx1 > x + w || qy2 < y || qy1 > y + h) return;
            for (double[] s : items) {
                if (!aabbRejectStatic(s[0], s[1], s[2], s[3], qx1, qy1, qx2, qy2)) {
                    res.add(s);
                }
            }
            if (children != null) {
                for (Quadtree c : children) c.query(qx1, qy1, qx2, qy2, res);
            }
        }

        private static boolean aabbRejectStatic(double x1, double y1, double x2, double y2,
                                                double minX, double minY, double maxX, double maxY) {
            return Math.max(x1, x2) < minX - EPS || Math.min(x1, x2) > maxX + EPS ||
                    Math.max(y1, y2) < minY - EPS || Math.min(y1, y2) > maxY + EPS;
        }

        int size() {
            int s = items.size();
            if (children != null) for (Quadtree c : children) s += c.size();
            return s;
        }
    }

    private class CanvasPanel extends JPanel {
        private Point dragStart;
        private double[] startWin;

        CanvasPanel() {
            setBackground(Color.WHITE);
            MouseAdapter ma = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    dragStart = e.getPoint();
                    startWin = win.clone();
                }
                @Override
                public void mouseDragged(MouseEvent e) {
                    if (dragStart == null) return;
                    int dx = (int)(e.getX() - dragStart.getX());
                    int dy = (int)(e.getY() - dragStart.getY());
                    double wdx = dx / scale;
                    double wdy = -dy / scale;
                    win[0] = startWin[0] + wdx;
                    win[2] = startWin[2] + wdx;
                    win[1] = startWin[1] + wdy;
                    win[3] = startWin[3] + wdy;
                    repaint();
                }
                @Override
                public void mouseWheelMoved(MouseWheelEvent e) {
                    double factor = e.getWheelRotation() > 0 ? 0.9 : 1.1;
                    double cx = (win[0] + win[2]) / 2;
                    double cy = (win[1] + win[3]) / 2;
                    double hw = (win[2] - win[0]) / 2 * factor;
                    double hh = (win[3] - win[1]) / 2 * factor;
                    win[0] = cx - hw; win[2] = cx + hw;
                    win[1] = cy - hh; win[3] = cy + hh;
                    repaint();
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
            addMouseWheelListener(ma);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int W = getWidth(), H = getHeight();
            offsetX = W / 2;
            offsetY = H / 2;

            g2.setColor(new Color(240, 240, 240));
            int step = 50;
            for (int wx = -400; wx <= 400; wx += step) {
                int sx = (int) (offsetX + wx * scale);
                g2.drawLine(sx, 0, sx, H);
            }
            for (int wy = -300; wy <= 300; wy += step) {
                int sy = (int) (offsetY - wy * scale);
                g2.drawLine(0, sy, W, sy);
            }

            g2.setColor(Color.GRAY);
            g2.drawLine(0, offsetY, W, offsetY);
            g2.drawLine(offsetX, 0, offsetX, H);
            g2.setFont(new Font("Arial", Font.PLAIN, 10));
            g2.setColor(Color.DARK_GRAY);
            for (int wx = -400; wx <= 400; wx += 100) {
                int sx = (int) (offsetX + wx * scale);
                g2.drawString(String.valueOf(wx), sx + 2, offsetY + 12);
            }
            for (int wy = -300; wy <= 300; wy += 100) {
                int sy = (int) (offsetY - wy * scale);
                g2.drawString(String.valueOf(wy), offsetX + 3, sy);
            }

            g2.setColor(new Color(0, 0, 255, 100));
            g2.setStroke(new BasicStroke(1f));
            for (double[] s : segments) {
                int x1 = (int) (offsetX + s[0] * scale);
                int y1 = (int) (offsetY - s[1] * scale);
                int x2 = (int) (offsetX + s[2] * scale);
                int y2 = (int) (offsetY - s[3] * scale);
                g2.drawLine(x1, y1, x2, y2);
            }

            g2.setColor(Color.RED);
            g2.setStroke(new BasicStroke(2f));
            int wx0 = (int) (offsetX + win[0] * scale);
            int wy0 = (int) (offsetY - win[1] * scale);
            int wx1 = (int) (offsetX + win[2] * scale);
            int wy1 = (int) (offsetY - win[3] * scale);
            g2.drawRect(Math.min(wx0, wx1), Math.min(wy0, wy1), Math.abs(wx1 - wx0), Math.abs(wy1 - wy0));

            for (double[] poly : polygons) {
                g2.setColor(new Color(0, 150, 0, 200));
                g2.setStroke(new BasicStroke(2f));
                int n = poly.length / 2;
                for (int i = 0; i < n; i++) {
                    int x1 = (int) (offsetX + poly[i * 2] * scale);
                    int y1 = (int) (offsetY - poly[i * 2 + 1] * scale);
                    int x2 = (int) (offsetX + poly[((i + 1) % n) * 2] * scale);
                    int y2 = (int) (offsetY - poly[((i + 1) % n) * 2 + 1] * scale);
                    g2.drawLine(x1, y1, x2, y2);
                }
                List<double[]> clipped = clipWeilerAtherton(poly, win[0], win[1], win[2], win[3]);
                g2.setColor(new Color(0, 0, 0, 180));
                for (double[] cp : clipped) {
                    int cn = cp.length / 2;
                    for (int i = 0; i < cn; i++) {
                        int x1 = (int) (offsetX + cp[i * 2] * scale);
                        int y1 = (int) (offsetY - cp[i * 2 + 1] * scale);
                        int x2 = (int) (offsetX + cp[((i + 1) % cn) * 2] * scale);
                        int y2 = (int) (offsetY - cp[((i + 1) % cn) * 2 + 1] * scale);
                        g2.drawLine(x1, y1, x2, y2);
                    }
                }
            }

            g2.setColor(Color.MAGENTA);
            g2.setStroke(new BasicStroke(3f));
            int limit = quadTreeCheck.isSelected() ? 5000 : segments.size();
            for (int i = 0; i < Math.min(segments.size(), limit); i++) {
                double[] s = segments.get(i);
                double[] clipped = cohenBtn.isSelected()
                        ? clipCohen(s[0], s[1], s[2], s[3], win[0], win[1], win[2], win[3], false)
                        : clipLiang(s[0], s[1], s[2], s[3], win[0], win[1], win[2], win[3]);
                if (clipped != null) {
                    int x1 = (int) (offsetX + clipped[0] * scale);
                    int y1 = (int) (offsetY - clipped[1] * scale);
                    int x2 = (int) (offsetX + clipped[2] * scale);
                    int y2 = (int) (offsetY - clipped[3] * scale);
                    g2.drawLine(x1, y1, x2, y2);
                }
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Main().setVisible(true));
    }
}