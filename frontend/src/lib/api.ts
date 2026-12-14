// Typed client for the Java retrieval engine (proxied under /api and /img).

export type FeatureMeta = { name: string; description: string; dim: number; histogram: boolean };
export type MetricMeta = { name: string; description: string; histogramOnly: boolean };

export type Meta = {
  features: FeatureMeta[];
  metrics: MetricMeta[];
  count: number;
  classes: Record<string, number>;
};

export type DatasetImage = { id: number; label: string; path: string };

export type Hit = DatasetImage & { rank: number; distance: number; relevant?: boolean };

export type ResultSet = {
  query?: DatasetImage;
  feature: string;
  metric: string;
  results: Hit[];
  precision?: number;
};

export type CompareResponse = { query?: DatasetImage; rows: ResultSet[] };

export type Score = {
  feature: string;
  metric: string;
  p10: number;
  p20: number;
  map: number;
  msPerQuery: number;
  classP10: Record<string, number>;
  classAp: Record<string, number>;
};

export type Evaluation = {
  queries: number;
  classes: string[];
  scores: Score[];
  bestMetric: Record<string, string>;
};

/** A query is either an image already in the dataset or a file the user uploaded. */
export type Query =
  | { kind: "dataset"; image: DatasetImage }
  | { kind: "upload"; file: File; previewUrl: string };

async function getJson<T>(url: string, init?: RequestInit): Promise<T> {
  const res = await fetch(url, init);
  let body: unknown;
  try {
    body = await res.json();
  } catch {
    throw new Error(`The retrieval engine returned an unreadable response (HTTP ${res.status}).`);
  }
  if (!res.ok) {
    const message = (body as { error?: string })?.error;
    throw new Error(message ?? `Request failed (HTTP ${res.status}).`);
  }
  return body as T;
}

export const imageUrl = (id: number) => `/img/${id}`;

export const api = {
  meta: () => getJson<Meta>("/api/meta"),

  evaluation: async (): Promise<Evaluation | null> => {
    const e = await getJson<Evaluation | { missing: true }>("/api/evaluation");
    return "missing" in e ? null : e;
  },

  images: (opts: { label?: string; n?: number; seed?: number }) => {
    const p = new URLSearchParams({
      n: String(opts.n ?? 24),
      seed: String(opts.seed ?? 1),
      label: opts.label ?? "",
    });
    return getJson<{ images: DatasetImage[] }>(`/api/images?${p}`);
  },

  search: (q: Query, feature: string, metric: string, k: number) => {
    const p = new URLSearchParams({ feature, metric, k: String(k) });
    if (q.kind === "dataset") {
      p.set("id", String(q.image.id));
      return getJson<ResultSet>(`/api/search?${p}`);
    }
    return getJson<ResultSet>(`/api/upload?${p}`, { method: "POST", body: q.file });
  },

  compare: (q: Query, metrics: Record<string, string>, k: number) => {
    const p = new URLSearchParams({
      k: String(k),
      metrics: Object.entries(metrics)
        .map(([f, m]) => `${f}:${m}`)
        .join(","),
    });
    if (q.kind === "dataset") {
      p.set("id", String(q.image.id));
      return getJson<CompareResponse>(`/api/compare?${p}`);
    }
    p.set("mode", "compare");
    return getJson<CompareResponse>(`/api/upload?${p}`, { method: "POST", body: q.file });
  },
};

/** Upload limit enforced before sending (the engine rejects anything above 20 MB). */
export const MAX_UPLOAD_BYTES = 10 * 1024 * 1024;

export const FEATURE_LABEL: Record<string, string> = {
  hsv_hist: "Colour histogram",
  color_moments: "Colour layout",
  lbp: "Texture (LBP)",
  edge_hist: "Edges (HOG)",
  combined: "Combined",
};

export const METRIC_LABEL: Record<string, string> = {
  l1: "L1",
  l2: "L2",
  cosine: "Cosine",
  chi2: "χ²",
  intersection: "Intersection",
};
