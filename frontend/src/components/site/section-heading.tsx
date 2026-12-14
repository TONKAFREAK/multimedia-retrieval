import type { ReactNode } from "react";

/** Pixel-font heading followed by a fading dithered rule, as on the dither-kit site. */
export function SectionHeading({
  id,
  children,
  aside,
}: {
  id?: string;
  children: ReactNode;
  aside?: ReactNode;
}) {
  return (
    <div className="mb-6 flex items-center gap-4">
      <h2 id={id} className="shrink-0 font-pixel text-lg leading-tight text-foreground">
        {children}
      </h2>
      <div aria-hidden className="dither-rule min-w-8 flex-1" />
      {aside ? (
        <p className="shrink-0 font-mono text-xs text-muted-foreground max-sm:hidden">{aside}</p>
      ) : null}
    </div>
  );
}
