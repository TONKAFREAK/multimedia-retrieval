package mmr;

import mmr.eval.Evaluator;
import mmr.eval.ExampleRenderer;
import mmr.features.FeatureExtractor;
import mmr.features.Features;
import mmr.features.ImageUtil;
import mmr.index.DatasetDownloader;
import mmr.index.DatasetScanner;
import mmr.index.FeatureIndex;
import mmr.index.Indexer;
import mmr.search.SearchEngine;
import mmr.search.SearchResult;
import mmr.similarity.Distance;
import mmr.web.WebServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Command-line entry point. Run without arguments for help.
 */
public final class Main {

    private static final String USAGE = """
            Multimedia Retrieval - content-based image search (Java, no external dependencies)

            Usage: java -jar mmr.jar <command> [options]

            Commands:
              download  [--out data/wang]                Download the Wang/Corel-1K dataset (1000 images, 10 classes)
              index     [--data data/wang] [--index index.bin]
                                                         Extract all features from every image and store them
              query     (--image FILE | --id N) [--feature combined] [--metric chi2] [--k 10] [--compare]
                                                         Ranked similarity search (--compare: every feature side by side)
              evaluate  [--out results] [--k 5] [--no-figures]
                                                         Compare features x metrics (P@10, P@20, mAP) and draw example figures
              serve     [--port 8080] [--host 127.0.0.1] [--results results]
                                                         Start the web UI
              all       [--data data/wang]               download (if needed) + index + evaluate
              info                                       List features and similarity measures

            Common options:
              --index FILE   index file to read/write (default: index.bin)
              --data DIR     dataset folder; for query/serve, overrides the folder stored in the index
            """;

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || args[0].equals("help") || args[0].equals("--help") || args[0].equals("-h")) {
            System.out.println(USAGE);
            return;
        }
        String cmd = args[0].toLowerCase(Locale.ROOT);
        Map<String, String> opt = parse(args);
        try {
            switch (cmd) {
                case "download" -> download(opt);
                case "index" -> index(opt);
                case "query" -> query(opt);
                case "evaluate", "eval" -> evaluate(opt);
                case "serve" -> serve(opt);
                case "all" -> {
                    Path data = Path.of(opt.getOrDefault("data", "data/wang"));
                    if (!Files.isDirectory(data) || DatasetScanner.scan(data).isEmpty()) {
                        download(Map.of("out", data.toString()));
                    }
                    index(opt);
                    evaluate(opt);
                    System.out.println("\nDone. Start the web UI with:  java -jar mmr.jar serve");
                }
                case "info" -> info();
                default -> {
                    System.err.println("Unknown command: " + cmd + "\n");
                    System.out.println(USAGE);
                    System.exit(2);
                }
            }
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(2);
        }
    }

    private static Map<String, String> parse(String[] args) {
        Map<String, String> m = new HashMap<>();
        for (int i = 1; i < args.length; i++) {
            String a = args[i];
            if (!a.startsWith("--")) {
                throw new IllegalArgumentException("Unexpected argument: " + a);
            }
            String key = a.substring(2);
            if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                m.put(key, args[++i]);
            } else {
                m.put(key, "true");
            }
        }
        return m;
    }

    private static Path indexPath(Map<String, String> opt) {
        return Path.of(opt.getOrDefault("index", "index.bin"));
    }

    private static FeatureIndex loadIndex(Map<String, String> opt) throws Exception {
        FeatureIndex idx = FeatureIndex.load(indexPath(opt));
        if (opt.containsKey("data")) {
            idx.setRoot(Path.of(opt.get("data")));
        }
        return idx;
    }

    // ------------------------------------------------------------------ commands

    private static void download(Map<String, String> opt) throws Exception {
        Path out = Path.of(opt.getOrDefault("out", "data/wang"));
        try {
            DatasetDownloader.download(opt.getOrDefault("url", DatasetDownloader.DEFAULT_URL), out);
        } catch (java.io.IOException e) {
            System.err.println("Error: " + e.getMessage());
            System.err.println("Get the dataset manually instead, then index that folder:");
            System.err.println("  git clone https://github.com/BuenoZ/Wang.git");
            System.err.println("  java -jar mmr.jar index --data Wang/img");
            System.exit(1);
        }
    }

    private static void index(Map<String, String> opt) throws Exception {
        Path data = Path.of(opt.getOrDefault("data", "data/wang"));
        FeatureIndex idx = Indexer.build(data);
        Path out = indexPath(opt);
        idx.save(out);
        System.out.printf("Saved index to %s (%.1f MB)%n", out.toAbsolutePath(), Files.size(out) / 1e6);
        System.out.println("Classes: " + idx.labelCounts());
    }

    private static void query(Map<String, String> opt) throws Exception {
        FeatureIndex idx = loadIndex(opt);
        SearchEngine engine = new SearchEngine(idx);
        int k = Integer.parseInt(opt.getOrDefault("k", "10"));
        String queryLabel = null;
        Integer queryId = null;
        Map<String, float[]> prepared = null;

        if (opt.containsKey("id")) {
            queryId = Integer.parseInt(opt.get("id"));
            if (queryId < 0 || queryId >= idx.size()) {
                throw new IllegalArgumentException("--id must be between 0 and " + (idx.size() - 1));
            }
            FeatureIndex.Item it = idx.item(queryId);
            queryLabel = it.label();
            System.out.printf("Query: #%d %s (class %s)%n", it.id(), it.relPath(), it.label());
        } else if (opt.containsKey("image")) {
            Path img = Path.of(opt.get("image"));
            prepared = engine.prepareAll(ImageUtil.load(img));
            System.out.println("Query: " + img.toAbsolutePath());
        } else {
            throw new IllegalArgumentException("query needs --image FILE or --id N");
        }

        Map<String, Distance> configs = new LinkedHashMap<>();
        if (opt.containsKey("compare")) {
            for (String f : idx.featureNames()) {
                configs.put(f, Features.byName(f).isHistogram() ? Distance.CHI_SQUARE : Distance.L1);
            }
        } else {
            String f = Features.byName(opt.getOrDefault("feature", "combined")).name();
            Distance d = Distance.byName(opt.getOrDefault("metric", Features.byName(f).isHistogram() ? "chi2" : "l1"));
            configs.put(f, d);
        }

        for (Map.Entry<String, Distance> c : configs.entrySet()) {
            String f = c.getKey();
            Distance d = c.getValue();
            List<SearchResult> res = queryId != null
                    ? engine.searchById(queryId, f, d, k)
                    : engine.search(prepared.get(f), f, d, k, -1);
            System.out.printf("%n== feature: %s | metric: %s | top %d ==%n", f, d.id(), k);
            System.out.printf("%4s  %10s  %-12s %s%n", "rank", "distance", "class", "file");
            int hits = 0;
            for (SearchResult r : res) {
                boolean rel = r.label().equals(queryLabel);
                if (rel) {
                    hits++;
                }
                System.out.printf(Locale.ROOT, "%4d  %10.4f  %-12s %s%s%n", r.rank(), r.distance(), r.label(),
                        r.relPath(), queryLabel == null ? "" : rel ? "   [relevant]" : "");
            }
            if (queryLabel != null) {
                System.out.printf(Locale.ROOT, "Precision@%d = %d/%d = %.2f%n", k, hits, res.size(), (double) hits / res.size());
            }
        }
    }

    private static void evaluate(Map<String, String> opt) throws Exception {
        FeatureIndex idx = loadIndex(opt);
        Path out = Path.of(opt.getOrDefault("out", "results"));
        Evaluator ev = new Evaluator(idx);
        Map<String, Object> json = ev.runAndWrite(out);
        if (!opt.containsKey("no-figures")) {
            @SuppressWarnings("unchecked")
            Map<String, String> best = (Map<String, String>) json.get("bestMetric");
            int k = Integer.parseInt(opt.getOrDefault("k", "5"));
            List<Path> figs = new ExampleRenderer(idx).renderReportFigures(out.resolve("figures"), best, k);
            System.out.println("Wrote " + figs.size() + " example figures to " + out.resolve("figures"));
        }
    }

    private static void serve(Map<String, String> opt) throws Exception {
        FeatureIndex idx = loadIndex(opt);
        if (!Files.isDirectory(idx.root())) {
            System.err.println("Warning: dataset folder " + idx.root() + " not found; thumbnails will not load. "
                    + "Pass --data <folder> to point at the images.");
        }
        int port = Integer.parseInt(opt.getOrDefault("port", "8080"));
        String host = opt.getOrDefault("host", "127.0.0.1");
        new WebServer(idx, Path.of(opt.getOrDefault("results", "results"))).start(host, port);
    }

    private static void info() {
        System.out.println("Feature representations:");
        for (FeatureExtractor f : Features.all()) {
            System.out.printf("  %-14s %4d dims  %s%n", f.name(), f.dimension(), f.description());
        }
        System.out.println("\nSimilarity measures (smaller = more similar):");
        for (Distance d : Distance.values()) {
            System.out.printf("  %-13s %s%s%n", d.id(), d.description(), d.histogramOnly() ? "  [histograms only]" : "");
        }
    }
}
