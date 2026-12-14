import { CodeIcon } from "@/components/icons";
import { REPO_URL } from "@/lib/site";

const LINKS = [
  { href: "#search", label: "search" },
  { href: "#results", label: "results" },
  { href: "#approach", label: "approach" },
];

export function SiteHeader() {
  return (
    <header className="sticky top-0 z-40 border-b bg-background/80 backdrop-blur-md">
      <div className="mx-auto flex h-14 max-w-6xl items-center gap-3 px-5 sm:gap-6">
        <a href="#top" className="font-pixel text-base text-foreground">
          mmr
        </a>
        <nav aria-label="Sections" className="flex items-center gap-1 font-mono text-xs">
          {LINKS.map((l) => (
            <a
              key={l.href}
              href={l.href}
              className="rounded-md px-2 py-1.5 text-muted-foreground sm:px-2.5 transition-colors hover:bg-accent hover:text-foreground"
            >
              {l.label}
            </a>
          ))}
        </nav>
        <a
          href={REPO_URL}
          target="_blank"
          rel="noreferrer"
          className="ml-auto inline-flex items-center gap-1.5 rounded-md border px-2.5 py-1.5 font-mono text-xs text-muted-foreground transition-colors hover:text-foreground"
        >
          <CodeIcon className="size-3.5" />
          <span className="max-sm:sr-only">source</span>
        </a>
      </div>
    </header>
  );
}
