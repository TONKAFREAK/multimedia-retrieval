package mmr.index;

import mmr.features.FeatureExtractor;
import mmr.features.Features;
import mmr.features.ImageUtil;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

/**
 * Offline step: scans a dataset folder, extracts every feature from every image (in parallel) and builds a
 * {@link FeatureIndex}.
 */
public final class Indexer {

    private Indexer() {
    }

    public static FeatureIndex build(Path datasetRoot) throws IOException {
        List<DatasetScanner.ImageFile> files = DatasetScanner.scan(datasetRoot);
        if (files.isEmpty()) {
            throw new IOException("No images (jpg/png/bmp/gif) found under " + datasetRoot.toAbsolutePath());
        }
        System.out.printf("Found %d images in %s%n", files.size(), datasetRoot.toAbsolutePath());

        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, float[]>[] extracted = new Map[files.size()];
        AtomicInteger done = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        long t0 = System.nanoTime();

        IntStream.range(0, files.size()).parallel().forEach(i -> {
            DatasetScanner.ImageFile f = files.get(i);
            try {
                BufferedImage img = ImageUtil.load(f.path());
                extracted[i] = Features.extractAll(img);
            } catch (Exception e) {
                failed.incrementAndGet();
                System.err.println("  skipped " + f.relPath() + ": " + e.getMessage());
            }
            int d = done.incrementAndGet();
            if (d % 100 == 0 || d == files.size()) {
                System.out.printf("  extracted %d/%d%n", d, files.size());
            }
        });

        // keep only images that were read successfully; ids are re-numbered densely
        List<FeatureIndex.Item> items = new ArrayList<>();
        List<Integer> keep = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            if (extracted[i] != null) {
                DatasetScanner.ImageFile f = files.get(i);
                items.add(new FeatureIndex.Item(items.size(), f.relPath(), f.label()));
                keep.add(i);
            }
        }

        Map<String, FeatureIndex.FeatureStore> stores = new LinkedHashMap<>();
        for (FeatureExtractor fx : Features.all()) {
            float[][] raw = new float[keep.size()][];
            for (int j = 0; j < keep.size(); j++) {
                raw[j] = extracted[keep.get(j)].get(fx.name());
            }
            stores.put(fx.name(), FeatureIndex.FeatureStore.build(fx.name(), fx.dimension(), raw, fx.needsStandardization()));
        }

        double secs = (System.nanoTime() - t0) / 1e9;
        System.out.printf("Indexed %d images (%d skipped) x %d feature types in %.1f s%n",
                items.size(), failed.get(), stores.size(), secs);
        return new FeatureIndex(datasetRoot, items, stores);
    }
}
