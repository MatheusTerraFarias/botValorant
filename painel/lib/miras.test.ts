import { readFileSync, writeFileSync } from "node:fs";
import { expect, test } from "vitest";
import { desenho, lerMira, lerPopulares, lerPros, salvasDe } from "./miras";
import { linkDePixel, lerVideos, mapasDePixel, pixelsDe, videosDe, videosPorAgente } from "./pixels";

const asset = (n: string) => readFileSync(new URL(`../../app-android/app/src/main/assets/${n}`, import.meta.url), "utf8").replaceAll("\r", "").trimEnd();
const linhas = (t: string) => t.split("\n").filter((l) => l.trim() && !l.startsWith("#")).length;

test("as listas do site são as mesmas do app (mudou no app? rode com ATUALIZAR=1)", () => {
  const alvo = new URL("./miras-listas.ts", import.meta.url);
  const gerado = `/* Gerado de app-android/app/src/main/assets por miras.test.ts (ATUALIZAR=1). Não edite aqui. */\n` +
    [["PROS", "miras_pros.txt"], ["POPULARES", "miras_populares.txt"], ["VIDEOS", "pixels_videos.txt"]]
      .map(([nome, arq]) => `export const ${nome} = [\n${asset(arq).split("\n").map((l) => `  ${JSON.stringify(l)},\n`).join("")}].join("\\n");\n`).join("");
  if (process.env.ATUALIZAR) writeFileSync(alvo, gerado);
  expect(readFileSync(alvo, "utf8").replaceAll("\r", "") === gerado).toBe(true);
});

test("nenhuma linha das listas é descartada em silêncio", () => {
  expect(lerPros(asset("miras_pros.txt"))).toHaveLength(linhas(asset("miras_pros.txt")));
  expect(lerPopulares(asset("miras_populares.txt"))).toHaveLength(linhas(asset("miras_populares.txt")));
  expect(lerVideos(asset("pixels_videos.txt"))).toHaveLength(linhas(asset("pixels_videos.txt")));
});

test("lê a mira do TenZ e os valores padrão", () => {
  const { principal: p, ads } = lerMira("0;s;1;P;c;5;h;0;m;1;0l;4;0o;2;0a;1;0f;0;1b;0;S;c;4;o;1")!;
  expect(p).toMatchObject({ cor: "00FFFFFF", contorno: false, internas: { comprimento: 4, distancia: 2, mostrar: true }, externas: { mostrar: false } });
  expect(ads).toBeNull();
  expect(desenho(p)).toHaveLength(4);
  expect(lerMira("0;P;c;1;0b;0")!.principal).toMatchObject({ cor: "00FF00FF", contorno: true, opacidadeContorno: 0.5, externas: { opacidade: 0.35, distancia: 10 } });
  expect(lerMira("0;P;c;8;u;112233;0b;0")!.principal.cor).toBe("112233FF");
  expect(lerMira("0;P;u;000000FF;0b;0")!.principal.cor).toBe("FFFFFFFF");
  expect(lerMira("0;P;0l;4;0v;9;0g;1;0o;1")!.principal.internas.vertical).toBe(9);
  expect(lerMira("0;P;0l;4;0v;9;0o;1")!.principal.internas.vertical).toBe(4);
  expect(lerMira("0;p;0;s;1;P;o;1;0l;4;A;o;1;d;1;0l;0")!.ads!.ponto).toBe(true);
});

test("recusa código malformado", () => {
  for (const c of ["", "0;P;c;1; 0b;0", "0;P;c;1;o;1:d;1", "0;P;c;8;u;00022EEFF", "0;P;c;1;0l", "1;P;c;1;0b;0", "0;S;c;1;o;1", "0;P;0l;abc;0b;0", "0;P;0l;Infinity"]) expect(lerMira(c), c).toBeNull();
});

test("vídeos do agente no mapa, com os de todos os mapas no fim", () => {
  const v = lerVideos("*|Sova|ambos|AAAAAAAAAAA|v|Geral|C\nBind|sova|ataque|BBBBBBBBBBB|s|A|C\nBind|Sova|defesa|CCCCCCCCCCC|s|B|C\nBind|Sova|xis|DDDDDDDDDDD|s|B|C\nBind|Sova|ambos|curto|s|B|C");
  expect(videosDe(v, "bind", "Sova", "ataque").map((x) => x.titulo)).toEqual(["A", "Geral"]);
  expect(videosPorAgente(v, "Bind").get("sova")).toBe(3);
  expect(mapasDePixel({ a: { nome: "Bind", splash: "x", faixa: null }, b: { nome: "District", splash: "x", faixa: null }, c: { nome: "Duelo 1", splash: "x", faixa: null } }).map((m) => m.nome)).toEqual(["Bind"]);
});

test("o que está salvo no navegador só volta se for válido", () => {
  expect(salvasDe([{ nome: "x", codigo: "0;P;c;1" }, { nome: "y", codigo: "lixo" }, null, 3])).toEqual([{ nome: "x", codigo: "0;P;c;1" }]);
  expect(salvasDe("lixo")).toEqual([]);
  expect(linkDePixel("javascript:alert(1)")).toBeNull();
  expect(linkDePixel(" https://youtu.be/abc ")).toBe("https://youtu.be/abc");
  const p = { mapa: "Bind", agente: "Sova", lado: "ataque", titulo: "t", link: "" };
  expect(pixelsDe([p, { ...p, link: "javascript:alert(1)" }, { ...p, lado: "x" }, null])).toEqual([p]);
});
