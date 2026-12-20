import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Stream;

public class Lab2 extends JFrame {
    private final JTextField folderField = new JTextField();
    private final JButton chooseButton = new JButton("Папка");
    private final JButton scanButton = new JButton("Сканировать");
    private final JButton stopButton = new JButton("Стоп");
    private final JProgressBar progress = new JProgressBar();
    private final JLabel status = new JLabel("Готово");
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[]{"Файл", "Формат", "Размер", "DPI", "Глубина цвета", "Сжатие", "Статус"}, 0) {
        public boolean isCellEditable(int row, int column) { return false; }
    };
    private ScanWorker worker;

    public Lab2() {
        super("Lab2 — метаданные изображений");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1180, 650);
        setLocationRelativeTo(null);

        JTable table = new JTable(model);
        table.setAutoCreateRowSorter(true);
        table.setRowHeight(24);
        table.getColumnModel().getColumn(0).setPreferredWidth(330);
        table.getColumnModel().getColumn(1).setPreferredWidth(70);
        table.getColumnModel().getColumn(2).setPreferredWidth(120);
        table.getColumnModel().getColumn(3).setPreferredWidth(130);
        table.getColumnModel().getColumn(4).setPreferredWidth(150);
        table.getColumnModel().getColumn(5).setPreferredWidth(180);
        table.getColumnModel().getColumn(6).setPreferredWidth(170);
        ((TableRowSorter<?>) table.getRowSorter()).setSortsOnUpdates(true);

        JPanel top = new JPanel(new BorderLayout(8, 8));
        top.setBorder(BorderFactory.createEmptyBorder(10, 10, 6, 10));
        folderField.setEditable(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.add(chooseButton);
        buttons.add(scanButton);
        buttons.add(stopButton);
        top.add(folderField, BorderLayout.CENTER);
        top.add(buttons, BorderLayout.EAST);

        JPanel bottom = new JPanel(new BorderLayout(10, 0));
        bottom.setBorder(BorderFactory.createEmptyBorder(6, 10, 10, 10));
        progress.setStringPainted(true);
        bottom.add(progress, BorderLayout.CENTER);
        bottom.add(status, BorderLayout.EAST);

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        stopButton.setEnabled(false);
        chooseButton.addActionListener(e -> chooseFolder());
        scanButton.addActionListener(e -> startScan());
        stopButton.addActionListener(e -> stopScan());
    }

    private void chooseFolder() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (!folderField.getText().isEmpty()) chooser.setCurrentDirectory(new File(folderField.getText()));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            folderField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void startScan() {
        if (worker != null && !worker.isDone()) return;
        String text = folderField.getText().trim();
        if (text.isEmpty()) {
            chooseFolder();
            text = folderField.getText().trim();
            if (text.isEmpty()) return;
        }
        Path dir = Paths.get(text);
        if (!Files.isDirectory(dir)) {
            JOptionPane.showMessageDialog(this, "Папка не найдена", "Ошибка", JOptionPane.ERROR_MESSAGE);
            return;
        }
        model.setRowCount(0);
        progress.setValue(0);
        progress.setIndeterminate(true);
        progress.setString("Поиск файлов...");
        chooseButton.setEnabled(false);
        scanButton.setEnabled(false);
        stopButton.setEnabled(true);
        worker = new ScanWorker(dir);
        worker.execute();
    }

    private void stopScan() {
        if (worker != null) worker.cancel(true);
    }

    private final class ScanWorker extends SwingWorker<Void, ImageInfo> {
        private final Path dir;
        private ExecutorService pool;
        private int total;
        private int done;

        ScanWorker(Path dir) { this.dir = dir; }

        protected Void doInBackground() {
            List<Path> files = new ArrayList<>();
            try (Stream<Path> stream = Files.walk(dir)) {
                stream.filter(Files::isRegularFile).filter(ImageParser::hasSupportedExtension).limit(100000).forEach(files::add);
            } catch (IOException e) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(Lab2.this, e.getMessage(), "Ошибка", JOptionPane.ERROR_MESSAGE));
                return null;
            }
            total = files.size();
            SwingUtilities.invokeLater(() -> {
                progress.setIndeterminate(false);
                progress.setMaximum(Math.max(1, total));
                progress.setValue(0);
                progress.setString("0 / " + total);
                status.setText("Найдено: " + total);
            });
            if (total == 0) return null;

            int threads = Math.min(8, Math.max(2, Runtime.getRuntime().availableProcessors()));
            pool = Executors.newFixedThreadPool(threads);
            CompletionService<ImageInfo> completion = new ExecutorCompletionService<>(pool);
            for (Path p : files) {
                if (isCancelled()) break;
                completion.submit(() -> ImageParser.parse(p));
            }
            int expected = isCancelled() ? 0 : total;
            try {
                while (!isCancelled() && done < expected) {
                    Future<ImageInfo> f = completion.take();
                    publish(f.get());
                    done++;
                    setProgress((int) ((done * 100L) / Math.max(1, total)));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException e) {
                publish(ImageInfo.error("?", "?", ImageParser.rootMessage(e)));
            } finally {
                if (pool != null) pool.shutdownNow();
            }
            return null;
        }

        protected void process(List<ImageInfo> chunks) {
            for (ImageInfo x : chunks) {
                model.addRow(new Object[]{x.name, x.format, x.size, x.dpi, x.depth, x.compression, x.status});
            }
            progress.setValue(done);
            progress.setString(done + " / " + total);
            status.setText("Обработано: " + done + " из " + total);
        }

        protected void done() {
            if (pool != null) pool.shutdownNow();
            progress.setIndeterminate(false);
            progress.setValue(done);
            progress.setString((isCancelled() ? "Остановлено: " : "Готово: ") + done + " / " + total);
            status.setText(isCancelled() ? "Остановлено" : "Готово");
            chooseButton.setEnabled(true);
            scanButton.setEnabled(true);
            stopButton.setEnabled(false);
        }
    }


    public static void main(String[] args) {
        if (args.length > 0) {
            Path root = Paths.get(args[0]);
            try (Stream<Path> stream = Files.walk(root)) {
                stream.filter(Files::isRegularFile).filter(ImageParser::hasSupportedExtension).limit(100000).forEach(p -> {
                    ImageInfo x = ImageParser.parse(p);
                    System.out.println(x.name + "\t" + x.format + "\t" + x.size + "\t" + x.dpi + "\t" + x.depth + "\t" + x.compression + "\t" + x.status);
                });
            } catch (IOException e) {
                System.err.println(e.getMessage());
                System.exit(1);
            }
            return;
        }
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
            new Lab2().setVisible(true);
        });
    }
}
