import java.io.*;
import java.util.*;

final class AdvancedParsers {
    static ImageInfo parseJpeg(String name, RandomAccessFile r) throws IOException {
        r.seek(2);
        long width = 0, height = 0;
        int precision = 0, components = 0;
        double xDpi = 0, yDpi = 0;
        String compression = "JPEG (DCT)";
        boolean sof = false, eoi = false;
        while (r.getFilePointer() < r.length()) {
            int b;
            do {
                if (r.getFilePointer() >= r.length()) break;
                b = r.readUnsignedByte();
            } while (b != 0xFF);
            if (r.getFilePointer() >= r.length()) break;
            int marker = -1;
            do {
                if (r.getFilePointer() >= r.length()) break;
                marker = r.readUnsignedByte();
            } while (marker == 0xFF);
            if (marker < 0) break;
            if (marker == 0xD9) { eoi = true; break; }
            if (marker == 0x00 || marker == 0xD8 || (marker >= 0xD0 && marker <= 0xD7) || marker == 0x01) continue;
            if (marker == 0xDA) {
                if (r.getFilePointer() + 2 > r.length()) break;
                int seg = ImageParser.readU16BE(r);
                if (seg < 2 || r.getFilePointer() + seg - 2L > r.length()) break;
                r.seek(r.getFilePointer() + seg - 2L);
                eoi = scanJpegEoi(r);
                break;
            }
            if (r.getFilePointer() + 2 > r.length()) break;
            int segLen = ImageParser.readU16BE(r);
            if (segLen < 2 || r.getFilePointer() + segLen - 2L > r.length()) return ImageInfo.error(name, "JPEG", "Файл поврежден: неверная длина сегмента");
            long data = r.getFilePointer();
            int dataLen = segLen - 2;
            if (marker == 0xE0 && dataLen >= 14) {
                byte[] id = new byte[5];
                r.readFully(id);
                if (id[0] == 'J' && id[1] == 'F' && id[2] == 'I' && id[3] == 'F' && id[4] == 0) {
                    r.skipBytes(2);
                    int units = r.readUnsignedByte();
                    int xd = ImageParser.readU16BE(r);
                    int yd = ImageParser.readU16BE(r);
                    if (units == 1) { xDpi = xd; yDpi = yd; }
                    else if (units == 2) { xDpi = xd * 2.54; yDpi = yd * 2.54; }
                }
            } else if (marker == 0xE1 && dataLen >= 14) {
                byte[] id = new byte[6];
                r.readFully(id);
                if (id[0] == 'E' && id[1] == 'x' && id[2] == 'i' && id[3] == 'f' && id[4] == 0 && id[5] == 0) {
                    double[] exifDpi = readExifDpi(r, data + 6, dataLen - 6);
                    if (xDpi <= 0 && exifDpi[0] > 0) xDpi = exifDpi[0];
                    if (yDpi <= 0 && exifDpi[1] > 0) yDpi = exifDpi[1];
                }
            } else if (isSof(marker) && dataLen >= 6) {
                precision = r.readUnsignedByte();
                height = ImageParser.readU16BE(r);
                width = ImageParser.readU16BE(r);
                components = r.readUnsignedByte();
                sof = true;
                compression = jpegSofName(marker);
            }
            r.seek(data + dataLen);
        }
        if (!sof || !eoi || width <= 0 || height <= 0 || precision <= 0 || components <= 0) return ImageInfo.error(name, "JPEG", "Файл поврежден: нет SOF/EOI");
        return ImageInfo.ok(name, "JPEG", width, height, ImageParser.dpi(xDpi, yDpi), (precision * components) + " бит/пиксель (" + precision + " × " + components + ")", compression);
    }

    private static boolean scanJpegEoi(RandomAccessFile r) throws IOException {
        long len = r.length();
        int n = (int) Math.min(65536L, len);
        byte[] tail = new byte[n];
        r.seek(len - n);
        r.readFully(tail);
        for (int i = tail.length - 1; i > 0; i--) {
            if (ImageParser.u8(tail[i - 1]) == 0xFF && ImageParser.u8(tail[i]) == 0xD9) return true;
        }
        return false;
    }

    private static boolean isSof(int m) {
        return m == 0xC0 || m == 0xC1 || m == 0xC2 || m == 0xC3 || m == 0xC5 || m == 0xC6 || m == 0xC7 || m == 0xC9 || m == 0xCA || m == 0xCB || m == 0xCD || m == 0xCE || m == 0xCF;
    }

