"use client";

import { useEffect, useMemo, useState } from "react";
import { SectionHeading } from "@/components/site/section-heading";
import {
  api,
  FEATURE_LABEL,
  METRIC_LABEL,
  type CompareResponse,
  type Evaluation,
  type Hit,
  type Meta,
  type Query,
  type ResultSet,
} from "@/lib/api";
import { QueryPicker } from "./query-picker";
import { ResultCard } from "./result-card";
import { Segmented } from "./segmented";

type View = "ranked" | "compare";

const DEFAULT_FEATURE = "combined";

function defaultMetric(meta: Meta, evaluation: Evaluation | null, feature: string) {
  const best = evaluation?.bestMetric[feature];
  if (best) return best;
  return meta.features.find((f) => f.name === feature)?.histogram ? "chi2" : "l1";
}

/**
 * The interactive part of the site: choose a query (dataset image or upload),
 * a feature representation and a similarity measure, then see ranked results —
 * or every feature side by side for the same query.
 */
export function Workbench({ meta, evaluation }: { meta: Meta; evaluation: Evaluation | null }) {
  const [query, setQuery] = useState<Query | null>(null);
  const [feature, setFeature] = useState(DEFAULT_FEATURE);
  const [metric, setMetric] = useState(() => defaultMetric(meta, evaluation, DEFAULT_FEATURE));
  const [k, setK] = useState(12);
  const [view, setView] = useState<View>("ranked");
  const [ranked, setRanked] = useState<ResultSet | null>(null);
  const [compared, setCompared] = useState<CompareResponse | null>(null);
  // The last request that finished, so loading/error derive from the current request key.
  const [outcome, setOutcome] = useState<{ key: string; error: string | null } | null>(null);

  const featureMeta = meta.features.find((f) => f.name === feature);
  const isHistogram = featureMeta?.histogram ?? true;

  // Each feature compared with its best metric from the evaluation.
  const compareMetrics = useMemo(
    () =>
      Object.fromEntries(meta.features.map((f) => [f.name, defaultMetric(meta, evaluation, f.name)])),
    [meta, evaluation],
  );

  // Release blob URLs of replaced uploads.
  useEffect(() => {
    if (query?.kind !== "upload") return;
    const url = query.previewUrl;
    return () => URL.revokeObjectURL(url);
  }, [query]);

  // Pick a starting query so the page never opens empty.
  useEffect(() => {
    if (query) return;
    api
      .images({ label: "Horses", n: 1, seed: 7 })
      .then((r) => r.images[0] && setQuery((q) => q ?? { kind: "dataset", image: r.images[0] }))
      .catch(() => {});
  }, [query]);

  const queryKey = query ? (query.kind === "dataset" ? `id:${query.image.id}` : `up:${query.previewUrl}`) : null;
  const requestKey = queryKey ? [view, queryKey, feature, metric, k].join("|") : null;
  const loading = requestKey !== null && outcome?.key !== requestKey;
  const error = outcome && outcome.key === requestKey ? outcome.error : null;

  useEffect(() => {
    if (!query || !requestKey) return;
    let cancelled = false;
    const run =
      view === "ranked"
        ? api.search(query, feature, metric, k).then((r) => !cancelled && setRanked(r))
        : api.compare(query, compareMetrics, Math.min(k, 8)).then((r) => !cancelled && setCompared(r));
    run
      .then(() => !cancelled && setOutcome({ key: requestKey, error: null }))
      .catch((e: Error) => !cancelled && setOutcome({ key: requestKey, error: e.message }));
    return () => {
      cancelled = true;
    };
  }, [query, requestKey, feature, metric, k, view, compareMetrics]);

  function chooseFeature(next: string) {
    setFeature(next);
    setMetric(defaultMetric(meta, evaluation, next));
  }

  const selectHit = (hit: Hit) => {
    setQuery({ kind: "dataset", image: { id: hit.id, label: hit.label, path: hit.path } });
    document.getElementById("search")?.scrollIntoView({ block: "start" });
  };

  const hits = ranked?.results ?? [];
  const relevantCount = hits.filter((h) => h.relevant).length;
  const hasLabels = ranked?.precision !== undefined;

  return (
    <section aria-labelledby="search" className="mx-auto max-w-6xl px-5 py-20">
      <SectionHeading id="search" aside="click any result to search with it">
        search
      </SectionHeading>

      <div className="grid gap-8 lg:grid-cols-[19rem_1fr]">
        <aside>
          <QueryPicker classes={Object.keys(meta.classes)} query={query} onQuery={setQuery} />
        </aside>

        <div className="min-w-0">
          <div className="mb-6 flex flex-col gap-4 rounded-lg border bg-card/40 p-4">
            <Segmented
              legend="view"
              value={view}
              onChange={(v) => setView(v as View)}
              options={[
                { value: "ranked", label: "ranked results" },
                { value: "compare", label: "compare all features" },
              ]}
            />
            {view === "ranked" ? (
              <>
                <Segmented
                  legend="feature representation"
                  value={feature}
                  onChange={chooseFeature}
                  options={meta.features.map((f) => ({
                    value: f.name,
                    label: FEATURE_LABEL[f.name] ?? f.name,
                    hint: f.description,
                  }))}
                />
                <Segmented
                  legend="similarity measure"
                  value={metric}
                  onChange={setMetric}
                  options={meta.metrics.map((m) => ({
                    value: m.name,
                    label: METRIC_LABEL[m.name] ?? m.name,
                    disabled: m.histogramOnly && !isHistogram,
                    hint: m.histogramOnly && !isHistogram ? "Only defined for histogram features" : m.description,
                  }))}
                />
                <p className="font-mono text-xs leading-relaxed text-muted-foreground">
                  {featureMeta?.description}
                  {" · "}
                  {meta.metrics.find((m) => m.name === metric)?.description}
                </p>
              </>
            ) : (
              <p className="font-mono text-xs leading-relaxed text-muted-foreground">
                Same query through every feature, each with its best measure from the evaluation.
              </p>
            )}
            <label className="flex items-center gap-3 font-mono text-xs text-muted-foreground">
              results shown
              <input
                type="range"
                min={4}
                max={24}
                step={4}
                value={k}
                onChange={(e) => setK(Number(e.target.value))}
                className="w-40 accent-[var(--primary)]"
              />
              <output className="text-foreground tabular-nums">{view === "compare" ? Math.min(k, 8) : k}</output>
            </label>
          </div>

          <div aria-live="polite" aria-busy={loading}>
            {error ? (
              <p role="alert" className="rounded-lg border border-bad/40 bg-bad/10 p-4 text-sm">
                {error}
              </p>
            ) : view === "ranked" ? (
              <RankedView
                hits={hits}
                loading={loading && !ranked}
                summary={
                  ranked
                    ? hasLabels
                      ? `${relevantCount} of ${hits.length} share the query’s class`
                      : `${hits.length} closest images`
                    : null
                }
                configLabel={ranked ? `${FEATURE_LABEL[ranked.feature]} · ${METRIC_LABEL[ranked.metric]}` : ""}
                onSelect={selectHit}
              />
            ) : (
              <CompareView data={compared} loading={loading && !compared} onSelect={selectHit} />
            )}
          </div>
        </div>
      </div>
    </section>
  );
}

