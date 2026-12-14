package mmr.features;

import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * Global colour histogram in HSV space, quantised to 18 hue x 3 saturation x 3 value bins (162 bins).
 * Captures "which colours appear and how much", ignoring where they are.
 */
public class HsvHistogram implements FeatureExtractor {

    private static final int H_BINS = 18;
    private static final int S_BINS = 3;
    private static final int V_BINS = 3;

    @Override
    public String name() {
        return "hsv_hist";
    }

    @Override
    public String description() {
        return "Global HSV colour histogram (18x3x3 = 162 bins)";
    }

    @Override
    public int dimension() {
        return H_BINS * S_BINS * V_BINS;
    }

    @Override
    public boolean isHistogram() {
        return true;
    }

    @Override
    public float[] extract(BufferedImage image) {
        float[] hist = new float[dimension()];
        float[] hsv = new float[3];
        for (int p : ImageUtil.rgb(image)) {
            Color.RGBtoHSB((p >> 16) & 0xff, (p >> 8) & 0xff, p & 0xff, hsv);
            int h = Math.min(H_BINS - 1, (int) (hsv[0] * H_BINS));
            int s = Math.min(S_BINS - 1, (int) (hsv[1] * S_BINS));
            int v = Math.min(V_BINS - 1, (int) (hsv[2] * V_BINS));
            hist[(h * S_BINS + s) * V_BINS + v]++;
        }
        return ImageUtil.l1Normalize(hist);
    }
}
