# mmr: Multimedia Retrieval and Comparison

**Live site:** http://jlw1a6eqbtkrlxsidipcm8h2.77.90.16.140.sslip.io

A content-based image retrieval system. Pick or upload a photo and get the most visually similar
images from a 1,000-photo collection, ranked by similarity. It compares **5 feature representations ×
5 similarity measures** to show how each choice changes the results.

| Requirement | Where it lives |
|---|---|
| Dataset of multimedia objects | Wang / Corel-1K: 1,000 photos, 10 classes (`backend/…/DatasetDownloader.java`) |
| Extract and store features | Colour histogram, colour layout, LBP texture, edge histogram, fusion → `index.bin` (`backend/src/main/java/mmr/features`, `index`) |
| Similarity queries with ranked results | Exact k-NN over the stored vectors (`search/SearchEngine.java`), on the site and the CLI |
| Compare measures and representations | L1, L2, cosine, χ², intersection × 5 features; P@10, P@20, mAP over 1,000 queries (`eval/Evaluator.java`) |

The approach and the comparative results are written up in **[REPORT.md](REPORT.md)**.

![Feature comparison for one query](docs/figures/features_Elephants.jpg)

## Architecture

```
browser ──► Next.js (port 3000) ──/api, /img──► Java engine (127.0.0.1:8080) ──► index.bin + images
            frontend/                            backend/
```

- **`backend/`**: the retrieval engine in plain Java 17 with no dependencies. Feature extraction,
  binary index, search, evaluation, a CLI, and a JSON API on the JDK's built-in HTTP server.
- **`frontend/`**: Next.js 16 + Tailwind. Charts and buttons are [dither-kit](https://tripwire.sh/dither-kit)
  (vendored, MIT) and icons are [Majesticons](https://majesticons.com) (MIT).
- **`Dockerfile`**: one image. It builds the engine, downloads the dataset, computes the index and
  the evaluation, builds the site, and runs both processes (`start.sh`).

## Run it

### Docker (everything, like the live site)

```bash
docker build -t mmr .
docker run -p 3000:3000 mmr
# open http://localhost:3000
```

### Without Docker

Needs JDK 17+ and Node 20+.

```bash
# 1. engine
cd backend
./build.sh                       # build.bat on Windows
java -jar mmr.jar all            # download dataset, extract features, evaluate (~20 s)
java -jar mmr.jar serve          # API on http://127.0.0.1:8080

# 2. site (second terminal)
cd frontend
npm install
npm run dev                      # http://localhost:3000, proxies /api to the engine
```

### Command line only

```bash
cd backend
java -jar mmr.jar query --image my_photo.jpg --feature combined --metric l1 --k 10
java -jar mmr.jar query --id 850 --compare --k 5      # every feature side by side
java -jar mmr.jar evaluate                            # tables in results/evaluation.md
java -jar mmr.jar info                                # list features and measures
```

## Results at a glance

| Feature | Best measure | P@10 | mAP |
|---|---|---:|---:|
| Edges (HOG-like) | L1 | 0.442 | 0.283 |
| Texture (LBP) | intersection | 0.633 | 0.431 |
| Colour layout | cosine | 0.679 | 0.472 |
| Colour histogram | χ² | 0.715 | 0.505 |
| **Combined** | **L1** | **0.789** | **0.580** |

Random ranking scores 0.10. The full tables, per-class results and discussion are in [REPORT.md](REPORT.md).

## API

| Endpoint | Purpose |
|---|---|
| `GET /api/meta` | features, measures, classes |
| `GET /api/images?label=&n=&seed=` | sample of dataset images |
| `GET /api/search?id=&feature=&metric=&k=` | ranked results for a dataset image |
| `GET /api/compare?id=&k=&metrics=f:m,…` | every feature for the same query |
| `POST /api/upload?feature=&metric=&k=[&mode=compare]` | search with an uploaded image (raw JPEG/PNG/BMP/GIF bytes) |
| `GET /api/evaluation` | evaluation scores (JSON) |
| `GET /img/{id}` | dataset image |

The engine decodes JPEG, PNG, BMP and GIF (Java ImageIO). The website also accepts WebP, AVIF and anything
else your browser can open: it converts the image to PNG (and scales big photos down to 1024 px) before uploading.
