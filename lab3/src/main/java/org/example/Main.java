package org.example;

//TIP To <b>Run</b> code, press <shortcut actionId="Run"/> or
// click the <icon src="AllIcons.Actions.Execute"/> icon in the gutter.
import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class Main extends JFrame {

    private BufferedImage originalImage;
    private BufferedImage processedImage;
    private JLabel originalLabel;
    private JLabel processedLabel;
    private JLabel histOriginalLabel;
    private JLabel histProcessedLabel;
    private JComboBox<String> methodBox;
    private JComboBox<String> edgeBox;
    private JSlider paramSlider;
    private JSlider paramSlider2;
    private JLabel paramLabel;
    private JLabel paramLabel2;
    private JProgressBar progressBar;
    private JButton loadButton;
    private JButton processButton;
    private JButton saveButton;

    public Main() {
        setTitle("Лабораторная работа 3 - Вариант 7");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1400, 900);
        setLayout(new BorderLayout());

        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        loadButton = new JButton("Загрузить изображение");
        processButton = new JButton("Обработать");
        saveButton = new JButton("Сохранить результат");
        saveButton.setEnabled(false);

        methodBox = new JComboBox<>(new String[]{
                "Низкочастотный фильтр (Box)",
                "Низкочастотный фильтр (Gaussian)",
                "Высокочастотный фильтр (Laplacian)",
                "Высокочастотный фильтр (Sobel)"
        });

        edgeBox = new JComboBox<>(new String[]{"Clamp", "Reflect"});

        paramSlider = new JSlider(1, 15, 3);
        paramSlider.setPreferredSize(new Dimension(150, 30));
        paramLabel = new JLabel("Радиус: 3");

        paramSlider2 = new JSlider(0, 100, 50);
        paramSlider2.setPreferredSize(new Dimension(150, 30));
        paramLabel2 = new JLabel("Порог: 50");

        progressBar = new JProgressBar(0, 100);
        progressBar.setPreferredSize(new Dimension(200, 20));
        progressBar.setStringPainted(true);

        topPanel.add(loadButton);
        topPanel.add(new JLabel("Метод:"));
        topPanel.add(methodBox);
        topPanel.add(new JLabel("Края:"));
        topPanel.add(edgeBox);
        topPanel.add(paramLabel);
        topPanel.add(paramSlider);
        topPanel.add(paramLabel2);
        topPanel.add(paramSlider2);
        topPanel.add(processButton);
        topPanel.add(saveButton);
        topPanel.add(progressBar);

        add(topPanel, BorderLayout.NORTH);

        JPanel centerPanel = new JPanel(new GridLayout(2, 2, 10, 10));
        centerPanel.setBorder(new EmptyBorder(10, 10, 10, 10));

        originalLabel = new JLabel("Оригинал", SwingConstants.CENTER);
        originalLabel.setBorder(BorderFactory.createTitledBorder("Оригинал"));
        processedLabel = new JLabel("Результат", SwingConstants.CENTER);
        processedLabel.setBorder(BorderFactory.createTitledBorder("Результат"));

        histOriginalLabel = new JLabel("Гистограмма оригинала", SwingConstants.CENTER);
        histOriginalLabel.setBorder(BorderFactory.createTitledBorder("Гистограмма оригинала"));
        histProcessedLabel = new JLabel("Гистограмма результата", SwingConstants.CENTER);
        histProcessedLabel.setBorder(BorderFactory.createTitledBorder("Гистограмма результата"));

        centerPanel.add(originalLabel);
        centerPanel.add(processedLabel);
        centerPanel.add(histOriginalLabel);
        centerPanel.add(histProcessedLabel);

        add(centerPanel, BorderLayout.CENTER);

        paramSlider.addChangeListener(e -> paramLabel.setText("Радиус: " + paramSlider.getValue()));
        paramSlider2.addChangeListener(e -> paramLabel2.setText("Порог: " + paramSlider2.getValue()));

        loadButton.addActionListener(e -> loadImage());
        processButton.addActionListener(e -> processImage());
        saveButton.addActionListener(e -> saveImage());

        setLocationRelativeTo(null);
    }

    private void loadImage() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "Изображения", "png", "jpg", "jpeg", "bmp", "gif"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                File file = chooser.getSelectedFile();
                BufferedImage img = ImageIO.read(file);
                if (img == null) {
                    JOptionPane.showMessageDialog(this, "Не удалось загрузить изображение");
                    return;
                }
                originalImage = convertToRGB(img);
                processedImage = null;
                displayImage(originalImage, originalLabel);
                displayHistogram(originalImage, histOriginalLabel);
                processedLabel.setIcon(null);
                processedLabel.setText("Результат");
                histProcessedLabel.setIcon(null);
                histProcessedLabel.setText("Гистограмма результата");
                saveButton.setEnabled(false);
                progressBar.setValue(0);
                progressBar.setString("");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Ошибка: " + ex.getMessage());
            }
        }
    }

    private BufferedImage convertToRGB(BufferedImage img) {
        BufferedImage rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();
        return rgb;
    }

    private void displayImage(BufferedImage img, JLabel label) {
        int w = img.getWidth();
        int h = img.getHeight();
        int maxW = 600;
        int maxH = 350;
        double scale = Math.min((double) maxW / w, (double) maxH / h);
        int nw = (int) (w * scale);
        int nh = (int) (h * scale);
        Image scaled = img.getScaledInstance(nw, nh, Image.SCALE_SMOOTH);
        label.setIcon(new ImageIcon(scaled));
        label.setText("");
    }

    private void displayHistogram(BufferedImage img, JLabel label) {
        int[] hist = new int[256];
        int w = img.getWidth();
        int h = img.getHeight();
        int[] pixels = img.getRGB(0, 0, w, h, null, 0, w);
        for (int p : pixels) {
            int r = (p >> 16) & 0xFF;
            int g = (p >> 8) & 0xFF;
            int b = p & 0xFF;
            int gray = (int) (0.299 * r + 0.587 * g + 0.114 * b);
            hist[gray]++;
        }
        int max = 0;
        for (int v : hist) if (v > max) max = v;

        BufferedImage histImg = new BufferedImage(256, 200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = histImg.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 256, 200);
        g.setColor(Color.BLACK);
        for (int i = 0; i < 256; i++) {
            int height = max > 0 ? (int) ((double) hist[i] / max * 190) : 0;
            g.drawLine(i, 200, i, 200 - height);
        }
        g.dispose();
        label.setIcon(new ImageIcon(histImg));
        label.setText("");
    }

    private void processImage() {
        if (originalImage == null) {
            JOptionPane.showMessageDialog(this, "Сначала загрузите изображение");
            return;
        }

        int method = methodBox.getSelectedIndex();
        boolean reflect = edgeBox.getSelectedIndex() == 1;
        int radius = paramSlider.getValue();

        progressBar.setValue(0);
        progressBar.setString("Обработка...");

        SwingWorker<BufferedImage, Void> worker = new SwingWorker<>() {
            @Override
            protected BufferedImage doInBackground() {
                int w = originalImage.getWidth();
                int h = originalImage.getHeight();
                int[] src = originalImage.getRGB(0, 0, w, h, null, 0, w);
                int[] dst = new int[src.length];

                int kernelSize = radius * 2 + 1;
                float[] kernel = buildKernel(method, radius, kernelSize);

                int total = h;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        float sr = 0, sg = 0, sb = 0;
                        for (int ky = -radius; ky <= radius; ky++) {
                            for (int kx = -radius; kx <= radius; kx++) {
                                int px = x + kx;
                                int py = y + ky;
                                if (reflect) {
                                    px = reflectIndex(px, w);
                                    py = reflectIndex(py, h);
                                } else {
                                    px = clampIndex(px, w);
                                    py = clampIndex(py, h);
                                }
                                int p = src[py * w + px];
                                float kr = kernel[(ky + radius) * kernelSize + (kx + radius)];
                                sr += ((p >> 16) & 0xFF) * kr;
                                sg += ((p >> 8) & 0xFF) * kr;
                                sb += (p & 0xFF) * kr;
                            }
                        }
                        int r = clamp((int) sr);
                        int g = clamp((int) sg);
                        int b = clamp((int) sb);
                        dst[y * w + x] = (0xFF << 24) | (r << 16) | (g << 8) | b;
                    }
                    int progress = (int) ((double) (y + 1) / total * 100);
                    final int yy = y;
                    SwingUtilities.invokeLater(() -> progressBar.setValue(progress));
                }

                BufferedImage result = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                result.setRGB(0, 0, w, h, dst, 0, w);
                return result;
            }

            @Override
            protected void done() {
                try {
                    processedImage = get();
                    displayImage(processedImage, processedLabel);
                    displayHistogram(processedImage, histProcessedLabel);
                    saveButton.setEnabled(true);
                    progressBar.setValue(100);
                    progressBar.setString("Готово");
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(Main.this, "Ошибка: " + ex.getMessage());
                }
            }
        };
        worker.execute();
    }

    private float[] buildKernel(int method, int radius, int size) {
        float[] kernel = new float[size * size];
        if (method == 0) {
            float v = 1.0f / (size * size);
            for (int i = 0; i < kernel.length; i++) kernel[i] = v;
        } else if (method == 1) {
            float sigma = radius / 2.0f;
            if (sigma < 0.5f) sigma = 0.5f;
            float sum = 0;
            for (int y = -radius; y <= radius; y++) {
                for (int x = -radius; x <= radius; x++) {
                    float val = (float) (Math.exp(-(x * x + y * y) / (2 * sigma * sigma)));
                    kernel[(y + radius) * size + (x + radius)] = val;
                    sum += val;
                }
            }
            for (int i = 0; i < kernel.length; i++) kernel[i] /= sum;
        } else if (method == 2) {
            for (int i = 0; i < kernel.length; i++) kernel[i] = 0;
            kernel[radius * size + radius] = 1;
            kernel[radius * size + radius - 1] = -1;
            kernel[radius * size + radius + 1] = -1;
            kernel[(radius - 1) * size + radius] = -1;
            kernel[(radius + 1) * size + radius] = -1;
        } else {
            for (int i = 0; i < kernel.length; i++) kernel[i] = 0;
            int c = radius * size + radius;
            kernel[c - 1] = 1;
            kernel[c + 1] = 1;
            kernel[c - size] = 1;
            kernel[c + size] = 1;
            kernel[c] = 0;
            for (int i = 0; i < kernel.length; i++) kernel[i] /= 4.0f;
        }
        return kernel;
    }

    private int clampIndex(int idx, int size) {
        if (idx < 0) return 0;
        if (idx >= size) return size - 1;
        return idx;
    }

    private int reflectIndex(int idx, int size) {
        if (size <= 1) return 0;
        int period = 2 * (size - 1);
        idx = Math.abs(idx) % period;
        if (idx >= size) idx = period - idx;
        return idx;
    }

    private int clamp(int v) {
        if (v < 0) return 0;
        if (v > 255) return 255;
        return v;
    }

    private void saveImage() {
        if (processedImage == null) return;
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("result.png"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                File file = chooser.getSelectedFile();
                String name = file.getName().toLowerCase();
                String format = "png";
                if (name.endsWith(".jpg") || name.endsWith(".jpeg")) format = "jpg";
                else if (name.endsWith(".bmp")) format = "bmp";
                ImageIO.write(processedImage, format, file);
                JOptionPane.showMessageDialog(this, "Сохранено");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Ошибка: " + ex.getMessage());
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Main().setVisible(true));
    }
}