import { AppShell } from "@/components/app-shell";
import { Approach } from "@/components/site/approach";
import { Hero } from "@/components/site/hero";
import { SiteHeader } from "@/components/site/site-header";
import { REPO_URL } from "@/lib/site";

export default function Home() {
  return (
    <>
      <SiteHeader />
      <main>
        <Hero />
        <AppShell />
        <Approach />
      </main>
      <footer className="border-t">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-3 px-5 py-8 font-mono text-xs text-muted-foreground">
          <p>mmr — multimedia retrieval &amp; comparison</p>
          <p>
            charts by{" "}
            <a className="underline underline-offset-4 hover:text-foreground" href="https://tripwire.sh/dither-kit">
              dither-kit
            </a>{" "}
            · icons by{" "}
            <a className="underline underline-offset-4 hover:text-foreground" href="https://majesticons.com">
              majesticons
            </a>{" "}
            ·{" "}
            <a className="underline underline-offset-4 hover:text-foreground" href={REPO_URL}>
              source
            </a>
          </p>
        </div>
      </footer>
    </>
  );
}
