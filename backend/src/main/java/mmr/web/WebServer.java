package mmr.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import mmr.features.FeatureExtractor;
import mmr.features.Features;
import mmr.features.ImageUtil;
import mmr.index.FeatureIndex;
import mmr.search.SearchEngine;
import mmr.search.SearchResult;
import mmr.similarity.Distance;
import mmr.util.Json;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Executors;

/**
 * Small local web UI built on the JDK's own HTTP server (no frameworks). Lets you pick or upload a query image,
 * choose a feature and metric, and see ranked results - or compare all features side by side.
 */
public class WebServer {

    private static final int MAX_UPLOAD = 20 * 1024 * 1024;

    private final FeatureIndex index;
    private final SearchEngine engine;
    private final Path resultsDir;

    public WebServer(FeatureIndex index, Path resultsDir) {
        this.index = index;
        this.engine = new SearchEngine(index);
        this.resultsDir = resultsDir;
    }

    public void start(String host, int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/", ex -> handle(ex, this::root));
        server.createContext("/api/meta", ex -> handle(ex, this::meta));
        server.createContext("/api/images", ex -> handle(ex, this::images));
        server.createContext("/api/search", ex -> handle(ex, this::search));
        server.createContext("/api/compare", ex -> handle(ex, this::compare));
        server.createContext("/api/upload", ex -> handle(ex, this::upload));
        server.createContext("/api/evaluation", ex -> handle(ex, this::evaluation));
        server.createContext("/img/", ex -> handle(ex, this::image));
        server.setExecutor(Executors.newFixedThreadPool(Math.max(2, Runtime.getRuntime().availableProcessors())));
        server.start();
        System.out.printf("Web UI running at http://%s:%d/  (Ctrl+C to stop)%n",
                host.equals("0.0.0.0") ? "localhost" : host, port);
    }

    // ------------------------------------------------------------------ plumbing

    @FunctionalInterface
    private interface Handler {
        void run(HttpExchange ex, Map<String, String> q) throws Exception;
    }

    private void handle(HttpExchange ex, Handler h) {
        try (ex) {
            try {
                h.run(ex, query(ex));
            } catch (IllegalArgumentException e) {
                sendJson(ex, 400, Map.of("error", e.getMessage()));
            } catch (Exception e) {
                e.printStackTrace();
                sendJson(ex, 500, Map.of("error", String.valueOf(e.getMessage())));
            }
        } catch (IOException ignored) {
            // client went away
        }
    }

    private static Map<String, String> query(HttpExchange ex) {
        Map<String, String> m = new HashMap<>();
        String raw = ex.getRequestURI().getRawQuery();
        if (raw == null) {
            return m;
        }
        for (String part : raw.split("&")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                m.put(URLDecoder.decode(part.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return m;
    }

    private static void send(HttpExchange ex, int status, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", type.startsWith("image/") ? "max-age=3600" : "no-store");
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }

    private static void sendJson(HttpExchange ex, int status, Object o) throws IOException {
        send(ex, status, "application/json; charset=utf-8", Json.write(o).getBytes(StandardCharsets.UTF_8));
    }

    private static int intParam(Map<String, String> q, String key, int def, int min, int max) {
        String v = q.get(key);
        if (v == null || v.isBlank()) {
            return def;
        }
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(v.trim())));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Parameter '" + key + "' must be a number");
        }
    }

    private int idParam(Map<String, String> q) {
        String v = q.get("id");
        if (v == null) {
            throw new IllegalArgumentException("Missing parameter 'id'");
        }
        int id;
        try {
            id = Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Parameter 'id' must be a number");
        }
        if (id < 0 || id >= index.size()) {
            throw new IllegalArgumentException("No image with id " + id);
        }
        return id;
    }

    // ------------------------------------------------------------------ endpoints

