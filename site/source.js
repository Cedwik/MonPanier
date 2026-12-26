// Seul endroit qui demande les promotions, par le relais serveur.js.
// Conditions de PrijsProfeet : source citée sur chaque écran, cache de 24 h au plus.
import { lireFiche, lirePromo, requetes, trouver } from "./coeur.js";

const PAGES_MAX = 3; // 300 promotions par recherche

export const dateDuJour = () =>
  new Intl.DateTimeFormat("sv-SE", { timeZone: "Europe/Brussels" }).format(new Date());

async function chercher(q, statut) {
  const lignes = [];
  for (let page = 1; page <= PAGES_MAX; page++) {
    const url = `/api/promos?${new URLSearchParams({ q, statut, page: String(page) })}`;
    const reponse = await fetch(url, { signal: AbortSignal.timeout(20_000) });
    if (!reponse.ok) throw new Error(`réponse ${reponse.status}`);
    const { results, total } = await reponse.json();
    if (!Array.isArray(results)) throw new Error("réponse inattendue");
    lignes.push(...results);
    if (!results.length || lignes.length >= total) break;
  }
  return lignes;
}

/** `dejaLues` évite de reposer la même question pour deux produits d'une même marque. */
export async function promosPour(attente, dejaLues = new Map()) {
  const aujourdhui = dateDuJour();
  const lots = await Promise.all(requetes(attente).flatMap((q) => ["active", "upcoming"].map((statut) => {
    const cle = `${statut}|${q}`;
    if (!dejaLues.has(cle)) dejaLues.set(cle, chercher(q, statut));
    return dejaLues.get(cle);
  })));
  return trouver(attente, lots.flat().map((b) => lirePromo(b, aujourdhui)).filter(Boolean));
}

/** Nom et marque d'un code-barres, ou null si aucun catalogue ne le connaît. */
export async function ficheDuCode(ean) {
  const champs = "product_type=all&fields=product_name_fr,product_name,brands";
  const reponse = await fetch(`https://world.openfoodfacts.org/api/v2/product/${ean}?${champs}`,
    { signal: AbortSignal.timeout(15_000) });
  if (!reponse.ok && reponse.status !== 404) throw new Error(`réponse ${reponse.status}`);
  const { product } = await reponse.json();
  const fiche = product && lireFiche(product);
  if (fiche?.produit) return fiche;
  const [promo] = (await chercher(ean, "active")).filter((l) => l.ean === ean);
  return promo ? { produit: promo.name.slice(0, 80), marque: promo.brand ?? "" } : null;
}
