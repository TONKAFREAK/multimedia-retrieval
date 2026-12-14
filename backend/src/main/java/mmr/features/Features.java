package mmr.features;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry of all feature extractors used by the system, in a fixed order.
 */
public final class Features {

    private static final List<FeatureExtractor> ALL;
    private static final CombinedFeature COMBINED;

    static {
        HsvHistogram hsv = new HsvHistogram();
        ColorMoments moments = new ColorMoments();
        LbpTexture lbp = new LbpTexture();
        EdgeOrientationHistogram edges = new EdgeOrientationHistogram();
        COMBINED = new CombinedFeature(List.of(hsv, lbp, edges), new double[]{1, 1, 1});
        ALL = List.of(hsv, moments, lbp, edges, COMBINED);
    }

    private Features() {
    }

    public static List<FeatureExtractor> all() {
        return ALL;
    }

    public static FeatureExtractor byName(String name) {
        for (FeatureExtractor f : ALL) {
            if (f.name().equalsIgnoreCase(name)) {
                return f;
            }
        }
        throw new IllegalArgumentException("Unknown feature '" + name + "'. Available: " + names());
    }

    public static List<String> names() {
        List<String> n = new ArrayList<>();
        for (FeatureExtractor f : ALL) {
            n.add(f.name());
        }
        return n;
    }

    /**
     * Extract every registered feature from one image. The combined feature reuses the part vectors
     * instead of recomputing them.
     */
    public static Map<String, float[]> extractAll(BufferedImage img) {
        Map<String, float[]> out = new LinkedHashMap<>();
        for (FeatureExtractor f : ALL) {
            if (f == COMBINED) {
                continue;
            }
            out.put(f.name(), f.extract(img));
        }
        List<FeatureExtractor> parts = COMBINED.parts();
        float[][] pv = new float[parts.size()][];
        for (int i = 0; i < parts.size(); i++) {
            pv[i] = out.get(parts.get(i).name());
        }
        Map<String, float[]> ordered = new LinkedHashMap<>();
        for (FeatureExtractor f : ALL) {
            ordered.put(f.name(), f == COMBINED ? COMBINED.combine(pv) : out.get(f.name()));
        }
        return ordered;
    }
}
