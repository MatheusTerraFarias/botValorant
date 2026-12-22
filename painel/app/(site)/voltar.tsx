"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";

/** Volta para de onde a pessoa veio, na mesma altura da página; quem abriu o link direto vai para [href]. */
export function Voltar({ href }: { href: string }) {
  const router = useRouter();
  return (
    <Link href={href} className="voltar" onClick={(e) => {
      if (e.ctrlKey || e.metaKey || e.shiftKey || history.length < 2) return;
      e.preventDefault();
      router.back();
    }}>Voltar</Link>
  );
}
