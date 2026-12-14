"use client";

import { useEffect, useState } from "react";
import { Workbench } from "@/components/search/workbench";
import { ResultsSection } from "@/components/results/results-section";
import { api, type Evaluation, type Meta } from "@/lib/api";

/** Loads engine metadata + evaluation once, then renders the interactive sections. */
export function AppShell() {
  const [meta, setMeta] = useState<Meta | null>(null);
  const [evaluation, setEvaluation] = useState<Evaluation | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    Promise.all([api.meta(), api.evaluation().catch(() => null)])
      .then(([m, e]) => {
        if (cancelled) return;
        setMeta(m);
        setEvaluation(e);
        setError(null);
      })
      .catch((e: Error) => !cancelled && setError(e.message));
    return () => {
      cancelled = true;
    };
  }, [attempt]);

  if (error) {
    return (
      <div className="mx-auto max-w-6xl px-5 py-20">
        <div role="alert" className="rounded-lg border border-bad/40 bg-bad/10 p-5">
          <p className="font-medium">The retrieval engine isn’t answering.</p>
          <p className="mt-1 text-sm text-muted-foreground">{error}</p>
          <button
            type="button"
            onClick={() => setAttempt((a) => a + 1)}
            className="mt-4 rounded-md border px-3 py-1.5 font-mono text-xs hover:bg-accent"
          >
            try again
          </button>
        </div>
      </div>
    );
  }

  if (!meta) {
    return (
      <div className="mx-auto max-w-6xl px-5 py-20" aria-busy>
        <div className="h-6 w-40 animate-pulse rounded bg-muted" />
        <div className="mt-6 grid grid-cols-2 gap-3 sm:grid-cols-4">
          {Array.from({ length: 8 }, (_, i) => (
            <div key={i} className="aspect-[4/3] animate-pulse rounded-md bg-muted" />
          ))}
        </div>
      </div>
    );
  }

  return (
    <>
      <Workbench meta={meta} evaluation={evaluation} />
      <ResultsSection evaluation={evaluation} />
    </>
  );
}
