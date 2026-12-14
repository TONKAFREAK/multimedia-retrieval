package mmr.eval;

import mmr.index.FeatureIndex;
import mmr.search.SearchEngine;
import mmr.search.SearchResult;
import mmr.similarity.Distance;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws side-by-side comparison figures (JPEG) for the report: one query image on the left and, per row,
 * the top-k results of one configuration. Green border = same class as the query, red = different class.
 */
public class ExampleRenderer {

    private static final int TW = 150;
    private static final int TH = 112;
    private static final int GAP = 8;
    private static final int LABEL_W = 190;
    private static final int ROW_H = TH + 30;
    private static final Color GOOD = new Color(0x1a9850);
    private static final Color BAD = new Color(0xd73027);

    private final FeatureIndex index;
    private final SearchEngine engine;
    private final Map<Integer, BufferedImage> thumbs = new ConcurrentHashMap<>();

    public ExampleRenderer(FeatureIndex index) {
        this.index = index;
        this.engine = new SearchEngine(index);
    }

    /** A row of the figure: a feature with a metric. */
    public record Config(String feature, Distance metric) {
        public String label() {
            return feature + " / " + metric.id();
        }
    }

    public void render(int queryId, List<Config> rows, int k, String title, Path out) throws IOException {
        FeatureIndex.Item q = index.item(queryId);
        int width = LABEL_W + (k + 1) * (TW + GAP) + GAP + 14;
        int height = 46 + rows.size() * ROW_H + 10;
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, height);
        g.setColor(new Color(0x222222));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g.drawString(title + "   (query: " + q.relPath() + ", class " + q.label() + ")", GAP, 26);

        int x0 = LABEL_W;
        for (int r = 0; r < rows.size(); r++) {
            Config c = rows.get(r);
            int y = 46 + r * ROW_H;
            List<SearchResult> res = engine.searchById(queryId, c.feature(), c.metric(), k);
            long hits = res.stream().filter(s -> s.label().equals(q.label())).count();

            g.setColor(new Color(0x222222));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
            g.drawString(c.feature(), GAP, y + TH / 2 - 8);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
            g.drawString("metric: " + c.metric().id(), GAP, y + TH / 2 + 10);
            g.drawString(String.format(Locale.ROOT, "P@%d = %d/%d", k, hits, k), GAP, y + TH / 2 + 28);

            drawThumb(g, queryId, x0 + GAP, y, new Color(0x2166ac), "query");
            for (int i = 0; i < res.size(); i++) {
                SearchResult s = res.get(i);
                int x = x0 + GAP + (i + 1) * (TW + GAP) + 14;
                boolean ok = s.label().equals(q.label());
                drawThumb(g, s.id(), x, y, ok ? GOOD : BAD,
                        String.format(Locale.ROOT, "#%d %s  d=%.3f", s.rank(), s.label(), s.distance()));
            }
        }
        g.dispose();
        Files.createDirectories(out.toAbsolutePath().getParent());
        writeJpeg(canvas, out);
    }

    /** Figures are photos, so JPEG (quality 0.9) keeps them ~10x smaller than PNG. */
    private static void writeJpeg(BufferedImage img, Path out) throws IOException {
        javax.imageio.ImageWriter w = ImageIO.getImageWritersByFormatName("jpg").next();
        javax.imageio.ImageWriteParam p = w.getDefaultWriteParam();
        p.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
        p.setCompressionQuality(0.9f);
        Files.deleteIfExists(out);
        try (javax.imageio.stream.ImageOutputStream ios = ImageIO.createImageOutputStream(out.toFile())) {
            w.setOutput(ios);
            w.write(null, new javax.imageio.IIOImage(img, null, null), p);
        } finally {
            w.dispose();
        }
    }

    private void drawThumb(Graphics2D g, int id, int x, int y, Color border, String caption) {
        BufferedImage t = thumb(id);
        int dx = x + (TW - t.getWidth()) / 2;
        int dy = y + (TH - t.getHeight()) / 2;
        g.drawImage(t, dx, dy, null);
        g.setColor(border);
        g.setStroke(new BasicStroke(4f));
        g.drawRect(dx - 2, dy - 2, t.getWidth() + 3, t.getHeight() + 3);
        g.setColor(new Color(0x333333));
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        int w = g.getFontMetrics().stringWidth(caption);
        g.drawString(caption, x + Math.max(0, (TW - w) / 2), y + TH + 16);
    }

    private BufferedImage thumb(int id) {
        return thumbs.computeIfAbsent(id, i -> {
            try {
                BufferedImage src = ImageIO.read(index.pathOf(index.item(i)).toFile());
                double s = Math.min((double) TW / src.getWidth(), (double) TH / src.getHeight());
                int w = (int) Math.round(src.getWidth() * s);
                int h = (int) Math.round(src.getHeight() * s);
                BufferedImage t = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = t.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(src, 0, 0, w, h, null);
                g.dispose();
                return t;
            } catch (IOException e) {
                BufferedImage t = new BufferedImage(TW, TH, BufferedImage.TYPE_INT_RGB);
                return t;
            }
        });
    }

    /**
     * Writes the standard set of report figures:
     * one feature-comparison figure per class, plus metric-comparison figures for the colour histogram.
     */
    public List<Path> renderReportFigures(Path outDir, Map<String, String> bestMetric, int k) throws IOException {
        List<Path> written = new ArrayList<>();
        List<Config> featureRows = new ArrayList<>();
        Map<String, String> bm = bestMetric != null ? bestMetric : new LinkedHashMap<>();
        for (String f : index.featureNames()) {
            String m = bm.getOrDefault(f, SearchEngine.compatible(f, Distance.CHI_SQUARE) ? "chi2" : "l1");
            featureRows.add(new Config(f, Distance.byName(m)));
        }
        // pick a representative query per class: the image whose combined-feature vector is closest to the class mean
        Map<String, Integer> reps = representativeQueries("combined");
        for (Map.Entry<String, Integer> e : reps.entrySet()) {
            Path p = outDir.resolve("features_" + safe(e.getKey()) + ".jpg");
            render(e.getValue(), featureRows, k, "Feature comparison", p);
            written.add(p);
        }
        List<Config> metricRows = new ArrayList<>();
        for (Distance d : Distance.values()) {
            metricRows.add(new Config("hsv_hist", d));
        }
        int n = 0;
        for (Map.Entry<String, Integer> e : reps.entrySet()) {
            if (n++ >= 3) {
                break;
            }
            Path p = outDir.resolve("metrics_hsv_hist_" + safe(e.getKey()) + ".jpg");
            render(e.getValue(), metricRows, k, "Metric comparison (hsv_hist)", p);
            written.add(p);
        }
        return written;
    }

    private Map<String, Integer> representativeQueries(String feature) {
        float[][] v = index.store(feature).vectors();
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String label : index.labels()) {
            List<Integer> ids = new ArrayList<>();
            for (FeatureIndex.Item it : index.items()) {
                if (it.label().equals(label)) {
                    ids.add(it.id());
                }
            }
            float[] mean = new float[v[0].length];
            for (int id : ids) {
                for (int d = 0; d < mean.length; d++) {
                    mean[d] += v[id][d] / ids.size();
                }
            }
            int best = ids.get(0);
            double bd = Double.MAX_VALUE;
            for (int id : ids) {
                double dd = Distance.L2.compute(mean, v[id]);
                if (dd < bd) {
                    bd = dd;
                    best = id;
                }
            }
            out.put(label, best);
        }
        return out;
    }

    private static String safe(String s) {
        return s.replaceAll("[^A-Za-z0-9_-]", "_");
    }
}