    private static String jpegSofName(int m) {
        switch (m) {
            case 0xC0: return "JPEG Baseline DCT";
            case 0xC1: return "JPEG Extended sequential DCT";
            case 0xC2: return "JPEG Progressive DCT";
            case 0xC3: return "JPEG Lossless";
            case 0xC5: return "JPEG Differential sequential DCT";
            case 0xC6: return "JPEG Differential progressive DCT";
            case 0xC7: return "JPEG Differential lossless";
            case 0xC9: return "JPEG Extended sequential DCT (arith.)";
            case 0xCA: return "JPEG Progressive DCT (arith.)";
            case 0xCB: return "JPEG Lossless (arith.)";
            case 0xCD: return "JPEG Differential sequential (arith.)";
            case 0xCE: return "JPEG Differential progressive (arith.)";
            case 0xCF: return "JPEG Differential lossless (arith.)";
            default: return "JPEG";
        }
    }

    private static double[] readExifDpi(RandomAccessFile r, long tiffBase, int available) {
        long saved;
        try {
            saved = r.getFilePointer();
            if (available < 8 || tiffBase < 0 || tiffBase + available > r.length()) return new double[]{0, 0};
            r.seek(tiffBase);
            int a = r.readUnsignedByte(), b = r.readUnsignedByte();
            boolean le;
            if (a == 'I' && b == 'I') le = true;
            else if (a == 'M' && b == 'M') le = false;
            else return new double[]{0, 0};
            if (ImageParser.readU16(r, le) != 42) return new double[]{0, 0};
            long ifdOffset = ImageParser.readU32(r, le);
            long ifd = tiffBase + ifdOffset;
            if (ifd < tiffBase || ifd + 2 > tiffBase + available) return new double[]{0, 0};
            r.seek(ifd);
            int count = ImageParser.readU16(r, le);
            double x = 0, y = 0;
            int unit = 2;
            for (int i = 0; i < count; i++) {
                long entry = r.getFilePointer();
                if (entry + 12 > tiffBase + available) break;
                int tag = ImageParser.readU16(r, le);
                int type = ImageParser.readU16(r, le);
                long n = ImageParser.readU32(r, le);
                long valueOffset = ImageParser.readU32(r, le);
                if (tag == 282 || tag == 283) {
                    Double v = readTiffNumber(r, tiffBase, available, le, type, n, valueOffset, entry + 8);
                    if (v != null) {
                        if (tag == 282) x = v;
                        else y = v;
                    }
                } else if (tag == 296) {
                    Double v = readTiffNumber(r, tiffBase, available, le, type, n, valueOffset, entry + 8);
                    if (v != null) unit = (int) Math.round(v);
                }
                r.seek(entry + 12);
            }
            r.seek(saved);
            if (unit == 3) { x *= 2.54; y *= 2.54; }
            if (unit == 1) return new double[]{0, 0};
            return new double[]{x, y};
        } catch (Exception e) {
            try { r.seek(r.getFilePointer()); } catch (Exception ignored) {}
            return new double[]{0, 0};
        }
    }

