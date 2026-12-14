"use client";

import { DitherButton } from "@/components/dither-kit/button";
import { DitherGradient } from "@/components/dither-kit/gradient";
import { ArrowRightIcon } from "@/components/icons";
import { REPORT_URL } from "@/lib/site";

export function Hero() {
  return (
    <section id="top" className="relative isolate overflow-hidden border-b">
      <div aria-hidden className="absolute inset-x-0 bottom-0 -z-10 h-[55%]">
        <DitherGradient from="blue" to="transparent" direction="up" cell={3} opacity={0.42} bloom="low" />
      </div>
      <div className="mx-auto max-w-6xl px-5 pt-20 pb-24 sm:pt-28 sm:pb-32">
        <p className="font-mono text-xs text-muted-foreground">
          content-based image retrieval · query by example
        </p>
        <h1 className="mt-4 font-pixel text-5xl leading-[1.05] tracking-tight text-balance sm:text-7xl">
          multimedia retrieval
        </h1>
        <p className="mt-6 max-w-[60ch] text-base leading-relaxed text-pretty text-foreground/85 sm:text-lg">
          Pick a photo or upload your own. The engine describes every image by its colours,
          textures and edges, then ranks a collection of 1,000 photographs by how close each
          description is to yours — and shows how the choice of description and distance
          changes what comes back.
        </p>
        <div className="mt-10 flex flex-wrap items-center gap-3">
          <DitherButton
            color="blue"
            variant="gradient"
            className="group h-11 px-5 font-mono text-sm"
            onClick={() => document.getElementById("search")?.scrollIntoView()}
          >
            <span className="inline-flex items-center gap-2">
              start searching
              <ArrowRightIcon className="size-4 transition-transform duration-200 group-hover:translate-x-0.5" />
            </span>
          </DitherButton>
          <a
            href={REPORT_URL}
            target="_blank"
            rel="noreferrer"
            className="inline-flex h-11 items-center rounded-md border bg-background/70 px-5 font-mono text-sm text-foreground/80 backdrop-blur-sm transition-colors hover:text-foreground"
          >
            read the report
          </a>
        </div>
        <dl className="mt-16 grid max-w-2xl grid-cols-3 gap-6 font-mono">
          {[
            ["1,000", "images · 10 classes"],
            ["5 × 5", "features × measures"],
            ["< 1 ms", "per ranked query"],
          ].map(([value, label]) => (
            <div key={label}>
              <dt className="sr-only">{label}</dt>
              <dd className="text-2xl text-foreground tabular-nums">{value}</dd>
              <dd className="mt-1 text-xs text-foreground/70">{label}</dd>
            </div>
          ))}
        </dl>
      </div>
    </section>
  );
}
