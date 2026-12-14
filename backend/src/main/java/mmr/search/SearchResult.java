package mmr.search;

/** One ranked hit. Rank starts at 1; smaller distance = more similar. */
public record SearchResult(int rank, int id, String relPath, String label, double distance) {
}
