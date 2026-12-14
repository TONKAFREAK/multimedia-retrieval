import type { NextConfig } from "next";

// The Java retrieval engine runs next to Next.js (same container in production).
// Browser requests to /api/* and /img/* are proxied to it, so the frontend
// never needs to know where the backend lives.
const BACKEND_URL = process.env.BACKEND_URL ?? "http://127.0.0.1:8080";

const nextConfig: NextConfig = {
  output: "standalone",
  poweredByHeader: false,
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  experimental: {
    // allow image uploads up to 10 MB to pass through the proxy
    proxyClientMaxBodySize: "12mb",
  },
  async rewrites() {
    return [
      { source: "/api/:path*", destination: `${BACKEND_URL}/api/:path*` },
      { source: "/img/:path*", destination: `${BACKEND_URL}/img/:path*` },
    ];
  },
};

export default nextConfig;
