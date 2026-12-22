import type { Viewport } from "next";
import "./site.css";

export const viewport: Viewport = { themeColor: "#0b0f14", colorScheme: "dark" };

export default function SiteLayout({ children }: { children: React.ReactNode }) {
  return children;
}
