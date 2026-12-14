package mmr.features;

import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Early fusion: concatenates several histogram features, each weighted so the whole vector still sums to 1.
 * The default combination is colour (hsv_hist) + texture (lbp) + shape (edge_hist), equally weighted.
 */
public class CombinedFeature implements FeatureExtractor {

    private final List<FeatureExtractor> parts;
    private final double[] weights;
    private final int dim;

    public CombinedFeature(List<FeatureExtractor> parts, double[] weights) {
        if (parts.size() != weights.length) {
            throw new IllegalArgumentException("parts and weights differ in length");
        }
        for (FeatureExtractor p : parts) {
            if (!p.isHistogram()) {
                throw new IllegalArgumentException("CombinedFeature only fuses histogram features: " + p.name());
            }
        }
        double s = 0;
        for (double w : weights) {
            s += w;
        }
        this.parts = List.copyOf(parts);
        this.weights = weights.clone();
        for (int i = 0; i < this.weights.length; i++) {
            this.weights[i] /= s;
        }
        int d = 0;
        for (FeatureExtractor p : parts) {
            d += p.dimension();
        }
        this.dim = d;
    }

    @Override
    public String name() {
        return "combined";
    }

    @Override
    public String description() {
        StringBuilder sb = new StringBuilder("Fusion of ");
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                sb.append(" + ");
            }
            sb.append(parts.get(i).name());
        }
        return sb.append(" (").append(dim).append(" bins, equal weights)").toString();
    }

    @Override
    public int dimension() {
        return dim;
    }

    @Override
    public boolean isHistogram() {
        return true;
    }

    @Override
    public float[] extract(BufferedImage image) {
        float[][] vs = new float[parts.size()][];
        for (int i = 0; i < parts.size(); i++) {
            vs[i] = parts.get(i).extract(image);
        }
        return combine(vs);
    }

    /** Fuse already-extracted part vectors (same order as the constructor's parts). */
    public float[] combine(float[][] partVectors) {
        float[] out = new float[dim];
        int o = 0;
        for (int i = 0; i < partVectors.length; i++) {
            float[] v = partVectors[i];
            for (float x : v) {
                out[o++] = (float) (x * weights[i]);
            }
        }
        return out;
    }

    public List<FeatureExtractor> parts() {
        return parts;
    }
}
