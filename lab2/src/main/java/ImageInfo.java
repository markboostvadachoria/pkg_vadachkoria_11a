final class ImageInfo {
    final String name, format, size, dpi, depth, compression, status;

    ImageInfo(String name, String format, String size, String dpi, String depth, String compression, String status) {
        this.name = name;
        this.format = format;
        this.size = size;
        this.dpi = dpi;
        this.depth = depth;
        this.compression = compression;
        this.status = status;
    }

    static ImageInfo ok(String name, String format, long w, long h, String dpi, String depth, String compression) {
        return new ImageInfo(name, format, w + " × " + h, dpi, depth, compression, "OK");
    }

    static ImageInfo error(String name, String format, String message) {
        return new ImageInfo(name, format, "—", "—", "—", "—", message);
    }
}