    private void root(HttpExchange ex, Map<String, String> q) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (!path.equals("/") && !path.equals("/index.html")) {
            send(ex, 404, "text/plain", "Not found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        try (InputStream in = WebServer.class.getResourceAsStream("/web/index.html")) {
            if (in == null) {
                throw new IOException("web/index.html missing from classpath - rebuild with the build script");
            }
            send(ex, 200, "text/html; charset=utf-8", in.readAllBytes());
        }
    }

    private void meta(HttpExchange ex, Map<String, String> q) throws IOException {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> feats = new ArrayList<>();
        for (String name : index.featureNames()) {
            FeatureExtractor f = Features.byName(name);
            feats.add(Map.of("name", name, "description", f.description(), "dim", f.dimension(),
                    "histogram", f.isHistogram()));
        }
        List<Object> metrics = new ArrayList<>();
        for (Distance d : Distance.values()) {
            metrics.add(Map.of("name", d.id(), "description", d.description(), "histogramOnly", d.histogramOnly()));
        }
        m.put("features", feats);
        m.put("metrics", metrics);
        m.put("count", index.size());
        m.put("classes", index.labelCounts());
        m.put("datasetRoot", index.root().toString());
        sendJson(ex, 200, m);
    }

    private void images(HttpExchange ex, Map<String, String> q) throws IOException {
        String label = q.getOrDefault("label", "");
        int n = intParam(q, "n", 30, 1, 1000);
        long seed = intParam(q, "seed", 1, Integer.MIN_VALUE, Integer.MAX_VALUE);
        List<FeatureIndex.Item> pool = new ArrayList<>();
        for (FeatureIndex.Item it : index.items()) {
            if (label.isEmpty() || it.label().equals(label)) {
                pool.add(it);
            }
        }
        Collections.shuffle(pool, new Random(seed));
        List<Object> out = new ArrayList<>();
        for (FeatureIndex.Item it : pool.subList(0, Math.min(n, pool.size()))) {
            out.add(itemJson(it));
        }
        sendJson(ex, 200, Map.of("images", out));
    }

    private void search(HttpExchange ex, Map<String, String> q) throws IOException {
        int id = idParam(q);
        String feature = q.getOrDefault("feature", "combined");
        Distance metric = Distance.byName(q.getOrDefault("metric", "chi2"));
        int k = intParam(q, "k", 12, 1, 100);
        List<SearchResult> res = engine.searchById(id, feature, metric, k);
        sendJson(ex, 200, resultJson(index.item(id).label(), feature, metric, res, itemJson(index.item(id))));
    }

    private void compare(HttpExchange ex, Map<String, String> q) throws IOException {
        int id = idParam(q);
        int k = intParam(q, "k", 8, 1, 50);
        Map<String, Distance> metrics = metricsParam(q);
        List<Object> rows = new ArrayList<>();
        for (Map.Entry<String, Distance> e : metrics.entrySet()) {
            rows.add(resultJson(index.item(id).label(), e.getKey(), e.getValue(),
                    engine.searchById(id, e.getKey(), e.getValue(), k), null));
        }
        sendJson(ex, 200, Map.of("query", itemJson(index.item(id)), "rows", rows));
    }

