package mmr.eval;

import mmr.features.FeatureExtractor;
import mmr.features.Features;
import mmr.index.FeatureIndex;
import mmr.search.SearchEngine;
import mmr.similarity.Distance;
import mmr.util.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Quantitative comparison of feature representations and similarity measures.
 * <p>
 * Protocol (standard for Corel-1K): every image is used once as the query against all other images
 * (leave-one-out). A result is relevant if it has the same class label as the query. For every
 * feature x metric pair we report mean Precision@10, Precision@20 and mean Average Precision (mAP)
 * over the full ranking, plus per-class scores and how much the top-10 lists of different
 * configurations overlap.
 */
public class Evaluator {

    public static final int[] P_AT = {10, 20};

    /** Scores for one feature x metric configuration. */
    public record Score(String feature, String metric, double p10, double p20, double map,
                        Map<String, Double> classP10, Map<String, Double> classAp, double millisPerQuery) {
        public String key() {
            return feature + "/" + metric;
        }
    }

    private final FeatureIndex index;
    private final SearchEngine engine;
    private final int[] labelIds;
    private final int[] labelCounts;
    private final List<String> labels;

    public Evaluator(FeatureIndex index) {
        this.index = index;
        this.engine = new SearchEngine(index);
        this.labels = index.labels();
        this.labelIds = new int[index.size()];
        this.labelCounts = new int[labels.size()];
        for (FeatureIndex.Item it : index.items()) {
            int l = labels.indexOf(it.label());
            labelIds[it.id()] = l;
            labelCounts[l]++;
        }
    }

    public List<Score> evaluateAll() {
        List<Score> scores = new ArrayList<>();
        for (FeatureExtractor fx : Features.all()) {
            for (Distance d : Distance.values()) {
                if (!SearchEngine.compatible(fx.name(), d)) {
                    continue;
                }
                Score s = evaluate(fx.name(), d);
                scores.add(s);
                System.out.printf(Locale.ROOT, "  %-14s %-13s P@10=%.3f  P@20=%.3f  mAP=%.3f%n",
                        s.feature(), s.metric(), s.p10(), s.p20(), s.map());
            }
        }
        return scores;
    }

    public Score evaluate(String feature, Distance metric) {
        int n = index.size();
        double[] p10 = new double[n];
        double[] p20 = new double[n];
        double[] ap = new double[n];
        float[][] vecs = index.store(feature).vectors();
        long t0 = System.nanoTime();
        IntStream.range(0, n).parallel().forEach(q -> {
            int[] ranking = engine.rankAll(vecs[q], feature, metric, q);
            int ql = labelIds[q];
            int totalRelevant = labelCounts[ql] - 1;
            int hits = 0;
            double sumPrec = 0;
            for (int r = 0; r < ranking.length; r++) {
                if (labelIds[ranking[r]] == ql) {
                    hits++;
                    sumPrec += (double) hits / (r + 1);
                }
                if (r + 1 == P_AT[0]) {
                    p10[q] = (double) hits / P_AT[0];
                }
                if (r + 1 == P_AT[1]) {
                    p20[q] = (double) hits / P_AT[1];
                }
            }
            ap[q] = totalRelevant > 0 ? sumPrec / totalRelevant : 0;
        });
        double ms = (System.nanoTime() - t0) / 1e6 / n;

        Map<String, Double> classP10 = new LinkedHashMap<>();
        Map<String, Double> classAp = new LinkedHashMap<>();
        for (int l = 0; l < labels.size(); l++) {
            double sp = 0, sa = 0;
            int c = 0;
            for (int q = 0; q < n; q++) {
                if (labelIds[q] == l) {
                    sp += p10[q];
                    sa += ap[q];
                    c++;
                }
            }
            classP10.put(labels.get(l), c > 0 ? sp / c : 0);
            classAp.put(labels.get(l), c > 0 ? sa / c : 0);
        }
        return new Score(feature, metric.id(), mean(p10), mean(p20), mean(ap), classP10, classAp, ms);
    }

    /** Best metric (highest mAP) for each feature. */
    public static Map<String, Score> bestPerFeature(List<Score> scores) {
        Map<String, Score> best = new LinkedHashMap<>();
        for (Score s : scores) {
            Score b = best.get(s.feature());
            if (b == null || s.map() > b.map()) {
                best.put(s.feature(), s);
            }
        }
        return best;
    }

