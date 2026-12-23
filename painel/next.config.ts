import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // Só estas artes podem ser reduzidas por aqui: mapas (Pixels, no site e no app) e retratos dos agentes (Maestria).
  images: { remotePatterns: ["/maps/**", "/agents/**"].map((pathname) => ({ protocol: "https" as const, hostname: "media.valorant-api.com", pathname })) },
  async redirects() {
    return [{ source: "/login", destination: "/entrar", permanent: false }];
  },
  async headers() {
    return [
      {
        source: "/:path*",
        headers: [
          { key: "X-Frame-Options", value: "DENY" },
          { key: "Content-Security-Policy", value: "frame-ancestors 'none'" },
          { key: "X-Content-Type-Options", value: "nosniff" },
          { key: "Referrer-Policy", value: "same-origin" },
        ],
      },
    ];
  },
};

export default nextConfig;
