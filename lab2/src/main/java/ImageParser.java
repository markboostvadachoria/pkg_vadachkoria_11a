import java.io.*;
import java.nio.file.*;
import java.util.*;

final class ImageParser {
    static boolean hasSupportedExtension(Path p) {
        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif") || n.endsWith(".tif") || n.endsWith(".tiff") || n.endsWith(".bmp") || n.endsWith(".png") || n.endsWith(".pcx");
    }

    static ImageInfo parse(Path p) {
        String name = p.getFileName().toString();
        try (RandomAccessFile r = new RandomAccessFile(p.toFile(), "r")) {
            long len = r.length();
            if (len < 2) return ImageInfo.error(name, "?", "Файл поврежден");
            byte[] h = new byte[(int) Math.min(16, len)];
            r.readFully(h);
            r.seek(0);
            if (h.length >= 8 && u8(h[0]) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G' && u8(h[4]) == 0x0D && u8(h[5]) == 0x0A && u8(h[6]) == 0x1A && u8(h[7]) == 0x0A) return parsePng(name, r);
            if (h.length >= 6 && h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8' && (h[4] == '7' || h[4] == '9') && h[5] == 'a') return parseGif(name, r);
            if (h.length >= 2 && h[0] == 'B' && h[1] == 'M') return parseBmp(name, r);
            if (h.length >= 4 && ((h[0] == 'I' && h[1] == 'I' && u8(h[2]) == 42 && h[3] == 0) || (h[0] == 'M' && h[1] == 'M' && h[2] == 0 && u8(h[3]) == 42))) return AdvancedParsers.parseTiff(name, r);
            if (h.length >= 2 && u8(h[0]) == 0xFF && u8(h[1]) == 0xD8) return AdvancedParsers.parseJpeg(name, r);
            if (h.length >= 4 && u8(h[0]) == 0x0A && u8(h[2]) == 0x01 && (u8(h[3]) == 1 || u8(h[3]) == 2 || u8(h[3]) == 4 || u8(h[3]) == 8)) return parsePcx(name, r);
            return ImageInfo.error(name, "?", "Сигнатура не соответствует формату");
        } catch (Exception e) {
            return ImageInfo.error(name, "?", "Файл поврежден: " + rootMessage(e));
        }
    }

    private static ImageInfo parseBmp(String name, RandomAccessFile r) throws IOException {
        if (r.length() < 26) return ImageInfo.error(name, "BMP", "Файл поврежден");
        r.seek(2);
        long declared = readU32LE(r);
        r.seek(10);
        long pixelOffset = readU32LE(r);
        long dib = readU32LE(r);
        if (declared > 0 && declared > r.length()) return ImageInfo.error(name, "BMP", "Файл поврежден: размер меньше заголовка");
        if (pixelOffset >= r.length() || dib < 12 || 14L + dib > r.length()) return ImageInfo.error(name, "BMP", "Файл поврежден");
        long width;
        long height;
        int bpp;
        long compression = 0;
        double xDpi = 0;
        double yDpi = 0;
        if (dib == 12) {
            width = readU16LE(r);
            height = readU16LE(r);
            readU16LE(r);
            bpp = readU16LE(r);
        } else {
            if (dib < 40) return ImageInfo.error(name, "BMP", "Неподдерживаемый DIB-заголовок");
            width = readS32LE(r);
            height = Math.abs((long) readS32LE(r));
            readU16LE(r);
            bpp = readU16LE(r);
            compression = readU32LE(r);
            readU32LE(r);
            int xppm = readS32LE(r);
            int yppm = readS32LE(r);
            xDpi = xppm > 0 ? xppm * 0.0254 : 0;
            yDpi = yppm > 0 ? yppm * 0.0254 : 0;
        }
        if (width <= 0 || height <= 0 || bpp <= 0) return ImageInfo.error(name, "BMP", "Файл поврежден");
        return ImageInfo.ok(name, "BMP", width, height, dpi(xDpi, yDpi), bpp + " бит/пиксель", bmpCompression(compression));
    }

    private static String bmpCompression(long c) {
        if (c == 0) return "BI_RGB (без сжатия)";
        if (c == 1) return "BI_RLE8";
        if (c == 2) return "BI_RLE4";
        if (c == 3) return "BI_BITFIELDS";
        if (c == 4) return "BI_JPEG";
        if (c == 5) return "BI_PNG";
        if (c == 6) return "BI_ALPHABITFIELDS";
        return "Код " + c;
    }

    private static ImageInfo parsePng(String name, RandomAccessFile r) throws IOException {
        if (r.length() < 33) return ImageInfo.error(name, "PNG", "Файл поврежден");
        r.seek(8);
        long width = 0, height = 0;
        int bitDepth = -1, colorType = -1, comp = -1, filter = -1, interlace = -1;
        double xDpi = 0, yDpi = 0;
        boolean ihdr = false, iend = false;
        while (r.getFilePointer() + 12 <= r.length()) {
            long chunkLen = readU32BE(r);
            if (chunkLen > Integer.MAX_VALUE || r.getFilePointer() + 4L + chunkLen + 4L > r.length()) return ImageInfo.error(name, "PNG", "Файл поврежден: неверная длина чанка");
            byte[] type = new byte[4];
            r.readFully(type);
            String t = new String(type, "ISO-8859-1");
            long dataStart = r.getFilePointer();
            if ("IHDR".equals(t)) {
                if (chunkLen != 13) return ImageInfo.error(name, "PNG", "Файл поврежден: IHDR");
                width = readU32BE(r);
                height = readU32BE(r);
                bitDepth = r.readUnsignedByte();
                colorType = r.readUnsignedByte();
                comp = r.readUnsignedByte();
                filter = r.readUnsignedByte();
                interlace = r.readUnsignedByte();
                ihdr = true;
            } else if ("pHYs".equals(t) && chunkLen == 9) {
                long xppm = readU32BE(r);
                long yppm = readU32BE(r);
                int unit = r.readUnsignedByte();
                if (unit == 1) {
                    xDpi = xppm * 0.0254;
                    yDpi = yppm * 0.0254;
                }
            } else if ("IEND".equals(t)) {
                if (chunkLen != 0) return ImageInfo.error(name, "PNG", "Файл поврежден: IEND");
                iend = true;
            }
            r.seek(dataStart + chunkLen + 4L);
            if (iend) break;
        }
        if (!ihdr || !iend || width <= 0 || height <= 0) return ImageInfo.error(name, "PNG", "Файл поврежден: нет IHDR/IEND");
        int channels = pngChannels(colorType);
        if (channels < 0) return ImageInfo.error(name, "PNG", "Файл поврежден: неверный color type");
        String depth = bitDepth * channels + " бит/пиксель (" + bitDepth + " × " + channels + ")";
        String compression = "Deflate, метод " + comp + "; фильтр " + filter + "; " + (interlace == 1 ? "Adam7" : "без чередования");
        return ImageInfo.ok(name, "PNG", width, height, dpi(xDpi, yDpi), depth, compression);
    }

    private static int pngChannels(int colorType) {
        switch (colorType) {
            case 0: return 1;
            case 2: return 3;
            case 3: return 1;
            case 4: return 2;
            case 6: return 4;
            default: return -1;
        }
    }

    private static ImageInfo parseGif(String name, RandomAccessFile r) throws IOException {
        if (r.length() < 14) return ImageInfo.error(name, "GIF", "Файл поврежден");
        r.seek(6);
        int width = readU16LE(r);
        int height = readU16LE(r);
        int packed = r.readUnsignedByte();
        r.readUnsignedByte();
        r.readUnsignedByte();
        int colorResolution = ((packed >> 4) & 7) + 1;
        int tableBits = (packed & 0x80) != 0 ? (packed & 7) + 1 : colorResolution;
        boolean trailer = false;
        r.seek(13);
        if ((packed & 0x80) != 0) {
            long gct = 3L * (1L << ((packed & 7) + 1));
            if (r.getFilePointer() + gct > r.length()) return ImageInfo.error(name, "GIF", "Файл поврежден");
            r.seek(r.getFilePointer() + gct);
        }
        while (r.getFilePointer() < r.length()) {
            int b = r.readUnsignedByte();
            if (b == 0x3B) { trailer = true; break; }
            if (b == 0x21) {
                if (r.getFilePointer() >= r.length()) break;
                r.readUnsignedByte();
                if (!skipGifSubBlocks(r)) break;
            } else if (b == 0x2C) {
                if (r.getFilePointer() + 9 > r.length()) break;
                r.skipBytes(8);
                int ip = r.readUnsignedByte();
                if ((ip & 0x80) != 0) {
                    long lct = 3L * (1L << ((ip & 7) + 1));
                    if (r.getFilePointer() + lct > r.length()) break;
                    r.seek(r.getFilePointer() + lct);
                }
                if (r.getFilePointer() >= r.length()) break;
                r.readUnsignedByte();
                if (!skipGifSubBlocks(r)) break;
            } else {
                break;
            }
        }
        if (!trailer || width <= 0 || height <= 0) return ImageInfo.error(name, "GIF", "Файл поврежден: нет trailer");
        return ImageInfo.ok(name, "GIF", width, height, "—", tableBits + " бит/пиксель (палитра)", "LZW");
    }

    private static boolean skipGifSubBlocks(RandomAccessFile r) throws IOException {
        while (r.getFilePointer() < r.length()) {
            int n = r.readUnsignedByte();
            if (n == 0) return true;
            if (r.getFilePointer() + n > r.length()) return false;
            r.seek(r.getFilePointer() + n);
        }
        return false;
    }

    private static ImageInfo parsePcx(String name, RandomAccessFile r) throws IOException {
        if (r.length() < 128) return ImageInfo.error(name, "PCX", "Файл поврежден");
        r.seek(0);
        int manufacturer = r.readUnsignedByte();
        int version = r.readUnsignedByte();
        int encoding = r.readUnsignedByte();
        int bitsPerPlane = r.readUnsignedByte();
        int xmin = readU16LE(r), ymin = readU16LE(r), xmax = readU16LE(r), ymax = readU16LE(r);
        int hdpi = readU16LE(r), vdpi = readU16LE(r);
        if (manufacturer != 0x0A || xmax < xmin || ymax < ymin) return ImageInfo.error(name, "PCX", "Файл поврежден");
        r.seek(65);
        int planes = r.readUnsignedByte();
        int bytesPerLine = readU16LE(r);
        if (planes <= 0 || bytesPerLine <= 0) return ImageInfo.error(name, "PCX", "Файл поврежден");
        long width = xmax - xmin + 1L;
        long height = ymax - ymin + 1L;
        String comp = encoding == 1 ? "RLE" : encoding == 0 ? "без сжатия" : "Код " + encoding;
        return ImageInfo.ok(name, "PCX", width, height, dpi(hdpi, vdpi), (bitsPerPlane * planes) + " бит/пиксель (" + bitsPerPlane + " × " + planes + ")", comp + ", версия " + pcxVersion(version));
    }

    private static String pcxVersion(int v) {
        switch (v) {
            case 0: return "2.5";
            case 2: return "2.8 с палитрой";
            case 3: return "2.8 без палитры";
            case 4: return "Windows";
            case 5: return "3.0+";
            default: return String.valueOf(v);
        }
    }


    static int readU16LE(RandomAccessFile r) throws IOException { return r.readUnsignedByte() | (r.readUnsignedByte() << 8); }
    static int readU16BE(RandomAccessFile r) throws IOException { return (r.readUnsignedByte() << 8) | r.readUnsignedByte(); }
    static long readU32LE(RandomAccessFile r) throws IOException { return (readU16LE(r) & 0xFFFFL) | ((readU16LE(r) & 0xFFFFL) << 16); }
    static long readU32BE(RandomAccessFile r) throws IOException { return ((long) readU16BE(r) << 16) | (readU16BE(r) & 0xFFFFL); }
    static int readS32LE(RandomAccessFile r) throws IOException { return (int) readU32LE(r); }
    static int readU16(RandomAccessFile r, boolean le) throws IOException { return le ? readU16LE(r) : readU16BE(r); }
    static long readU32(RandomAccessFile r, boolean le) throws IOException { return le ? readU32LE(r) : readU32BE(r); }
    static int readS16(RandomAccessFile r, boolean le) throws IOException { return (short) readU16(r, le); }
    static int readS32(RandomAccessFile r, boolean le) throws IOException { return (int) readU32(r, le); }
    static int u8(byte b) { return b & 0xFF; }

    static String dpi(double x, double y) {
        if (x <= 0 && y <= 0) return "—";
        if (x <= 0) x = y;
        if (y <= 0) y = x;
        return fmt(x) + " × " + fmt(y);
    }

    static String fmt(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.05) return String.valueOf((long) Math.rint(v));
        return String.format(Locale.US, "%.1f", v);
    }

    static String rootMessage(Throwable t) {
        Throwable x = t;
        while (x.getCause() != null) x = x.getCause();
        String m = x.getMessage();
        return m == null || m.trim().isEmpty() ? x.getClass().getSimpleName() : m;
    }

}