    private void upload(HttpExchange ex, Map<String, String> q) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            throw new IllegalArgumentException("Use POST with the image bytes as the request body");
        }
        byte[] body;
        try (InputStream in = ex.getRequestBody()) {
            body = in.readNBytes(MAX_UPLOAD + 1);
        }
        if (body.length == 0) {
            throw new IllegalArgumentException("Empty upload");
        }
        if (body.length > MAX_UPLOAD) {
            throw new IllegalArgumentException("Image larger than 20 MB");
        }
        BufferedImage img;
        try {
            img = ImageUtil.decode(body);
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read the uploaded file as an image (use JPG, PNG, BMP or GIF)");
        }
        Map<String, float[]> prepared = engine.prepareAll(img);
        int k = intParam(q, "k", 12, 1, 100);
        if ("compare".equals(q.get("mode"))) {
            List<Object> rows = new ArrayList<>();
            for (Map.Entry<String, Distance> e : metricsParam(q).entrySet()) {
                rows.add(resultJson(null, e.getKey(), e.getValue(),
                        engine.search(prepared.get(e.getKey()), e.getKey(), e.getValue(), Math.min(k, 50), -1), null));
            }
            sendJson(ex, 200, Map.of("rows", rows));
        } else {
            String feature = q.getOrDefault("feature", "combined");
            Distance metric = Distance.byName(q.getOrDefault("metric", "chi2"));
            List<SearchResult> res = engine.search(prepared.get(Features.byName(feature).name()), feature, metric, k, -1);
            sendJson(ex, 200, resultJson(null, feature, metric, res, null));
        }
    }

    private void evaluation(HttpExchange ex, Map<String, String> q) throws IOException {
        Path f = resultsDir.resolve("evaluation.json");
        if (Files.exists(f)) {
            send(ex, 200, "application/json; charset=utf-8", Files.readAllBytes(f));
        } else {
            sendJson(ex, 200, Map.of("missing", true));
        }
    }

    private void image(HttpExchange ex, Map<String, String> q) throws IOException {
        String rest = ex.getRequestURI().getPath().substring("/img/".length());
        int id;
        try {
            id = Integer.parseInt(rest);
        } catch (NumberFormatException e) {
            send(ex, 404, "text/plain", "Not found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        if (id < 0 || id >= index.size()) {
            send(ex, 404, "text/plain", "Not found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        // only files that are part of the index can be served
        Path p = index.pathOf(index.item(id));
        if (!Files.exists(p)) {
            send(ex, 404, "text/plain", ("Image file missing: " + p).getBytes(StandardCharsets.UTF_8));
            return;
        }
        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
        String type = n.endsWith(".png") ? "image/png" : n.endsWith(".gif") ? "image/gif"
                : n.endsWith(".bmp") ? "image/bmp" : "image/jpeg";
        send(ex, 200, type, Files.readAllBytes(p));
    }

    // ------------------------------------------------------------------ helpers

    /** "metrics=hsv_hist:chi2,lbp:l1" -> map; features missing from the list use a sensible default. */
    private Map<String, Distance> metricsParam(Map<String, String> q) {
        Map<String, String> given = new HashMap<>();
        String raw = q.getOrDefault("metrics", "");
        for (String pair : raw.split(",")) {
            int c = pair.indexOf(':');
            if (c > 0) {
                given.put(pair.substring(0, c).trim(), pair.substring(c + 1).trim());
            }
        }
        Map<String, Distance> out = new LinkedHashMap<>();
        for (String f : index.featureNames()) {
            String m = given.getOrDefault(f, Features.byName(f).isHistogram() ? "chi2" : "l1");
            Distance d = Distance.byName(m);
            SearchEngine.checkCompatible(f, d);
            out.put(f, d);
        }
        return out;
    }

    private Map<String, Object> itemJson(FeatureIndex.Item it) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", it.id());
        m.put("label", it.label());
        m.put("path", it.relPath());
        return m;
    }

    private Map<String, Object> resultJson(String queryLabel, String feature, Distance metric,
                                           List<SearchResult> res, Map<String, Object> query) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (query != null) {
            m.put("query", query);
        }
        m.put("feature", feature);
        m.put("metric", metric.id());
        List<Object> rs = new ArrayList<>();
        int hits = 0;
        for (SearchResult r : res) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("rank", r.rank());
            x.put("id", r.id());
            x.put("label", r.label());
            x.put("path", r.relPath());
            x.put("distance", r.distance());
            boolean rel = queryLabel != null && queryLabel.equals(r.label());
            if (queryLabel != null) {
                x.put("relevant", rel);
            }
            if (rel) {
                hits++;
            }
            rs.add(x);
        }
        m.put("results", rs);
        if (queryLabel != null && !res.isEmpty()) {
            m.put("precision", (double) hits / res.size());
        }
        return m;
    }
}
