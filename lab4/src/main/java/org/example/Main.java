package org.example;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;

public class Main extends JFrame {

    private static final int GRID_SIZE = 400;
    private final int[][] grid = new int[GRID_SIZE][GRID_SIZE];
    private final GridPanel gridPanel;
    private final JComboBox<String> algoBox;
    private final JComboBox<String> octantBox;
    private final JSpinner zoomSpinner;
    private final JSpinner radiusSpinner;
    private final JTextArea logArea;
    private final JButton runBtn;
    private final JButton clearBtn;
    private final JButton benchBtn;

    public Main() {
        setTitle("ЛР 4 - Базовые растровые алгоритмы");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1200, 850);
        setLayout(new BorderLayout());

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        algoBox = new JComboBox<>(new String[]{
                "Пошаговый (DDA)",
                "Брезенхем (линия)",
                "Брезенхем (окружность)",
                "Ву (сглаживание)",
                "Кастл-Питвей (парабола)"
        });
        octantBox = new JComboBox<>(new String[]{
                "Октант 1: (10, 3)",
                "Октант 2: (3, 10)",
                "Октант 3: (-3, 10)",
                "Октант 4: (-10, 3)",
                "Октант 5: (-10, -3)",
                "Октант 6: (-3, -10)",
                "Октант 7: (3, -10)",
                "Октант 8: (10, -3)"
        });
        zoomSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 12, 1));
        radiusSpinner = new JSpinner(new SpinnerNumberModel(60, 5, 180, 5));
        runBtn = new JButton("Нарисовать");
        clearBtn = new JButton("Очистить");
        benchBtn = new JButton("Бенчмарк");

        top.add(new JLabel("Алгоритм:"));
        top.add(algoBox);
        top.add(new JLabel("Вектор:"));
        top.add(octantBox);
        top.add(new JLabel("Радиус:"));
        top.add(radiusSpinner);
        top.add(new JLabel("Масштаб:"));
        top.add(zoomSpinner);
        top.add(runBtn);
        top.add(clearBtn);
        top.add(benchBtn);
        add(top, BorderLayout.NORTH);

        gridPanel = new GridPanel();
        add(gridPanel, BorderLayout.CENTER);

        logArea = new JTextArea(7, 40);
        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane sp = new JScrollPane(logArea);
        sp.setBorder(new TitledBorder("Вычисления / Бенчмарк"));
        add(sp, BorderLayout.SOUTH);

        runBtn.addActionListener(e -> drawSelected());
        clearBtn.addActionListener(e -> {
            RasterEngine.clear(grid);
            logArea.setText("");
            gridPanel.repaint();
        });
        benchBtn.addActionListener(e -> runBenchmark());
        zoomSpinner.addChangeListener(e -> gridPanel.repaint());

        setLocationRelativeTo(null);
    }

    private void drawSelected() {
        RasterEngine.clear(grid);
        int cx = GRID_SIZE / 2;
        int cy = GRID_SIZE / 2;
        int algo = algoBox.getSelectedIndex();
        int zoom = (int) zoomSpinner.getValue();

        if (algo == 2) {
            int r = (int) radiusSpinner.getValue();
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("Окружность: центр=(%d,%d), R=%d, масштаб=%d%n", cx, cy, r, zoom));
            sb.append("Привязка: экранный пиксель = (ox + x*scale, oy - y*scale), где (ox,oy) — центр сетки%n");
            long t0 = System.nanoTime();
            RasterEngine.bresenhamCircle(cx, cy, r, (x, y, inten) -> {
                if (inBounds(x, y)) grid[x][y] = Math.max(grid[x][y], (int) (inten * 255));
            });
            long t1 = System.nanoTime();
            sb.append(String.format("Время: %d нс%n", t1 - t0));
            logArea.setText(sb.toString());
            gridPanel.repaint();
            return;
        }

        String vec = (String) octantBox.getSelectedItem();
        String[] parts = vec.replace("Октант ", "").replace(":", "").split("\\s+");
        int dx = Integer.parseInt(parts[1].replace("(", "").replace(")", "").split(",")[0].trim());
        int dy = Integer.parseInt(parts[1].replace("(", "").replace(")", "").split(",")[1].trim());
        int x0 = cx - dx * 6;
        int y0 = cy - dy * 6;
        int x1 = cx + dx * 6;
        int y1 = cy + dy * 6;

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Отрезок: (%d,%d) -> (%d,%d), dx=%d, dy=%d%n", x0, y0, x1, y1, x1 - x0, y1 - y0));
        sb.append("Привязка: пиксель сетки (i,j) = ячейка размера zoom×zoom на экране%n");

        long t0 = System.nanoTime();
        switch (algo) {
            case 0:
                RasterEngine.ddaLine(x0, y0, x1, y1, (x, y, inten) -> {
                    if (inBounds(x, y)) grid[x][y] = Math.max(grid[x][y], (int) (inten * 255));
                });
                break;
            case 1:
                RasterEngine.bresenhamLine(x0, y0, x1, y1, (x, y, inten) -> {
                    if (inBounds(x, y)) grid[x][y] = Math.max(grid[x][y], (int) (inten * 255));
                });
                break;
            case 3:
                RasterEngine.wuLine(x0, y0, x1, y1, (x, y, inten) -> {
                    if (inBounds(x, y)) {
                        int v = (int) (inten * 255);
                        if (v > grid[x][y]) grid[x][y] = v;
                    }
                });
                break;
            case 4:
                RasterEngine.castlePitwayParabola(cx - 60, cy + 60, cx, cy - 80, cx + 60, cy + 60, (x, y, inten) -> {
                    if (inBounds(x, y)) grid[x][y] = Math.max(grid[x][y], (int) (inten * 255));
                });
                break;
        }
        long t1 = System.nanoTime();
        sb.append(String.format("Время: %d нс%n", t1 - t0));
        logArea.setText(sb.toString());
        gridPanel.repaint();
    }

    private void runBenchmark() {
        int nLines = 100_000;
        int nCircles = 50_000;
        final int W = 200, H = 200;
        int[][] vg = new int[W][H];

        long t0 = System.nanoTime();
        for (int i = 0; i < nLines; i++) {
            int x0 = (int) (Math.random() * W);
            int y0 = (int) (Math.random() * H);
            int x1 = (int) (Math.random() * W);
            int y1 = (int) (Math.random() * H);
            RasterEngine.bresenhamLine(x0, y0, x1, y1, (x, y, inten) -> {
                if (x >= 0 && x < W && y >= 0 && y < H) vg[x][y]++;
            });
        }
        long t1 = System.nanoTime();

        long t2 = System.nanoTime();
        for (int i = 0; i < nCircles; i++) {
            int r = 5 + (int) (Math.random() * 40);
            RasterEngine.bresenhamCircle(W / 2, H / 2, r, (x, y, inten) -> {
                if (x >= 0 && x < W && y >= 0 && y < H) vg[x][y]++;
            });
        }
        long t3 = System.nanoTime();

        long ddaT0 = System.nanoTime();
        int[][] vg2 = new int[W][H];
        for (int i = 0; i < nLines; i++) {
            int x0 = (int) (Math.random() * W);
            int y0 = (int) (Math.random() * H);
            int x1 = (int) (Math.random() * W);
            int y1 = (int) (Math.random() * H);
            RasterEngine.ddaLine(x0, y0, x1, y1, (x, y, inten) -> {
                if (x >= 0 && x < W && y >= 0 && y < H) vg2[x][y]++;
            });
        }
        long ddaT1 = System.nanoTime();

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Бенчмарк: %d линий + %d окружностей (виртуальный растр %dx%d)%n", nLines, nCircles, W, H));
        sb.append(String.format("Брезенхем (линии):      %.2f мс%n", (t1 - t0) / 1e6));
        sb.append(String.format("Брезенхем (окружности): %.2f мс%n", (t3 - t2) / 1e6));
        sb.append(String.format("ЦДА (линии):            %.2f мс%n", (ddaT1 - ddaT0) / 1e6));
        sb.append("Вывод: ЦДА медленнее Брезенхема из-за операций с плавающей точкой и округления на каждом шаге.");
        logArea.setText(sb.toString());
    }

    private boolean inBounds(int x, int y) {
        return x >= 0 && x < GRID_SIZE && y >= 0 && y < GRID_SIZE;
    }

    private class GridPanel extends JPanel {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            int zoom = (int) zoomSpinner.getValue();
            int ox = getWidth() / 2 - (GRID_SIZE * zoom) / 2;
            int oy = getHeight() / 2 - (GRID_SIZE * zoom) / 2;
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

            g2.setColor(Color.WHITE);
            g2.fillRect(0, 0, getWidth(), getHeight());

            int startX = Math.max(0, -ox / zoom);
            int endX = Math.min(GRID_SIZE, (getWidth() - ox) / zoom);
            int startY = Math.max(0, -oy / zoom);
            int endY = Math.min(GRID_SIZE, (getHeight() - oy) / zoom);

            g2.setColor(new Color(230, 230, 230));
            for (int x = startX; x <= endX; x++) {
                int sx = ox + x * zoom;
                g2.drawLine(sx, 0, sx, getHeight());
            }
            for (int y = startY; y <= endY; y++) {
                int sy = oy + y * zoom;
                g2.drawLine(0, sy, getWidth(), sy);
            }

            g2.setColor(Color.BLACK);
            int axisX = ox + (GRID_SIZE / 2) * zoom;
            int axisY = oy + (GRID_SIZE / 2) * zoom;
            g2.drawLine(0, axisY, getWidth(), axisY);
            g2.drawLine(axisX, 0, axisX, getHeight());

            g2.setFont(new Font("Arial", Font.PLAIN, 10));
            g2.setColor(Color.DARK_GRAY);
            for (int x = startX; x <= endX; x++) {
                if (x % 10 == 0) {
                    int sx = ox + x * zoom;
                    g2.drawString(String.valueOf(x - GRID_SIZE / 2), sx + 1, axisY + 12);
                }
            }
            for (int y = startY; y <= endY; y++) {
                if (y % 10 == 0) {
                    int sy = oy + y * zoom;
                    g2.drawString(String.valueOf(GRID_SIZE / 2 - y), axisX + 3, sy);
                }
            }

            for (int x = startX; x < endX; x++) {
                for (int y = startY; y < endY; y++) {
                    int v = grid[x][y];
                    if (v > 0) {
                        g2.setColor(new Color(0, 0, 0, Math.min(255, v)));
                        g2.fillRect(ox + x * zoom, oy + y * zoom, zoom, zoom);
                    }
                }
            }

            g2.setColor(Color.RED);
            g2.drawOval(axisX - 3, axisY - 3, 6, 6);
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Main().setVisible(true));
    }
}