/** Limpa um cookie ssid colado: espaços, "ssid=", aspas e ";" finais. */
export function normalizarSsid(valor: string): string {
  let v = valor.trim();
  v = v.replace(/^ssid=/i, "");
  v = v.replace(/[;\s]+$/, "").trim();
  v = v.replace(/^(["'])(.*)\1$/, "$2");
  return v.trim();
}
