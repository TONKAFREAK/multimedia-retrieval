package mmr.similarity;

/**
 * Dissimilarity measures between feature vectors. Smaller value = more similar for all of them,
 * so results are always ranked ascending.
 */
public enum Distance {

    L1("l1", "Manhattan / city-block distance: sum |a-b|", false) {
        @Override
        public double compute(float[] a, float[] b) {
            double s = 0;
            for (int i = 0; i < a.length; i++) {
                s += Math.abs(a[i] - b[i]);
            }
            return s;
        }
    },

    L2("l2", "Euclidean distance: sqrt(sum (a-b)^2)", false) {
        @Override
        public double compute(float[] a, float[] b) {
            double s = 0;
            for (int i = 0; i < a.length; i++) {
                double d = a[i] - b[i];
                s += d * d;
            }
            return Math.sqrt(s);
        }
    },

    COSINE("cosine", "Cosine distance: 1 - (a.b)/(|a||b|), ignores vector length", false) {
        @Override
        public double compute(float[] a, float[] b) {
            double dot = 0, na = 0, nb = 0;
            for (int i = 0; i < a.length; i++) {
                dot += a[i] * b[i];
                na += a[i] * a[i];
                nb += b[i] * b[i];
            }
            if (na == 0 || nb == 0) {
                return 1.0;
            }
            return 1.0 - dot / (Math.sqrt(na) * Math.sqrt(nb));
        }
    },

    CHI_SQUARE("chi2", "Chi-square histogram distance: 1/2 sum (a-b)^2/(a+b)", true) {
        @Override
        public double compute(float[] a, float[] b) {
            double s = 0;
            for (int i = 0; i < a.length; i++) {
                double sum = a[i] + b[i];
                if (sum > 0) {
                    double d = a[i] - b[i];
                    s += d * d / sum;
                }
            }
            return 0.5 * s;
        }
    },

    INTERSECTION("intersection", "Histogram intersection distance: 1 - sum min(a,b)", true) {
        @Override
        public double compute(float[] a, float[] b) {
            double s = 0;
            for (int i = 0; i < a.length; i++) {
                s += Math.min(a[i], b[i]);
            }
            return 1.0 - s;
        }
    };

    private final String id;
    private final String description;
    private final boolean histogramOnly;

    Distance(String id, String description, boolean histogramOnly) {
        this.id = id;
        this.description = description;
        this.histogramOnly = histogramOnly;
    }

    public abstract double compute(float[] a, float[] b);

    public String id() {
        return id;
    }

    public String description() {
        return description;
    }

    /** Chi-square and intersection assume non-negative, sum-to-one histograms. */
    public boolean histogramOnly() {
        return histogramOnly;
    }

    public static Distance byName(String name) {
        for (Distance d : values()) {
            if (d.id.equalsIgnoreCase(name) || d.name().equalsIgnoreCase(name)) {
                return d;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Distance d : values()) {
            sb.append(sb.length() == 0 ? "" : ", ").append(d.id);
        }
        throw new IllegalArgumentException("Unknown metric '" + name + "'. Available: " + sb);
    }
}
