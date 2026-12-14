"use client";

import { BarChart } from "@/components/dither-kit/bar-chart";
import { Bar } from "@/components/dither-kit/bar";
import { Legend } from "@/components/dither-kit/legend";
import { RadarChart } from "@/components/dither-kit/radar-chart";
import { Radar } from "@/components/dither-kit/radar";
import { Tooltip } from "@/components/dither-kit/tooltip";
import { XAxis } from "@/components/dither-kit/x-axis";
import { YAxis } from "@/components/dither-kit/y-axis";
import { Grid } from "@/components/dither-kit/grid";
import type { ChartConfig } from "@/components/dither-kit/chart-context";
import { SectionHeading } from "@/components/site/section-heading";
import { FEATURE_LABEL, METRIC_LABEL, type Evaluation, type Score } from "@/lib/api";

const METRIC_COLORS: ChartConfig = {
  l1: { label: "L1", color: "blue" },
  l2: { label: "L2", color: "grey" },
  cosine: { label: "Cosine", color: "purple" },
  chi2: { label: "χ²", color: "green" },
  intersection: { label: "Intersection", color: "orange" },
};

const RADAR_FEATURES: ChartConfig = {
  combined: { label: "Combined", color: "blue" },
  hsv_hist: { label: "Colour", color: "orange" },
  lbp: { label: "Texture", color: "green" },
  edge_hist: { label: "Edges", color: "pink" },
};

const fmt = (v: number) => v.toFixed(3);

// Axis labels short enough not to collide on narrow screens.
const SHORT_LABEL: Record<string, string> = {
  hsv_hist: "Colour",
  color_moments: "Layout",
  lbp: "Texture",
  edge_hist: "Edges",
  combined: "Combined",
};

export function ResultsSection({ evaluation }: { evaluation: Evaluation | null }) {
  return (
    <section aria-labelledby="results" className="border-t">
      <div className="mx-auto max-w-6xl px-5 py-20">
        <SectionHeading
          id="results"
          aside={evaluation ? `${evaluation.queries.toLocaleString()} leave-one-out queries` : undefined}
        >
          results
        </SectionHeading>
        {evaluation ? <ResultsBody evaluation={evaluation} /> : <Missing />}
      </div>
    </section>
  );
}

function Missing() {
  return (
    <p className="text-sm text-muted-foreground">
      The evaluation hasn’t been run on this server yet. Run{" "}
      <code className="font-mono text-foreground">java -jar mmr.jar evaluate</code> and reload.
    </p>
  );
}

