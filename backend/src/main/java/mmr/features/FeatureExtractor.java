package mmr.features;

import java.awt.image.BufferedImage;

/**
 * Turns an image into a fixed-length numeric feature vector.
 */
public interface FeatureExtractor {

    /** Short identifier used on the command line and in the index file (e.g. "hsv_hist"). */
    String name();

    /** One-line human readable description. */
    String description();

    /** Length of the vectors this extractor produces. */
    int dimension();

    /**
     * True if the vector is a non-negative histogram that sums to 1.
     * Histogram-only distances (chi-square, histogram intersection) are only valid for these.
     */
    boolean isHistogram();

    /**
     * True if the dimensions have very different scales and should be z-score standardised
     * across the dataset before distances are computed (e.g. colour moments).
     */
    default boolean needsStandardization() {
        return false;
    }

    /** Extract the feature vector from an RGB image (already resized by {@link ImageUtil}). */
    float[] extract(BufferedImage image);
}
