package mmr.features;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Image loading and pixel helpers shared by all extractors.
 */
public final class ImageUtil {

    /** Images are resized so the longest side is at most this many pixels before feature extraction. */
    public static final int MAX_SIDE = 256;

    private ImageUtil() {
    }

    public static BufferedImage load(Path path) throws IOException {
        BufferedImage img = ImageIO.read(path.toFile());
        if (img == null) {
            throw new IOException("Unsupported or corrupt image: " + path);
        }
        return normalize(img);
    }

    public static BufferedImage decode(byte[] bytes) throws IOException {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
        if (img == null) {
            throw new IOException("Unsupported or corrupt image data (" + bytes.length + " bytes)");
        }
        return normalize(img);
    }

    /** Convert to TYPE_INT_RGB and downscale so the longest side is {@link #MAX_SIDE}. */
    public static BufferedImage normalize(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        double scale = Math.min(1.0, (double) MAX_SIDE / Math.max(w, h));
        int nw = Math.max(1, (int) Math.round(w * scale));
        int nh = Math.max(1, (int) Math.round(h * scale));
        BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();
        return out;
    }

    /** Packed RGB pixels, row-major. */
    public static int[] rgb(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        return img.getRGB(0, 0, w, h, null, 0, w);
    }

    /** Grayscale luminance in [0,255], row-major. */
    public static float[] gray(BufferedImage img) {
        int[] px = rgb(img);
        float[] g = new float[px.length];
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int r = (p >> 16) & 0xff;
            int gr = (p >> 8) & 0xff;
            int b = p & 0xff;
            g[i] = 0.299f * r + 0.587f * gr + 0.114f * b;
        }
        return g;
    }

    /** Divide every element by the sum so the vector sums to 1 (no-op on an all-zero vector). */
    public static float[] l1Normalize(float[] v) {
        double s = 0;
        for (float x : v) {
            s += x;
        }
        if (s > 0) {
            for (int i = 0; i < v.length; i++) {
                v[i] = (float) (v[i] / s);
            }
        }
        return v;
    }
}