function RankedView({
  hits,
  loading,
  summary,
  configLabel,
  onSelect,
}: {
  hits: Hit[];
  loading: boolean;
  summary: string | null;
  configLabel: string;
  onSelect: (h: Hit) => void;
}) {
  if (loading) return <SkeletonGrid count={12} />;
  if (!hits.length) return <p className="text-sm text-muted-foreground">Choose a query image to see ranked results.</p>;
  return (
    <>
      <div className="mb-3 flex flex-wrap items-baseline justify-between gap-2">
        <p className="text-sm">{summary}</p>
        <p className="font-mono text-xs text-muted-foreground">{configLabel} · smallest distance first</p>
      </div>
      <ol className="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-4">
        {hits.map((h) => (
          <li key={h.id}>
            <ResultCard hit={h} onSelect={onSelect} />
          </li>
        ))}
      </ol>
    </>
  );
}

function CompareView({
  data,
  loading,
  onSelect,
}: {
  data: CompareResponse | null;
  loading: boolean;
  onSelect: (h: Hit) => void;
}) {
  if (loading || !data) return <SkeletonGrid count={8} />;
  return (
    <div className="flex flex-col gap-5">
      {data.rows.map((row) => {
        const good = row.results.filter((r) => r.relevant).length;
        return (
          <div key={row.feature}>
            <div className="mb-2 flex items-baseline justify-between gap-2">
              <p className="text-sm font-medium">
                {FEATURE_LABEL[row.feature] ?? row.feature}
                <span className="ml-2 font-mono text-xs font-normal text-muted-foreground">
                  {METRIC_LABEL[row.metric] ?? row.metric}
                </span>
              </p>
              {row.precision !== undefined ? (
                <p className="font-mono text-xs text-muted-foreground tabular-nums">
                  {good}/{row.results.length} same class
                </p>
              ) : null}
            </div>
            <ol className="grid grid-cols-4 gap-2 sm:grid-cols-8">
              {row.results.map((h) => (
                <li key={h.id}>
                  <ResultCard hit={h} compact onSelect={onSelect} />
                </li>
              ))}
            </ol>
          </div>
        );
      })}
    </div>
  );
}

function SkeletonGrid({ count }: { count: number }) {
  return (
    <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-4" aria-label="Loading results">
      {Array.from({ length: count }, (_, i) => (
        <div key={i} className="aspect-[4/3] animate-pulse rounded-md bg-muted" />
      ))}
    </div>
  );
}
