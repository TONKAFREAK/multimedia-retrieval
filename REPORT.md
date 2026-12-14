# Multimedia Retrieval and Comparison: Approach and Results

## 1. Goal

Build a working content-based image retrieval (CBIR) system. Given a query image, return the most visually similar
images from a collection, ranked by similarity. Then measure how the choice of **feature representation** and
**similarity measure** changes the results.

## 2. Dataset

**Wang / Corel-1K**: 1,000 JPEG photographs (384×256), 10 classes of 100 each: Africa, Beach, Building, Bus,
Dinosaurs, Elephants, Flowers, Food, Horses, Mountains. It is a standard CBIR benchmark. The class labels serve
only as ground truth for evaluation; the search itself never sees them.

## 3. System design

```
           offline                                         online
 images ─► feature extraction ─► index.bin     query image ─► same extraction ─► compare with every
           (5 extractors, parallel)  (vectors)                                    stored vector ─► top-k
```

1. **Indexing** (`index`): each image is downscaled to at most 256 px on its longest side and passed through every
   feature extractor. All vectors go into one compressed binary file (2.8 MB for 1,000 images; about 4 s on 2 cores).
2. **Querying** (`query` / web UI): the query image is processed by the same extractor. It is compared with every
   stored vector under the chosen distance, and the k smallest distances are returned in order (exact
   brute-force k-NN with a bounded heap; under 1 ms per query at this size). A query from the dataset is left out
   of its own results.
3. **Evaluation** (`evaluate`): every image is used once as a query (leave-one-out, 1,000 queries). A result counts
   as relevant if it is in the query's class. Reported metrics: **P@10**, **P@20** and **mAP** over the full
   ranking. Random ranking would score 0.10.

### Feature representations

| Name | Dims | What it captures |
|---|---:|---|
| `hsv_hist` | 162 | **Colour.** Global HSV histogram (18 hue × 3 saturation × 3 value bins). HSV is used instead of RGB because it separates hue from brightness. |
| `color_moments` | 81 | **Colour + layout.** Mean, standard deviation and skewness of H, S, V in each cell of a 3×3 grid. z-score standardised across the dataset because the three moments have different scales. |
| `lbp` | 236 | **Texture.** Uniform Local Binary Patterns (8 neighbours, radius 1), 59-bin histogram per cell of a 2×2 grid. |
| `edge_hist` | 144 | **Shape / structure.** HOG-like edge orientation histogram: Sobel gradients, 9 orientation bins weighted by magnitude, 4×4 grid, normalised per cell. |
| `combined` | 542 | **Fusion.** `hsv_hist` + `lbp` + `edge_hist` concatenated with equal weights (still a normalised histogram). |

### Similarity measures

| Name | Formula | Notes |
|---|---|---|
| `l1` | Σ\|a−b\| | Manhattan distance |
| `l2` | √Σ(a−b)² | Euclidean distance |
| `cosine` | 1 − a·b / (\|a\|\|b\|) | compares direction, ignores magnitude |
| `chi2` | ½ Σ (a−b)² / (a+b) | weights each bin's difference by its size; histograms only |
| `intersection` | 1 − Σ min(a,b) | histogram overlap; histograms only |

## 4. Results

### 4.1 Overall (best metric per feature, 1,000 leave-one-out queries)

| Feature | Best metric | P@10 | P@20 | mAP |
|---|---|---:|---:|---:|
| `edge_hist` | l1 | 0.442 | 0.399 | 0.283 |
| `lbp` | intersection | 0.633 | 0.581 | 0.431 |
| `color_moments` | cosine | 0.679 | 0.635 | 0.472 |
| `hsv_hist` | chi2 | 0.715 | 0.672 | 0.505 |
| **`combined`** | **l1** | **0.789** | **0.749** | **0.580** |

The full 23-configuration table is in `results/evaluation.md`.

### 4.2 Effect of the similarity measure

| Feature | Best metric (mAP) | Worst metric (mAP) | Gain from best metric |
|---|---|---|---:|
| `hsv_hist` | chi2 (0.505) | l2 (0.365) | +38% |
| `color_moments` | cosine (0.472) | l2 (0.439) | +7% |
| `lbp` | intersection (0.431) | cosine (0.357) | +21% |
| `edge_hist` | l1 (0.283) | l2 (0.248) | +14% |
| `combined` | l1 (0.580) | l2 (0.394) | **+47%** |

### 4.3 Per-class P@10 (best metric per feature)

