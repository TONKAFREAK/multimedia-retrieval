package mmr.features;

import java.awt.image.BufferedImage;

/**
 * Texture descriptor: uniform Local Binary Patterns (8 neighbours, radius 1) computed on the grayscale image.
 * Each pixel is coded by which of its neighbours are brighter than it; the 58 "uniform" codes (at most two
 * 0/1 transitions: edges, corners, flat spots) get their own bin and all others share bin 59.
 * A histogram is built for each cell of a 2x2 grid (4 x 59 = 236 bins), normalised to sum to 1.
 */
public class LbpTexture implements FeatureExtractor {

    private static final int GRID = 2;
    private static final int BINS = 59;
    private static final int[] UNIFORM_MAP = buildUniformMap();
    // neighbour offsets in circular order
    private static final int[] DX = {-1, 0, 1, 1, 1, 0, -1, -1};
    private static final int[] DY = {-1, -1, -1, 0, 1, 1, 1, 0};

    private static int[] buildUniformMap() {
        int[] map = new int[256];
        int next = 0;
        for (int code = 0; code < 256; code++) {
            int transitions = 0;
            for (int b = 0; b < 8; b++) {
                int a = (code >> b) & 1;
                int c = (code >> ((b + 1) % 8)) & 1;
                if (a != c) {
                    transitions++;
                }
            }
            map[code] = transitions <= 2 ? next++ : -1;
        }
        // next == 58 uniform patterns; non-uniform go to bin 58
        for (int code = 0; code < 256; code++) {
            if (map[code] < 0) {
                map[code] = BINS - 1;
            }
        }
        return map;
    }

    @Override
    public String name() {
        return "lbp";
    }

    @Override
    public String description() {
        return "Uniform LBP texture histogram on a 2x2 grid (236 bins)";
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
                float center = g[y * w + x];
                int code = 0;
                for (int k = 0; k < 8; k++) {
                    if (g[(y + DY[k]) * w + (x + DX[k])] >= center) {
                        code |= 1 << k;
                    }
                }
                hist[(cy * GRID + cx) * BINS + UNIFORM_MAP[code]]++;
            }
        }
        return ImageUtil.l1Normalize(hist);
    }
}
