package mmr.features;

import java.awt.image.BufferedImage;

/**
 * Shape/structure descriptor, similar to a coarse HOG: Sobel gradients are computed on the grayscale image and
 * each pixel votes, weighted by gradient magnitude, for one of 9 unsigned orientation bins (0-180 degrees).
 * Votes are collected per cell of a 4x4 grid (16 x 9 = 144 bins); each cell is normalised separately so
 * low-contrast regions still count, then the whole vector is normalised to sum to 1.
 */
public class EdgeOrientationHistogram implements FeatureExtractor {

    private static final int GRID = 4;
    private static final int BINS = 9;

    @Override
    public String name() {
        return "edge_hist";
    }

    @Override
    public String description() {
        return "Edge orientation histogram (HOG-like, 9 bins on a 4x4 grid = 144 bins)";
    }

    @Override
    public int dimension() {
        return GRID * GRID * BINS;
    }

    @Override
    public boolean isHistogram() {
        return true;
    }

    @Override
    public float[] extract(BufferedImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        float[] g = ImageUtil.gray(image);
        float[] hist = new float[dimension()];
        for (int y = 1; y < h - 1; y++) {
            int cy = Math.min(GRID - 1, y * GRID / h);
            for (int x = 1; x < w - 1; x++) {
                int cx = Math.min(GRID - 1, x * GRID / w);
                float tl = g[(y - 1) * w + x - 1], t = g[(y - 1) * w + x], tr = g[(y - 1) * w + x + 1];
                float l = g[y * w + x - 1], r = g[y * w + x + 1];
                float bl = g[(y + 1) * w + x - 1], b = g[(y + 1) * w + x], br = g[(y + 1) * w + x + 1];
                float gx = (tr + 2 * r + br) - (tl + 2 * l + bl);
                float gy = (bl + 2 * b + br) - (tl + 2 * t + tr);
                float mag = (float) Math.sqrt(gx * gx + gy * gy);
                if (mag < 1e-3f) {
                    continue;
                }
                double angle = Math.atan2(gy, gx); // -pi..pi
                if (angle < 0) {
                    angle += Math.PI;               // unsigned: 0..pi
                }
                int bin = Math.min(BINS - 1, (int) (angle / Math.PI * BINS));
                hist[(cy * GRID + cx) * BINS + bin] += mag;
            }
        }
        // per-cell normalisation, then global
        for (int c = 0; c < GRID * GRID; c++) {
            double s = 0;
            for (int k = 0; k < BINS; k++) {
                s += hist[c * BINS + k];
            }
            if (s > 0) {
                for (int k = 0; k < BINS; k++) {
                    hist[c * BINS + k] = (float) (hist[c * BINS + k] / s);
                }
            }
        }
        return ImageUtil.l1Normalize(hist);
    }
}
