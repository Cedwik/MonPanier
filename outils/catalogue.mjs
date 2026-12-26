// Prépare site/donnees/catalogue.json, la liste proposée pendant la saisie.
// À relancer de temps en temps :  node outils/catalogue.mjs [dossier de cache]
// Données : Open Food Facts, Open Beauty Facts et Open Products Facts (licence ODbL), produits vendus en Belgique et en France.
import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { lireFiche, mots } from "../site/coeur.js";

const cache = process.argv[2] ?? "/tmp/catalogue";
// Au-delà de la page 10, ces services demandent un compte.
const SOURCES = [["food", 10], ["beauty", 3], ["products", 3]];
const PAUSE = 6500; // ces services demandent 10 recherches par minute au plus
const attendre = (ms) => new Promise((r) => setTimeout(r, ms));
mkdirSync(cache, { recursive: true });

async function page(base, pays, n) {
  const fichier = `${cache}/${base}-${pays}-${n}.json`;
  if (existsSync(fichier)) return JSON.parse(readFileSync(fichier));
  const url = `https://world.open${base}facts.org/api/v2/search?${new URLSearchParams({
    countries_tags_en: pays, sort_by: "unique_scans_n", page_size: "100", page: String(n),
    fields: "product_name_fr,product_name,lang,brands",
  })}`;
  for (let essai = 1; essai <= 6; essai++) {
    await attendre(PAUSE * essai);
    try {
      const r = await fetch(url, { headers: { "User-Agent": "MonPanier/1.5" }, signal: AbortSignal.timeout(60_000) });
      if (r.ok) {
        const { products } = await r.json();
        writeFileSync(fichier, JSON.stringify(products));
        return products;
      }
      console.error(base, n, r.status);
    } catch (e) { console.error(base, n, e.message); }
  }
  throw new Error(`${base} page ${n} : pas de réponse`);
}

// Produits courants sans marque, et marques d'entretien ou d'hygiène peu présentes dans ces catalogues.
const COURANTS = JSON.parse(readFileSync(new URL("./courants.json", import.meta.url)));

const vus = new Set();
const lignes = [];
function noter(produit, marque) {
  const cle = `${mots(produit).sort().join(" ")}|${mots(marque).join(" ")}`;
  if (!mots(produit).length || vus.has(cle)) return;
  vus.add(cle);
  lignes.push([produit, marque]);
}

for (const p of COURANTS.produits) noter(p, "");
for (const [marque, produits] of Object.entries(COURANTS.marques)) for (const p of produits) noter(p, marque);

function lireLigne(p) {
  const { marque, ...fiche } = lireFiche(p);
  const produit = fiche.produit.replace(/\\/g, "").replace(/\p{Extended_Pictographic}/gu, "").replace(/\s+/g, " ").trim();
  // Seuls les noms de marque connue, écrits en alphabet latin et assez courts, aident à choisir.
  if (!p.brands || marque.length > 40 || produit.length < 3 || produit.length > 50) return;
  if (/^[\p{Script=Latin}\d\s\p{P}\p{S}]+$/u.test(produit)) noter(produit, marque);
}

for (const [base, pages] of SOURCES) {
  for (const pays of ["belgium", "france"]) {
    for (let n = 1; n <= pages; n++) {
      const produits = await page(base, pays, n);
      produits.forEach(lireLigne);
      if (produits.length < 100) break;
    }
  }
}
writeFileSync(new URL("../site/donnees/catalogue.json", import.meta.url), `[\n${lignes.map((l) => JSON.stringify(l)).join(",\n")}\n]\n`);
console.log(`${lignes.length} produits`);
