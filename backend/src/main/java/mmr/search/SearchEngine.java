package mmr.search;

import mmr.features.FeatureExtractor;
import mmr.features.Features;
import mmr.index.FeatureIndex;
import mmr.similarity.Distance;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Query-by-example search: compares a query vector with every stored vector (exact brute-force k-NN, which is
 * instant at this dataset size) and returns the k closest images in ascending order of distance.
 */
public class SearchEngine {

    private final FeatureIndex index;

    public SearchEngine(FeatureIndex index) {
        this.index = index;
    }

    public FeatureIndex index() {
        return index;
    }

    /** Throws if the metric cannot be used with the feature (e.g. chi-square on standardised moments). */
    public static void checkCompatible(String feature, Distance metric) {
        FeatureExtractor fx = Features.byName(feature);
        if (metric.histogramOnly() && !fx.isHistogram()) {
            throw new IllegalArgumentException("Metric '" + metric.id() + "' needs histogram features, but '" + feature
                    + "' is not a histogram. Use l1, l2 or cosine.");
        }
    }

    public static boolean compatible(String feature, Distance metric) {
        return !metric.histogramOnly() || Features.byName(feature).isHistogram();
    }

    /** Search with an image that is already in the index; the image itself is excluded from the results. */
    public List<SearchResult> searchById(int id, String feature, Distance metric, int k) {
        FeatureIndex.FeatureStore store = index.store(feature);
        return search(store.vector(id), feature, metric, k, id);
    }

    /** Search with a new (external) image. */
    public List<SearchResult> searchImage(BufferedImage img, String feature, Distance metric, int k) {
        FeatureIndex.FeatureStore store = index.store(feature);
        float[] q = store.prepareQuery(Features.byName(feature).extract(img));
        return search(q, feature, metric, k, -1);
    }

    /** Extract all features of an external image once, prepared for querying each store. */
    public Map<String, float[]> prepareAll(BufferedImage img) {
        Map<String, float[]> raw = Features.extractAll(img);
        raw.replaceAll((name, v) -> index.store(name).prepareQuery(v));
        return raw;
    }

    /**
     * Core top-k search over a prepared query vector.
     *
     * @param excludeId index id to leave out (the query itself), or -1
     */
    public List<SearchResult> search(float[] query, String feature, Distance metric, int k, int excludeId) {
        checkCompatible(feature, metric);
        float[][] vecs = index.store(feature).vectors();
        k = Math.max(1, Math.min(k, vecs.length));
        // max-heap of the best k so far: worst candidate on top
        Comparator<double[]> worstFirst = (a, b) -> a[1] != b[1] ? Double.compare(b[1], a[1]) : Double.compare(b[0], a[0]);
        PriorityQueue<double[]> heap = new PriorityQueue<>(k + 1, worstFirst);
        for (int i = 0; i < vecs.length; i++) {
            if (i == excludeId) {
                continue;
            }
            double d = metric.compute(query, vecs[i]);
            if (heap.size() < k) {
                heap.add(new double[]{i, d});
            } else if (d < heap.peek()[1] || (d == heap.peek()[1] && i < heap.peek()[0])) {
                heap.poll();
                heap.add(new double[]{i, d});
            }
        }
        List<double[]> best = new ArrayList<>(heap);
        best.sort(worstFirst.reversed());
        List<SearchResult> out = new ArrayList<>(best.size());
        int rank = 1;
        for (double[] b : best) {
            FeatureIndex.Item it = index.item((int) b[0]);
            out.add(new SearchResult(rank++, it.id(), it.relPath(), it.label(), b[1]));
        }
        return out;
    }

    /**
     * Full ranking of the whole database (used by the evaluator). Returns ids sorted from most to least similar,
     * excluding {@code excludeId}.
     */
    public int[] rankAll(float[] query, String feature, Distance metric, int excludeId) {
        float[][] vecs = index.store(feature).vectors();
        int n = vecs.length;
        double[] dist = new double[n];
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            dist[i] = metric.compute(query, vecs[i]);
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> dist[a] != dist[b] ? Double.compare(dist[a], dist[b]) : Integer.compare(a, b));
        int[] out = new int[excludeId >= 0 ? n - 1 : n];
        int o = 0;
        for (Integer id : order) {
            if (id != excludeId) {
                out[o++] = id;
            }
        }
        return out;
    }
}
