import { imageUrl, type Hit } from "@/lib/api";
import { cn } from "@/lib/cn";

/**
 * One ranked result. Relevance (same class as the query) is shown by border
 * colour *and* a text mark, so it doesn't rely on colour alone.
 */
export function ResultCard({
  hit,
  compact = false,
  onSelect,
}: {
  hit: Hit;
  compact?: boolean;
  onSelect: (hit: Hit) => void;
}) {
  const state = hit.relevant === undefined ? "none" : hit.relevant ? "good" : "bad";
  return (
    <button
      type="button"
      onClick={() => onSelect(hit)}
      title={`${hit.label} · ${hit.path} · distance ${hit.distance.toFixed(4)} — click to search with this image`}
      className={cn(
        "group relative block w-full overflow-hidden rounded-md border-2 bg-card text-left transition-transform hover:-translate-y-0.5",
        state === "good" && "border-good/80",
        state === "bad" && "border-bad/80",
        state === "none" && "border-border",
      )}
    >
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img
        src={imageUrl(hit.id)}
        alt={`${hit.label} (rank ${hit.rank})`}
        width={192}
        height={144}
        loading="lazy"
        decoding="async"
        className="aspect-[4/3] w-full object-cover"
      />
      <span className="absolute top-1.5 left-1.5 rounded bg-black/70 px-1.5 font-mono text-[11px] text-white tabular-nums">
        {hit.rank}
      </span>
      <span
        className={cn(
          "flex items-center justify-between gap-2 px-2 font-mono text-muted-foreground",
          compact ? "py-1 text-[10px]" : "py-1.5 text-xs",
        )}
      >
        <span className="flex min-w-0 items-center gap-1 text-foreground">
          {state !== "none" ? (
            <span aria-label={state === "good" ? "same class" : "different class"} className={state === "good" ? "text-good" : "text-bad"}>
              {state === "good" ? "✓" : "✗"}
            </span>
          ) : null}
          <span className="truncate">{hit.label}</span>
        </span>
        {compact ? null : <span className="tabular-nums">{hit.distance.toFixed(3)}</span>}
      </span>
    </button>
  );
}
