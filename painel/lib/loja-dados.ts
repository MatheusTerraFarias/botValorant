import "server-only";
import { TIPO_SKIN, type Loadout, parseLoadout, parsePosse } from "./colecao";
import { parseCarteira, parseLoja } from "./loja";
import { comSessao, riotGet, riotLoja } from "./riot-cliente";

export const posseDe = async (contaId: string, tipo = TIPO_SKIN) =>
  parsePosse(await comSessao(contaId, (s) => riotGet(s, `store/v1/entitlements/${s.puuid}/${tipo}`)));

/** Loja de agora. Saldo e coleção são enfeite: se falharem, a loja aparece sem eles. */
export async function lojaDe(contaId: string) {
  const [loja, carteira, posse] = await Promise.all([
    comSessao(contaId, riotLoja).then((j) => parseLoja(j, Date.now())),
    comSessao(contaId, (s) => riotGet(s, `store/v1/wallet/${s.puuid}`)).then(parseCarteira, () => null),
    posseDe(contaId).catch(() => new Set<string>()),
  ]);
  return { loja, carteira, posse };
}

/** Skins equipadas; se falhar, cada arma mostra a padrão. */
export const loadoutDe = (contaId: string): Promise<Loadout | null> =>
  comSessao(contaId, (s) => riotGet(s, `personalization/v3/players/${s.puuid}/playerloadout`)).then(parseLoadout, () => null);