function ResultsBody({ evaluation }: { evaluation: Evaluation }) {
  const { scores, bestMetric, classes } = evaluation;
  const best = (f: string) => scores.find((s) => s.feature === f && s.metric === bestMetric[f]) as Score;
  const features = Object.keys(bestMetric);
  const overall = features.map(best).reduce((a, b) => (b.map > a.map ? b : a));
  const singles = features.filter((f) => f !== "combined").map(best);
  const bestSingle = singles.reduce((a, b) => (b.map > a.map ? b : a));
  const random = 1 / classes.length;

  // Bar chart rows: one per feature, one bar per metric (mAP). Metrics that
  // aren't defined for a feature are 0 and noted below the chart.
  const metrics = Object.keys(METRIC_COLORS);
  const barData = features.map((f) => {
    const row: Record<string, string | number> = { feature: SHORT_LABEL[f] ?? f };
    for (const m of metrics) row[m] = scores.find((s) => s.feature === f && s.metric === m)?.map ?? 0;
    return row;
  });

  const radarData = classes.map((c) => {
    const row: Record<string, string | number> = { cls: c };
    for (const f of Object.keys(RADAR_FEATURES)) row[f] = best(f).classP10[c];
    return row;
  });

  const worstForBest = scores
    .filter((s) => s.feature === overall.feature)
    .reduce((a, b) => (b.map < a.map ? b : a));

  return (
    <div className="flex flex-col gap-14">
      <p className="max-w-[68ch] text-pretty text-foreground/85">
        Every image is used once as the query against the other 999. A result counts as correct when it
        belongs to the same class as the query. <strong className="font-medium text-foreground">P@10</strong> is
        the share of correct images in the top 10; <strong className="font-medium text-foreground">mAP</strong>{" "}
        scores the whole ranking. Random ranking would score {random.toFixed(2)}.
      </p>

      <dl className="grid grid-cols-2 gap-px overflow-hidden rounded-lg border bg-border lg:grid-cols-4">
        <Stat
          label="best P@10"
          value={fmt(overall.p10)}
          note={`${FEATURE_LABEL[overall.feature]} · ${METRIC_LABEL[overall.metric]}`}
        />
        <Stat label="best mAP" value={fmt(overall.map)} note={`${(overall.map / random).toFixed(1)}× random`} />
        <Stat
          label="best single feature"
          value={fmt(bestSingle.p10)}
          note={`${FEATURE_LABEL[bestSingle.feature]} · ${METRIC_LABEL[bestSingle.metric]} · P@10`}
        />
        <Stat
          label="cost of a bad measure"
          value={`−${Math.round((1 - worstForBest.map / overall.map) * 100)}%`}
          note={`${FEATURE_LABEL[overall.feature]} mAP with ${METRIC_LABEL[worstForBest.metric]}`}
        />
      </dl>

      <figure>
        <figcaption className="mb-4">
          <p className="font-medium">mAP by feature and similarity measure</p>
          <p className="mt-1 max-w-[68ch] text-sm text-pretty text-muted-foreground">
            The measure matters about as much as the feature. Euclidean (L2) is worst on every histogram because
            a few large bins dominate it. L1 and intersection tie exactly: for histograms that sum to 1, one is
            half the other. χ² and intersection aren’t defined for colour layout, so those bars are empty.
          </p>
        </figcaption>
        <BarChart data={barData} config={METRIC_COLORS} className="h-80 w-full" animate>
          <Grid />
          <XAxis dataKey="feature" />
          <YAxis tickFormatter={(v: number) => v.toFixed(1)} />
          <Legend isClickable />
          <Tooltip labelKey="feature" valueFormatter={(v) => v.toFixed(3)} />
          {metrics.map((m) => (
            <Bar key={m} dataKey={m} variant="gradient" isClickable />
          ))}
        </BarChart>
      </figure>

      <div className="grid grid-cols-[minmax(0,1fr)] gap-10 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)] lg:items-center">
        <figure>
          <figcaption className="mb-4">
            <p className="font-medium">P@10 per class</p>
            <p className="mt-1 text-sm text-pretty text-muted-foreground">
              Each feature with its best measure. Colour carries most classes; edges win on buses; beaches and
              mountains stay hard because both are mostly blue sky and water.
            </p>
          </figcaption>
          <RadarChart data={radarData} config={RADAR_FEATURES} nameKey="cls" className="aspect-square w-full" animate>
            <Legend isClickable align="center" />
            <Tooltip valueFormatter={(v) => v.toFixed(2)} />
            {Object.keys(RADAR_FEATURES).map((f) => (
              <Radar key={f} dataKey={f} variant={f === "combined" ? "gradient" : "hatched"} />
            ))}
          </RadarChart>
        </figure>
        <ScoreTable evaluation={evaluation} />
      </div>
    </div>
  );
}

function Stat({ label, value, note }: { label: string; value: string; note: string }) {
  return (
    <div className="bg-background p-5">
      <dt className="font-mono text-[11px] tracking-wider text-muted-foreground uppercase">{label}</dt>
      <dd className="mt-2 font-pixel text-3xl tabular-nums">{value}</dd>
      <dd className="mt-1 font-mono text-xs text-muted-foreground">{note}</dd>
    </div>
  );
}

function ScoreTable({ evaluation }: { evaluation: Evaluation }) {
  const { scores, bestMetric } = evaluation;
  return (
    <div className="overflow-x-auto rounded-lg border">
      <table className="w-full text-sm">
        <caption className="sr-only">All feature and measure combinations</caption>
        <thead className="font-mono text-[11px] tracking-wider text-muted-foreground uppercase">
          <tr className="border-b">
            <th scope="col" className="px-3 py-2 text-left font-normal">feature</th>
            <th scope="col" className="px-3 py-2 text-left font-normal">measure</th>
            <th scope="col" className="px-3 py-2 text-right font-normal">P@10</th>
            <th scope="col" className="px-3 py-2 text-right font-normal">P@20</th>
            <th scope="col" className="px-3 py-2 text-right font-normal">mAP</th>
          </tr>
        </thead>
        <tbody className="font-mono text-xs tabular-nums">
          {scores.map((s) => {
            const isBest = bestMetric[s.feature] === s.metric;
            return (
              <tr key={`${s.feature}/${s.metric}`} className={isBest ? "bg-primary/10 text-foreground" : "text-muted-foreground"}>
                <td className="px-3 py-1.5">{FEATURE_LABEL[s.feature] ?? s.feature}</td>
                <td className="px-3 py-1.5">
                  {METRIC_LABEL[s.metric] ?? s.metric}
                  {isBest ? <span className="sr-only"> (best for this feature)</span> : null}
                  {isBest ? <span aria-hidden className="ml-1 text-primary">★</span> : null}
                </td>
                <td className="px-3 py-1.5 text-right">{fmt(s.p10)}</td>
                <td className="px-3 py-1.5 text-right">{fmt(s.p20)}</td>
                <td className="px-3 py-1.5 text-right">{fmt(s.map)}</td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
