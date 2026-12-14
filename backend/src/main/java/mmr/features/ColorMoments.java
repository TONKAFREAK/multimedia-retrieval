package mmr.features;

import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * Spatial colour moments (Stricker &amp; Orengo): the image is split into a 3x3 grid and for each cell the
 * mean, standard deviation and skewness of the H, S and V channels are recorded (3 x 3 x 9 = 81 values).
 * Unlike the histogram this keeps rough spatial layout ("blue on top, green at the bottom").
 * Values have very different scales, so they are z-score standardised across the dataset.
 */
public class ColorMoments implements FeatureExtractor {

    private static final int GRID = 3;

    @Override
    public String name() {
        return "color_moments";
    }

    @Override
    public String description() {
        return "Spatial colour moments: mean/std/skew of H,S,V on a 3x3 grid (81 values, standardised)";
    }

    @Override
    public int dimension() {
        return GRID * GRID * 9;
    }

    @Override
    public boolean isHistogram() {
        return false;
    }

    @Override
    public boolean needsStandardization() {
        return true;
    }

    @Override
    public float[] extract(BufferedImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        int[] px = ImageUtil.rgb(image);
        float[][] ch = new float[3][px.length];
        float[] hsv = new float[3];
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            Color.RGBtoHSB((p >> 16) & 0xff, (p >> 8) & 0xff, p & 0xff, hsv);
            ch[0][i] = hsv[0];
            ch[1][i] = hsv[1];
            ch[2][i] = hsv[2];
        }
        float[] out = new float[dimension()];
        int o = 0;
        for (int gy = 0; gy < GRID; gy++) {
            int y0 = gy * h / GRID;
            int y1 = (gy + 1) * h / GRID;
            for (int gx = 0; gx < GRID; gx++) {
                int x0 = gx * w / GRID;
                int x1 = (gx + 1) * w / GRID;
                for (int c = 0; c < 3; c++) {
                    double sum = 0;
                    int n = 0;
                    for (int y = y0; y < y1; y++) {
                        for (int x = x0; x < x1; x++) {
                            sum += ch[c][y * w + x];
                            n++;
                        }
                    }
                    double mean = n > 0 ? sum / n : 0;
                    double m2 = 0;
                    double m3 = 0;
                    for (int y = y0; y < y1; y++) {
                        for (int x = x0; x < x1; x++) {
                            double d = ch[c][y * w + x] - mean;
                            m2 += d * d;
                            m3 += d * d * d;
                        }
                    }
                    m2 = n > 0 ? m2 / n : 0;
                    m3 = n > 0 ? m3 / n : 0;
                    out[o++] = (float) mean;
                    out[o++] = (float) Math.sqrt(m2);
                    out[o++] = (float) Math.cbrt(m3);
                }
            }
        }
        return out;
    }
}