    static ImageInfo parseTiff(String name, RandomAccessFile r) throws IOException {
        long len = r.length();
        r.seek(0);
        int a = r.readUnsignedByte(), b = r.readUnsignedByte();
        boolean le;
        if (a == 'I' && b == 'I') le = true;
        else if (a == 'M' && b == 'M') le = false;
        else return ImageInfo.error(name, "TIFF", "Файл поврежден");
        if (ImageParser.readU16(r, le) != 42) return ImageInfo.error(name, "TIFF", "Файл поврежден");
        long ifdOffset = ImageParser.readU32(r, le);
        if (ifdOffset < 8 || ifdOffset + 2 > len) return ImageInfo.error(name, "TIFF", "Файл поврежден: IFD вне файла");
        long width = 0, height = 0;
        int samples = 1;
        List<Integer> bits = new ArrayList<>();
        long compressionCode = 1;
        double xRes = 0, yRes = 0;
        int resUnit = 2;
        Set<Long> seen = new HashSet<>();
        int ifdCount = 0;
        while (ifdOffset != 0 && ifdCount++ < 32) {
            if (!seen.add(ifdOffset) || ifdOffset + 2 > len) return ImageInfo.error(name, "TIFF", "Файл поврежден: цикл/IFD");
            r.seek(ifdOffset);
            int entries = ImageParser.readU16(r, le);
            if (ifdOffset + 2L + entries * 12L + 4L > len) return ImageInfo.error(name, "TIFF", "Файл поврежден: IFD обрезан");
            for (int i = 0; i < entries; i++) {
                long entry = r.getFilePointer();
                int tag = ImageParser.readU16(r, le);
                int type = ImageParser.readU16(r, le);
                long count = ImageParser.readU32(r, le);
                long valueOffset = ImageParser.readU32(r, le);
                if (tag == 256 || tag == 257 || tag == 259 || tag == 277 || tag == 282 || tag == 283 || tag == 296 || tag == 258) {
                    if (tag == 258) {
                        List<Double> vals = readTiffNumbers(r, 0, len, le, type, count, valueOffset, entry + 8);
                        if (vals != null) {
                            bits.clear();
                            for (Double v : vals) bits.add((int) Math.round(v));
                        }
                    } else {
                        Double v = readTiffNumber(r, 0, len, le, type, count, valueOffset, entry + 8);
                        if (v != null) {
                            if (tag == 256) width = Math.round(v);
                            else if (tag == 257) height = Math.round(v);
                            else if (tag == 259) compressionCode = Math.round(v);
                            else if (tag == 277) samples = Math.max(1, (int) Math.round(v));
                            else if (tag == 282) xRes = v;
                            else if (tag == 283) yRes = v;
                            else if (tag == 296) resUnit = (int) Math.round(v);
                        }
                    }
                }
                r.seek(entry + 12);
            }
            ifdOffset = ImageParser.readU32(r, le);
            if (width > 0 && height > 0) break;
        }
        if (width <= 0 || height <= 0) return ImageInfo.error(name, "TIFF", "Файл поврежден: нет размеров");
        double xDpi = 0, yDpi = 0;
        if (resUnit == 2) { xDpi = xRes; yDpi = yRes; }
        else if (resUnit == 3) { xDpi = xRes * 2.54; yDpi = yRes * 2.54; }
        int totalBits = 0;
        if (!bits.isEmpty()) {
            if (bits.size() == 1) totalBits = bits.get(0) * samples;
            else for (int v : bits) totalBits += v;
        }
        String depth = totalBits > 0 ? totalBits + " бит/пиксель" : "—";
        return ImageInfo.ok(name, "TIFF", width, height, ImageParser.dpi(xDpi, yDpi), depth, tiffCompression(compressionCode));
    }

    private static String tiffCompression(long c) {
        if (c == 1) return "без сжатия";
        if (c == 2) return "CCITT 1D";
        if (c == 3) return "CCITT Group 3";
        if (c == 4) return "CCITT Group 4";
        if (c == 5) return "LZW";
        if (c == 6) return "Old JPEG";
        if (c == 7) return "JPEG";
        if (c == 8 || c == 32946) return "Deflate";
        if (c == 32773) return "PackBits";
        return "Код " + c;
    }

    private static Double readTiffNumber(RandomAccessFile r, long base, long available, boolean le, int type, long count, long valueOffset, long inlinePos) throws IOException {
        List<Double> vals = readTiffNumbers(r, base, available, le, type, count, valueOffset, inlinePos);
        return vals == null || vals.isEmpty() ? null : vals.get(0);
    }

    private static List<Double> readTiffNumbers(RandomAccessFile r, long base, long available, boolean le, int type, long count, long valueOffset, long inlinePos) throws IOException {
        int size = tiffTypeSize(type);
        if (size == 0 || count <= 0 || count > 1024) return null;
        long bytes = count * (long) size;
        long pos = bytes <= 4 ? inlinePos : base + valueOffset;
        if (pos < base || pos + bytes > base + available) return null;
        long saved = r.getFilePointer();
        r.seek(pos);
        List<Double> out = new ArrayList<>((int) Math.min(count, 64));
        for (int i = 0; i < count; i++) {
            if (type == 1) out.add((double) r.readUnsignedByte());
            else if (type == 3) out.add((double) ImageParser.readU16(r, le));
            else if (type == 4) out.add((double) ImageParser.readU32(r, le));
            else if (type == 5) {
                long n = ImageParser.readU32(r, le), d = ImageParser.readU32(r, le);
                out.add(d == 0 ? 0.0 : (double) n / d);
            } else if (type == 6) out.add((double) r.readByte());
            else if (type == 8) out.add((double) ImageParser.readS16(r, le));
            else if (type == 9) out.add((double) ImageParser.readS32(r, le));
            else if (type == 10) {
                int n = ImageParser.readS32(r, le), d = ImageParser.readS32(r, le);
                out.add(d == 0 ? 0.0 : (double) n / d);
            } else {
                r.seek(saved);
                return null;
            }
        }
        r.seek(saved);
        return out;
    }

    private static int tiffTypeSize(int type) {
        switch (type) {
            case 1: case 2: case 6: case 7: return 1;
            case 3: case 8: return 2;
            case 4: case 9: case 11: return 4;
            case 5: case 10: case 12: return 8;
            default: return 0;
        }
    }

}
