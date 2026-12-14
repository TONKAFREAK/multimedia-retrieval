import { SectionHeading } from "@/components/site/section-heading";
import { ExternalIcon } from "@/components/icons";
import { REPO_URL, REPORT_URL } from "@/lib/site";

const STEPS = [
  {
    n: "01",
    title: "dataset",
    body: "Wang / Corel-1K: 1,000 photographs in 10 classes of 100 — Africa, beaches, buildings, buses, dinosaurs, elephants, flowers, food, horses, mountains. Labels are used only to score results.",
  },
  {
    n: "02",
    title: "extract",
    body: "Each image is scaled to 256 px and described five ways. The 1,000 × 5 vectors are stored in one compressed index file, built once when the app is deployed.",
  },
  {
    n: "03",
    title: "query",
    body: "Your image goes through the same extractors, then is compared with every stored vector. The k smallest distances come back in order — exact search, under a millisecond.",
  },
  {
    n: "04",
    title: "compare",
    body: "Every image is used once as the query. Precision@10, @20 and mean average precision are computed for all 23 feature × measure pairs.",
  },
];

const FEATURES = [
  ["Colour histogram", "162", "HSV colours, 18 hue × 3 saturation × 3 value bins. Which colours appear, not where."],
  ["Colour layout", "81", "Mean, spread and skew of H, S, V in a 3 × 3 grid. Keeps rough layout: blue on top, green below."],
  ["Texture (LBP)", "236", "Local binary patterns: each pixel coded by which neighbours are brighter. Grain, foliage, fabric."],
  ["Edges (HOG)", "144", "Edge directions weighted by strength in a 4 × 4 grid. Shape and structure."],
  ["Combined", "542", "Colour + texture + edges concatenated with equal weight."],
];

const MEASURES = [
  ["L1", "Σ |a − b|"],
  ["L2", "√ Σ (a − b)²"],
  ["Cosine", "1 − a·b / ‖a‖‖b‖"],
  ["χ²", "½ Σ (a − b)² / (a + b)"],
  ["Intersection", "1 − Σ min(a, b)"],
];

export function Approach() {
  return (
    <section aria-labelledby="approach" className="border-t">
      <div className="mx-auto max-w-6xl px-5 py-20">
        <SectionHeading id="approach" aside="java engine · next.js frontend">
          approach
        </SectionHeading>

        <ol className="grid gap-px overflow-hidden rounded-lg border bg-border sm:grid-cols-2 lg:grid-cols-4">
          {STEPS.map((s) => (
            <li key={s.n} className="bg-background p-5">
              <p className="font-mono text-xs text-muted-foreground">{s.n}</p>
              <h3 className="mt-3 font-pixel text-base">{s.title}</h3>
              <p className="mt-2 text-sm leading-relaxed text-pretty text-muted-foreground">{s.body}</p>
            </li>
          ))}
        </ol>

        <div className="mt-14 grid grid-cols-[minmax(0,1fr)] gap-10 lg:grid-cols-[minmax(0,1.6fr)_minmax(0,1fr)]">
          <div>
            <h3 className="mb-3 font-medium">Feature representations</h3>
            <dl className="divide-y rounded-lg border">
              {FEATURES.map(([name, dims, desc]) => (
                <div key={name} className="grid grid-cols-[9rem_3rem_1fr] gap-3 px-4 py-3 text-sm max-sm:grid-cols-[1fr_3rem]">
                  <dt className="font-medium">{name}</dt>
                  <dd className="font-mono text-xs text-muted-foreground tabular-nums">{dims}d</dd>
                  <dd className="text-pretty text-muted-foreground max-sm:col-span-2">{desc}</dd>
                </div>
              ))}
            </dl>
          </div>
          <div>
            <h3 className="mb-3 font-medium">Similarity measures</h3>
            <dl className="divide-y rounded-lg border">
              {MEASURES.map(([name, formula]) => (
                <div key={name} className="flex items-baseline justify-between gap-4 px-4 py-3 text-sm">
                  <dt className="font-medium">{name}</dt>
                  <dd className="font-mono text-xs text-muted-foreground">{formula}</dd>
                </div>
              ))}
            </dl>
            <p className="mt-3 text-sm text-pretty text-muted-foreground">
              Smaller is more similar for all five. χ² and intersection need histograms, so they skip colour layout.
            </p>
          </div>
        </div>

        <div className="mt-14 flex flex-wrap gap-3">
          <a
            href={REPORT_URL}
            target="_blank"
            rel="noreferrer"
            className="inline-flex items-center gap-2 rounded-md border px-4 py-2 font-mono text-xs text-muted-foreground transition-colors hover:text-foreground"
          >
            full report <ExternalIcon className="size-3.5" />
          </a>
          <a
            href={REPO_URL}
            target="_blank"
            rel="noreferrer"
            className="inline-flex items-center gap-2 rounded-md border px-4 py-2 font-mono text-xs text-muted-foreground transition-colors hover:text-foreground"
          >
            source code &amp; run instructions <ExternalIcon className="size-3.5" />
          </a>
        </div>
      </div>
    </section>
  );
}
