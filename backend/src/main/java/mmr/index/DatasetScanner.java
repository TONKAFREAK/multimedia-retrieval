package mmr.index;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds image files under a dataset folder and works out each image's class label.
 * <ul>
 *   <li>If images sit in sub-folders (dataset/cats/001.jpg) the label is the sub-folder name.</li>
 *   <li>If they sit directly in the root, the label is the file name minus its trailing number,
 *       e.g. "Bus (78).jpg" -&gt; "Bus", "cat_001.png" -&gt; "cat".</li>
 * </ul>
 * Labels are only used to evaluate retrieval quality; searching works without them.
 */
public final class DatasetScanner {

    private static final Set<String> EXTENSIONS = Set.of("jpg", "jpeg", "png", "bmp", "gif");
    private static final Pattern TRAILING_NUMBER = Pattern.compile("^(.*?)[\\s_\\-.]*\\(?\\d+\\)?$");

    public record ImageFile(Path path, String relPath, String label) {
    }

    private DatasetScanner() {
    }

    public static List<ImageFile> scan(Path root) throws IOException {
        if (!Files.isDirectory(root)) {
            throw new IOException("Dataset folder not found: " + root.toAbsolutePath());
        }
        List<Path> files;
        try (Stream<Path> s = Files.walk(root)) {
            files = s.filter(Files::isRegularFile)
                    .filter(DatasetScanner::isImage)
                    .sorted()
                    .toList();
        }
        List<ImageFile> out = new ArrayList<>();
        for (Path p : files) {
            String rel = root.relativize(p).toString().replace('\\', '/');
            out.add(new ImageFile(p, rel, labelFor(root, p)));
        }
        return out;
    }

    static boolean isImage(Path p) {
        String n = p.getFileName().toString();
        int dot = n.lastIndexOf('.');
        return dot > 0 && !n.startsWith(".") && EXTENSIONS.contains(n.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    static String labelFor(Path root, Path file) {
        Path parent = file.getParent();
        if (parent != null && !parent.toAbsolutePath().normalize().equals(root.toAbsolutePath().normalize())) {
            return parent.getFileName().toString();
        }
        String n = file.getFileName().toString();
        int dot = n.lastIndexOf('.');
        String stem = dot > 0 ? n.substring(0, dot) : n;
        Matcher m = TRAILING_NUMBER.matcher(stem);
        String label = m.matches() ? m.group(1).trim() : stem;
        return label.isEmpty() ? "unlabelled" : label;
    }
}