    /**
     * Average size of the intersection of two configurations' top-k lists, as a fraction of k.
     * 1.0 = they always return the same images; 0.0 = never any overlap.
     */
    public double topKOverlap(String f1, Distance m1, String f2, Distance m2, int k) {
        int n = index.size();
        double[] ov = new double[n];
        IntStream.range(0, n).parallel().forEach(q -> {
            Set<Integer> a = new HashSet<>();
            engine.searchById(q, f1, m1, k).forEach(r -> a.add(r.id()));
            int c = 0;
            for (var r : engine.searchById(q, f2, m2, k)) {
                if (a.contains(r.id())) {
                    c++;
                }
            }
            ov[q] = (double) c / k;
        });
        return mean(ov);
    }

    private static double mean(double[] v) {
        double s = 0;
        for (double x : v) {
            s += x;
        }
        return v.length == 0 ? 0 : s / v.length;
    }

    // ------------------------------------------------------------------ reports

    /** Runs everything and writes evaluation.md / .csv / .json and per_class.csv into {@code outDir}. */
    public Map<String, Object> runAndWrite(Path outDir) throws IOException {
        Files.createDirectories(outDir);
        System.out.printf("Evaluating %d queries (leave-one-out) over %d classes...%n", index.size(), labels.size());
        long t0 = System.nanoTime();
        List<Score> scores = evaluateAll();
        Map<String, Score> best = bestPerFeature(scores);

        // overlap between features (each with its best metric)
        List<String> feats = new ArrayList<>(best.keySet());
        double[][] featOverlap = new double[feats.size()][feats.size()];
        for (int i = 0; i < feats.size(); i++) {
            featOverlap[i][i] = 1.0;
            for (int j = i + 1; j < feats.size(); j++) {
                Score a = best.get(feats.get(i));
                Score b = best.get(feats.get(j));
                double o = topKOverlap(a.feature(), Distance.byName(a.metric()), b.feature(), Distance.byName(b.metric()), 10);
                featOverlap[i][j] = featOverlap[j][i] = o;
            }
        }
        // overlap between metrics, for the global colour histogram
        String mf = "hsv_hist";
        List<Distance> metrics = new ArrayList<>();
        for (Distance d : Distance.values()) {
            if (SearchEngine.compatible(mf, d)) {
                metrics.add(d);
            }
        }
        double[][] metricOverlap = new double[metrics.size()][metrics.size()];
        for (int i = 0; i < metrics.size(); i++) {
            metricOverlap[i][i] = 1.0;
            for (int j = i + 1; j < metrics.size(); j++) {
                double o = topKOverlap(mf, metrics.get(i), mf, metrics.get(j), 10);
                metricOverlap[i][j] = metricOverlap[j][i] = o;
            }
        }
        System.out.printf("Evaluation finished in %.1f s%n", (System.nanoTime() - t0) / 1e9);

        writeCsv(outDir.resolve("evaluation.csv"), scores);
        writePerClassCsv(outDir.resolve("per_class.csv"), scores);
        Files.writeString(outDir.resolve("evaluation.md"),
                markdown(scores, best, feats, featOverlap, mf, metrics, metricOverlap));

        Map<String, Object> json = new LinkedHashMap<>();
        json.put("queries", index.size());
        json.put("classes", labels);
        List<Object> rows = new ArrayList<>();
        for (Score s : scores) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("feature", s.feature());
            r.put("metric", s.metric());
            r.put("p10", s.p10());
            r.put("p20", s.p20());
            r.put("map", s.map());
            r.put("msPerQuery", s.millisPerQuery());
            r.put("classP10", s.classP10());
            r.put("classAp", s.classAp());
            rows.add(r);
        }
        json.put("scores", rows);
        Map<String, String> bestMetric = new LinkedHashMap<>();
        best.forEach((f, s) -> bestMetric.put(f, s.metric()));
        json.put("bestMetric", bestMetric);
        Files.writeString(outDir.resolve("evaluation.json"), Json.write(json));
        System.out.println("Wrote " + outDir.resolve("evaluation.md"));
        return json;
    }

    private static void writeCsv(Path p, List<Score> scores) throws IOException {
        StringBuilder sb = new StringBuilder("feature,metric,p_at_10,p_at_20,mAP,ms_per_query\n");
        for (Score s : scores) {
            sb.append(String.format(Locale.ROOT, "%s,%s,%.4f,%.4f,%.4f,%.3f%n",
                    s.feature(), s.metric(), s.p10(), s.p20(), s.map(), s.millisPerQuery()));
        }
        Files.writeString(p, sb.toString());
    }

    private void writePerClassCsv(Path p, List<Score> scores) throws IOException {
        StringBuilder sb = new StringBuilder("feature,metric");
        for (String l : labels) {
            sb.append(",P10_").append(l);
        }
        for (String l : labels) {
            sb.append(",AP_").append(l);
        }
        sb.append('\n');
        for (Score s : scores) {
            sb.append(s.feature()).append(',').append(s.metric());
            for (String l : labels) {
                sb.append(String.format(Locale.ROOT, ",%.4f", s.classP10().get(l)));
            }
            for (String l : labels) {
                sb.append(String.format(Locale.ROOT, ",%.4f", s.classAp().get(l)));
            }
            sb.append('\n');
        }
        Files.writeString(p, sb.toString());
    }

    private String markdown(List<Score> scores, Map<String, Score> best, List<String> feats, double[][] featOverlap,
                            String mf, List<Distance> metrics, double[][] metricOverlap) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Retrieval evaluation\n\n");
        sb.append(String.format(Locale.ROOT, "Dataset: %d images, %d classes. Every image is used once as the query "
                + "(leave-one-out); a result is relevant when it has the same class as the query. Random ranking "
                + "would score about %.3f.%n%n", index.size(), labels.size(), 1.0 / labels.size()));

        sb.append("## 1. All feature x metric combinations\n\n");
        sb.append("| Feature | Metric | P@10 | P@20 | mAP | ms/query |\n|---|---|---:|---:|---:|---:|\n");
        for (Score s : scores) {
            boolean isBest = best.get(s.feature()) == s;
            String b = isBest ? "**" : "";
            sb.append(String.format(Locale.ROOT, "| %s | %s%s%s | %s%.3f%s | %s%.3f%s | %s%.3f%s | %.2f |%n",
                    s.feature(), b, s.metric(), b, b, s.p10(), b, b, s.p20(), b, b, s.map(), b, s.millisPerQuery()));
        }
        sb.append("\nBold = best metric (by mAP) for that feature. Chi-square and histogram intersection are only "
                + "defined for histogram features, so they are not run on `color_moments`.\n\n");

        sb.append("## 2. Effect of the similarity measure (spread per feature)\n\n");
        sb.append("| Feature | Best metric | Best mAP | Worst metric | Worst mAP | Gain |\n|---|---|---:|---|---:|---:|\n");
        for (String f : feats) {
            Score bs = null, ws = null;
            for (Score s : scores) {
                if (!s.feature().equals(f)) {
                    continue;
                }
                if (bs == null || s.map() > bs.map()) {
                    bs = s;
                }
                if (ws == null || s.map() < ws.map()) {
                    ws = s;
                }
            }
            sb.append(String.format(Locale.ROOT, "| %s | %s | %.3f | %s | %.3f | %+.1f%% |%n", f, bs.metric(), bs.map(),
                    ws.metric(), ws.map(), 100.0 * (bs.map() - ws.map()) / ws.map()));
        }

        sb.append("\n## 3. Per-class P@10 (each feature with its best metric)\n\n| Class |");
        for (String f : feats) {
            sb.append(' ').append(f).append(" |");
        }
        sb.append("\n|---|");
        sb.append("---:|".repeat(feats.size()));
        sb.append('\n');
        for (String l : labels) {
            sb.append("| ").append(l).append(" |");
            double top = -1;
            for (String f : feats) {
                top = Math.max(top, best.get(f).classP10().get(l));
            }
            for (String f : feats) {
                double v = best.get(f).classP10().get(l);
                String b = Math.round(v * 100) == Math.round(top * 100) ? "**" : "";
                sb.append(String.format(Locale.ROOT, " %s%.2f%s |", b, v, b));
            }
            sb.append('\n');
        }

        sb.append("\n## 4. How different are the results? Top-10 overlap between features\n\n");
        sb.append("Average fraction of the top-10 results two configurations have in common "
                + "(each feature with its best metric).\n\n|  |");
        for (String f : feats) {
            sb.append(' ').append(f).append(" |");
        }
        sb.append("\n|---|").append("---:|".repeat(feats.size())).append('\n');
        for (int i = 0; i < feats.size(); i++) {
            sb.append("| ").append(feats.get(i)).append(" |");
            for (int j = 0; j < feats.size(); j++) {
                sb.append(String.format(Locale.ROOT, " %.2f |", featOverlap[i][j]));
            }
            sb.append('\n');
        }

        sb.append("\n## 5. Top-10 overlap between metrics (feature: ").append(mf).append(")\n\n|  |");
        for (Distance d : metrics) {
            sb.append(' ').append(d.id()).append(" |");
        }
        sb.append("\n|---|").append("---:|".repeat(metrics.size())).append('\n');
        for (int i = 0; i < metrics.size(); i++) {
            sb.append("| ").append(metrics.get(i).id()).append(" |");
            for (int j = 0; j < metrics.size(); j++) {
                sb.append(String.format(Locale.ROOT, " %.2f |", metricOverlap[i][j]));
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
