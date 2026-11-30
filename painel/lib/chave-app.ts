import "server-only";
import { createHash, randomBytes } from "node:crypto";

export function hashChave(chave: string): string {
  return createHash("sha256").update(chave).digest("hex");
}

export function gerarChaveApp(): { chave: string; hash: string } {
  const chave = randomBytes(32).toString("base64url");
  return { chave, hash: hashChave(chave) };
}
