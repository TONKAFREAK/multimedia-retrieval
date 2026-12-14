"use client";

import { useId } from "react";
import { cn } from "@/lib/cn";

export type SegmentOption = { value: string; label: string; disabled?: boolean; hint?: string };

/** Accessible single-choice control built on native radio inputs. */
export function Segmented({
  legend,
  options,
  value,
  onChange,
  className,
}: {
  legend: string;
  options: SegmentOption[];
  value: string;
  onChange: (value: string) => void;
  className?: string;
}) {
  const name = useId();
  return (
    <fieldset className={className}>
      <legend className="mb-1.5 font-mono text-[11px] tracking-wider text-muted-foreground uppercase">
        {legend}
      </legend>
      <div className="flex flex-wrap gap-1">
        {options.map((o) => (
          <label
            key={o.value}
            title={o.hint}
            className={cn(
              "relative cursor-pointer rounded-md border px-2.5 py-1.5 font-mono text-xs whitespace-nowrap transition-colors",
              "has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-ring",
              value === o.value
                ? "border-primary/60 bg-primary/15 text-foreground"
                : "text-muted-foreground hover:text-foreground",
              o.disabled && "cursor-not-allowed opacity-35 hover:text-muted-foreground",
            )}
          >
            <input
              type="radio"
              name={name}
              value={o.value}
              checked={value === o.value}
              disabled={o.disabled}
              onChange={() => onChange(o.value)}
              className="sr-only"
            />
            {o.label}
          </label>
        ))}
      </div>
    </fieldset>
  );
}
