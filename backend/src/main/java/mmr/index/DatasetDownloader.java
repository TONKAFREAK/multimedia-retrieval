package mmr.index;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Downloads the Wang / Corel-1K benchmark (1,000 JPEG photos, 10 classes x 100) from a public GitHub mirror
 * and unpacks the images into a flat folder. Labels are encoded in the file names ("Horses (12).jpg").
 */
public final class DatasetDownloader {

    public static final String DEFAULT_URL = "https://github.com/BuenoZ/Wang/archive/refs/heads/main.zip";

    private DatasetDownloader() {
    }

    public static int download(String url, Path targetDir) throws IOException, InterruptedException {
        Files.createDirectories(targetDir);
        Path zip = Files.createTempFile("mmr-dataset", ".zip");
        try {
            System.out.println("Downloading " + url + " ...");
            HttpClient client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.ALWAYS)
                    .connectTimeout(Duration.ofSeconds(30))
                    .build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(10)).GET().build();
            HttpResponse<Path> resp = client.send(req, HttpResponse.BodyHandlers.ofFile(zip));
            if (resp.statusCode() != 200) {
                throw new IOException("Download failed: HTTP " + resp.statusCode() + " from " + url);
            }
            System.out.printf("Downloaded %.1f MB, extracting to %s%n", Files.size(zip) / 1e6, targetDir.toAbsolutePath());
            return extractImages(zip, targetDir);
        } finally {
            Files.deleteIfExists(zip);
        }
    }

    /** Extracts every image file in the zip into {@code targetDir} (flattened; only the file name is kept). */
    public static int extractImages(Path zip, Path targetDir) throws IOException {
        Files.createDirectories(targetDir);
        int count = 0;
        try (InputStream fin = Files.newInputStream(zip); ZipInputStream zin = new ZipInputStream(fin)) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                if (e.isDirectory()) {
                    continue;
                }
                String name = e.getName();
                String fileName = name.substring(name.lastIndexOf('/') + 1);
                // only the bare file name is used, so entries cannot escape targetDir
                if (fileName.isEmpty() || fileName.contains("..") || fileName.contains("\\")
                        || !DatasetScanner.isImage(Path.of(fileName))) {
                    continue;
                }
                Files.copy(zin, targetDir.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
                count++;
            }
        }
        System.out.println("Extracted " + count + " images.");
        return count;
    }
}