| Class | hsv_hist | color_moments | lbp | edge_hist | combined |
|---|---:|---:|---:|---:|---:|
| Africa | 0.82 | 0.56 | 0.55 | 0.15 | **0.83** |
| Beach | 0.38 | 0.46 | 0.39 | 0.50 | **0.51** |
| Building | 0.63 | 0.45 | 0.44 | 0.30 | **0.66** |
| Bus | 0.79 | 0.84 | 0.88 | 0.89 | **0.95** |
| Dinosaurs | 0.98 | **1.00** | 0.99 | 0.57 | **1.00** |
| Elephants | 0.59 | 0.59 | 0.49 | 0.45 | **0.72** |
| Flowers | 0.85 | 0.81 | 0.85 | 0.38 | **0.95** |
| Food | 0.75 | 0.61 | 0.53 | 0.19 | **0.81** |
| Horses | 0.97 | 0.94 | 0.88 | 0.81 | **0.99** |
| Mountains | 0.39 | **0.54** | 0.33 | 0.16 | 0.49 |

### 4.4 Do different features find different images?

Average share of top-10 results that two features have in common (each with its best metric):
`hsv_hist`/`edge_hist` **0.07**, `hsv_hist`/`lbp` 0.12, `lbp`/`edge_hist` 0.16, `hsv_hist`/`color_moments` 0.24.
The features retrieve mostly **different** images.

## 5. Discussion

1. **Fusion wins clearly.** `combined` beats the best single feature by +0.07 P@10 and +15% mAP, and it is best
   or tied-best in 9 of 10 classes. The overlap numbers (4.4) explain why: colour, texture and edges make
   different mistakes, so combining them removes errors that any one of them makes alone.

2. **Colour is the strongest single cue on this dataset.** Many classes have a characteristic palette: horses on
   green grass, dinosaurs on plain backgrounds, warm-toned Africa photos. Edges alone are weak overall (0.44),
   but they are the best single feature for **Bus** (0.89) and **Beach** (0.50), where structure such as straight
   lines or the horizon matters more than colour.

3. **The metric matters about as much as the feature.** For histogram features, Euclidean (L2) is always worst.
   It squares differences, so a few large bins (sky, background) dominate the distance. Bin-wise measures (L1,
   χ², intersection) treat every bin more fairly. χ² goes further by down-weighting differences in heavily
   populated bins. Picking a bad metric costs `combined` 47% of its mAP, putting it below plain colour histograms.
   See `docs/figures/metrics_hsv_hist_Building.jpg`: only L2 lets buses into the top-5 for a building query.

4. **L1 and histogram intersection are equivalent on normalised histograms.** For vectors that each sum to 1,
   1 − Σmin(a,b) = ½ Σ|a−b|. Their scores are identical in every table and their top-10 overlap is 1.00, which
   confirms the implementation. Cosine distance discards magnitude, which hurts sparse histograms but suits
   the standardised colour moments, where it is the best metric. The metric matters less there (only 7%
   spread), because standardisation has already equalised the dimensions.

5. **Failure cases.** Beach and Mountains are the hardest classes (P@10 ≈ 0.5). Both are dominated by blue sky
   and water and get confused with each other. The spatial `color_moments` feature does best on Mountains,
   because it knows the blue is at the top. Elephants and Africa are confused because they share savannah
   colours. These are semantic distinctions that low-level features cannot fully capture.

**Limitations and possible extensions.** All features are hand-crafted. Embeddings from a pretrained CNN or
CLIP model would probably raise precision further and enable text queries, but they need a model download and a
deep-learning runtime (e.g. DJL for Java). The fusion weights are equal and untuned. Brute-force search is exact
and instant for 1,000 images; for millions, an approximate nearest-neighbour index (e.g. HNSW) would be needed.

## 6. Deployment and reproducing the results

The system runs online as a website (link in the README). One Docker image holds two processes:
the Java engine above, serving a small JSON API on an internal port, and a Next.js frontend that
proxies `/api` and `/img` to it. The dataset is downloaded and the index and evaluation are computed
while the image builds, so the deployed site shows exactly the numbers in this report. The site is
hosted on a self-managed Coolify server, built straight from this repository's `Dockerfile`.

To run it yourself:

```bash
docker build -t mmr . && docker run -p 3000:3000 mmr   # then open http://localhost:3000
```

or, without Docker, the engine alone (JDK 17+):

```bash
cd backend && ./build.sh
java -jar mmr.jar all     # download + index + evaluate (≈20 s)
java -jar mmr.jar serve   # simple built-in UI on http://localhost:8080
```

All numbers in this report come from `results/evaluation.md`, produced by `evaluate`. The evaluation
is deterministic: repeated runs give identical scores.

## 7. Use of AI

As the assignment encourages, this project was built with an AI assistant (Claude), which helped with the system
design, Java implementation, web frontend, deployment, evaluation code and this write-up. All results were produced by running the code.
