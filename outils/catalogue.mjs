// Prépare site/donnees/catalogue.json, la liste proposée pendant la saisie.
// À relancer de temps en temps :  node outils/catalogue.mjs [dossier de cache]
// Données : Open Food Facts, Open Beauty Facts et Open Products Facts (licence ODbL), produits vendus en Belgique.
import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { mots, normaliser } from "../site/coeur.js";

const cache = process.argv[2] ?? "/tmp/catalogue";
// Au-delà de la page 10, ces services demandent un compte.
const SOURCES = [["food", 10], ["beauty", 3], ["products", 6]];
const PAUSE = 6500; // ces services demandent 10 recherches par minute au plus
const attendre = (ms) => new Promise((r) => setTimeout(r, ms));
mkdirSync(cache, { recursive: true });

async function page(base, n) {
  const fichier = `${cache}/${base}-${n}.json`;
  if (existsSync(fichier)) return JSON.parse(readFileSync(fichier));
  const url = `https://world.open${base}facts.org/api/v2/search?${new URLSearchParams({
    countries_tags_en: "belgium", sort_by: "unique_scans_n", page_size: "100", page: String(n),
    fields: "product_name_fr,product_name,lang,brands",
  })}`;
  for (let essai = 1; essai <= 6; essai++) {
    await attendre(PAUSE * essai);
    try {
      const r = await fetch(url, { headers: { "User-Agent": "MonPanier/1.1" }, signal: AbortSignal.timeout(60_000) });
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

const majuscule = (s) => s.charAt(0).toLocaleUpperCase("fr") + s.slice(1);
const propre = (s) => (s ?? "").replace(/&quot;|["“”]/g, "").replace(/&amp;/g, "&").replace(/\s+/g, " ").trim();
const criard = (s) => s.length > 4 && s === s.toLocaleUpperCase("fr");

const FORMATS = /\(.*?\)|[®™©]|(\d+\s*x\s*)?\d+([.,]\d+)?\s*(kg|g|gr|mg|ml|cl|dl|l|litres?|pi[eè]ces?|portions?|st)(?![\p{L}\d])/giu;

// Les folders annoncent « Nutella », pas « Ferrero » : le nom du groupe ferait rater la promotion.
const estGroupe = (m) => /^(ferrero|nestle|unilever|henkel|procter|mondelez|l ?oreal|mars|danone|kraft|pepsico|ab inbev|maroc|coke zero|coca cola (services|company))( |$)/
  .test(normaliser(m));

function lireLigne(p) {
  const nom = majuscule(propre(propre(p.product_name_fr || p.product_name).replace(FORMATS, " ")).replace(/[\s,;:/-]+$/, ""));
  // Seuls les noms écrits en alphabet latin et assez courts aident à choisir.
  if (nom.length < 3 || nom.length > 50 || !/^[\p{Script=Latin}\d\s\p{P}\p{S}]+$/u.test(nom)) return;
  const marques = propre(p.brands).split(",").map((m) => m.trim()).filter((m) => m && m.length <= 40);
  if (!marques.length) return;
  const nomNormal = ` ${normaliser(nom)} `;
  // La marque écrite dans le nom d'abord, puis la première qui n'est pas un groupe.
  let marque = marques.find((m) => nomNormal.includes(` ${normaliser(m)} `) && !estGroupe(m))
    ?? marques.find((m) => !estGroupe(m)) ?? "";
  if (nomNormal.trim() === normaliser(marque)) marque = "";
  if (criard(marque) || marque === marque.toLocaleLowerCase("fr")) {
    marque = marque.toLocaleLowerCase("fr").replace(/(^|[\s-])\p{L}/gu, (m) => m.toLocaleUpperCase("fr"));
  }
  noter(criard(nom) ? majuscule(nom.toLocaleLowerCase("fr")) : nom, marque);
}

for (const [base, pages] of SOURCES) {
  for (let n = 1; n <= pages; n++) {
    const produits = await page(base, n);
    produits.forEach(lireLigne);
    if (produits.length < 100) break;
  }
}
writeFileSync(new URL("../site/donnees/catalogue.json", import.meta.url), `[\n${lignes.map((l) => JSON.stringify(l)).join(",\n")}\n]\n`);
console.log(`${lignes.length} produits`);
