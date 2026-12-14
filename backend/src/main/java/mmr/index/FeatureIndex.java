package mmr.index;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The stored feature database: the list of indexed images plus, for every feature type, one vector per image.
 * Persisted as a single gzip-compressed binary file (default: index.bin).
 */
public final class FeatureIndex {

    private static final String MAGIC = "MMR-INDEX-v1";

    /** One indexed image. {@code id} is its position in the index. */
    public record Item(int id, String relPath, String label) {
    }

    /** All vectors of one feature type, plus optional z-score parameters. */
    public static final class FeatureStore {
        private final String name;
        private final int dim;
        private final float[] mean;  // null when the feature is not standardised
        private final float[] std;
        private final float[][] vectors;

        public FeatureStore(String name, int dim, float[] mean, float[] std, float[][] vectors) {
            this.name = name;
            this.dim = dim;
            this.mean = mean;
            this.std = std;
            this.vectors = vectors;
        }

        public String name() {
            return name;
        }

        public int dim() {
            return dim;
        }

        public float[] vector(int id) {
            return vectors[id];
        }

        public float[][] vectors() {
            return vectors;
        }

        public boolean standardized() {
            return mean != null;
        }

        /** Apply the same standardisation that was applied to the stored vectors to a new query vector. */
        public float[] prepareQuery(float[] raw) {
            if (raw.length != dim) {
                throw new IllegalArgumentException("Query vector for " + name + " has length " + raw.length + ", expected " + dim);
            }
            if (mean == null) {
                return raw;
            }
            float[] out = new float[dim];
            for (int i = 0; i < dim; i++) {
                out[i] = (raw[i] - mean[i]) / std[i];
            }
            return out;
        }

        /** Build a store, computing z-score parameters from the raw vectors if requested. */
        public static FeatureStore build(String name, int dim, float[][] raw, boolean standardize) {
            if (!standardize) {
                return new FeatureStore(name, dim, null, null, raw);
            }
            int n = raw.length;
            float[] mean = new float[dim];
            float[] std = new float[dim];
            for (int d = 0; d < dim; d++) {
                double s = 0;
                for (float[] v : raw) {
                    s += v[d];
                }
                double m = s / Math.max(1, n);
                double ss = 0;
                for (float[] v : raw) {
                    double x = v[d] - m;
                    ss += x * x;
                }
                double sd = Math.sqrt(ss / Math.max(1, n));
                mean[d] = (float) m;
                std[d] = (float) (sd < 1e-8 ? 1.0 : sd);
            }
            FeatureStore tmp = new FeatureStore(name, dim, mean, std, null);
            float[][] out = new float[n][];
            for (int i = 0; i < n; i++) {
                out[i] = tmp.prepareQuery(raw[i]);
            }
            return new FeatureStore(name, dim, mean, std, out);
        }
    }

    private Path root;
    private final List<Item> items;
    private final Map<String, FeatureStore> stores;

    public FeatureIndex(Path root, List<Item> items, Map<String, FeatureStore> stores) {
        this.root = root.toAbsolutePath().normalize();
        this.items = List.copyOf(items);
        this.stores = new LinkedHashMap<>(stores);
    }

    public Path root() {
        return root;
    }

    /** Point the index at a different copy of the dataset (e.g. after moving the project folder). */
    public void setRoot(Path newRoot) {
        this.root = newRoot.toAbsolutePath().normalize();
    }

    public List<Item> items() {
        return items;
    }

    public Item item(int id) {
        return items.get(id);
    }

    public int size() {
        return items.size();
    }

    public Path pathOf(Item it) {
        return root.resolve(it.relPath());
    }

    public FeatureStore store(String feature) {
        FeatureStore s = stores.get(feature);
        if (s == null) {
            throw new IllegalArgumentException("Feature '" + feature + "' is not in this index. Indexed: " + stores.keySet());
        }
        return s;
    }

    public List<String> featureNames() {
        return new ArrayList<>(stores.keySet());
    }

    public List<String> labels() {
        TreeSet<String> s = new TreeSet<>();
        for (Item it : items) {
            s.add(it.label());
        }
        return new ArrayList<>(s);
    }

    public Map<String, Integer> labelCounts() {
        Map<String, Integer> m = new java.util.TreeMap<>();
        for (Item it : items) {
            m.merge(it.label(), 1, Integer::sum);
        }
        return Collections.unmodifiableMap(m);
    }

    // ------------------------------------------------------------------ persistence

    public void save(Path file) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                new GZIPOutputStream(Files.newOutputStream(file), 1 << 16)))) {
            out.writeUTF(MAGIC);
            out.writeUTF(root.toString());
            out.writeInt(items.size());
            for (Item it : items) {
                out.writeUTF(it.relPath());
                out.writeUTF(it.label());
            }
            out.writeInt(stores.size());
            for (FeatureStore s : stores.values()) {
                out.writeUTF(s.name);
                out.writeInt(s.dim);
                out.writeBoolean(s.mean != null);
                if (s.mean != null) {
                    writeFloats(out, s.mean);
                    writeFloats(out, s.std);
                }
                for (float[] v : s.vectors) {
                    writeFloats(out, v);
                }
            }
        }
    }

    public static FeatureIndex load(Path file) throws IOException {
        if (!Files.exists(file)) {
            throw new IOException("Index file not found: " + file.toAbsolutePath() + " (run the 'index' command first)");
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new GZIPInputStream(Files.newInputStream(file), 1 << 16)))) {
            String magic = in.readUTF();
            if (!MAGIC.equals(magic)) {
                throw new IOException("Not an index file (bad header): " + file);
            }
            Path root = Path.of(in.readUTF());
            int n = in.readInt();
            List<Item> items = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                items.add(new Item(i, in.readUTF(), in.readUTF()));
            }
            int nf = in.readInt();
            Map<String, FeatureStore> stores = new LinkedHashMap<>();
            for (int f = 0; f < nf; f++) {
                String name = in.readUTF();
                int dim = in.readInt();
                float[] mean = null;
                float[] std = null;
                if (in.readBoolean()) {
                    mean = readFloats(in, dim);
                    std = readFloats(in, dim);
                }
                float[][] vecs = new float[n][];
                for (int i = 0; i < n; i++) {
                    vecs[i] = readFloats(in, dim);
                }
                stores.put(name, new FeatureStore(name, dim, mean, std, vecs));
            }
            return new FeatureIndex(root, items, stores);
        }
    }

    private static void writeFloats(DataOutputStream out, float[] v) throws IOException {
        for (float x : v) {
            out.writeFloat(x);
        }
    }

    private static float[] readFloats(DataInputStream in, int n) throws IOException {
        float[] v = new float[n];
        for (int i = 0; i < n; i++) {
            v[i] = in.readFloat();
        }
        return v;
    }
}
