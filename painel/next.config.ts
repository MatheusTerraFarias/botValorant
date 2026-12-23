import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // Só a arte dos mapas pode ser reduzida por aqui (a lista de Pixels do site e do app usa).
  images: { remotePatterns: [{ protocol: "https", hostname: "media.valorant-api.com", pathname: "/maps/**" }] },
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
