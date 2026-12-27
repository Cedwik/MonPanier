// Seul endroit qui demande les promotions : PrijsProfeet pour la Belgique, par le relais serveur.js,
// et Open Prices (licence ODbL) pour la France.
// Conditions de PrijsProfeet : source citée sur chaque écran, cache de 24 h au plus.
import { decaler, JOURS_RELEVES, lireFiche, lirePromo, lireReleve, prixNormaux, requetes, trouver } from "./coeur.js";

const PAGES_MAX = 3; // 300 promotions par recherche
const CODES_MAX = 4; // codes-barres dont on cherche le prix hors promo, par produit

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

async function promosBelges(attente, dejaLues) {
  const aujourdhui = dateDuJour();
  const lots = await Promise.all(requetes(attente).flatMap((q) => ["active", "upcoming"].map((statut) => {
    const cle = `${statut}|${q}`;
    if (!dejaLues.has(cle)) dejaLues.set(cle, chercher(q, statut));
    return dejaLues.get(cle);
  })));
  return lots.flat().map((b) => lirePromo(b, aujourdhui));
}

async function lireOpenPrices(parametres) {
  const lignes = [];
  for (let page = 1; page <= PAGES_MAX; page++) {
    const url = `https://prices.openfoodfacts.org/api/v1/prices?${new URLSearchParams({
      ...parametres, currency: "EUR", order_by: "-date", size: "100", page: String(page),
    })}`;
    const reponse = await fetch(url, { signal: AbortSignal.timeout(20_000) });
    if (!reponse.ok) throw new Error(`réponse ${reponse.status}`);
    const { items, pages } = await reponse.json();
    lignes.push(...items);
    if (page >= pages) break;
  }
  return lignes.map(lireReleve).filter(Boolean);
}

/** Prix hors promo vus en rayon pour ces codes-barres. Un simple complément : sans réponse, on s'en passe. */
async function relevesNormaux(codes, pays, dejaLues) {
  const lots = await Promise.allSettled(codes.flatMap((ean) => pays.map((p) => {
    const cle = `normal|${p}|${ean}`;
    if (!dejaLues.has(cle)) {
      dejaLues.set(cle, lireOpenPrices({
        product_code: ean, price_is_discounted: "false", location__osm_address_country_code: p,
        date__gte: decaler(dateDuJour(), -180),
      }));
    }
    return dejaLues.get(cle);
  })));
  return lots.flatMap((l) => (l.status === "fulfilled" ? l.value : []));
}

/** Toutes les promos relevées en France depuis deux semaines : assez peu nombreuses pour être lues d'un coup. */
const relevesFrancais = () => lireOpenPrices({
  price_is_discounted: "true", location__osm_address_country_code: "FR", date__gte: decaler(dateDuJour(), -JOURS_RELEVES),
});

function promosFrancaises(attente, dejaLues) {
  if (!dejaLues.has("FR")) dejaLues.set("FR", relevesFrancais());
  return dejaLues.get("FR");
}

/**
 * Promotions d'un produit dans les pays demandés. Si un pays ne répond pas, ses promos déjà connues restent.
 * `dejaLues` évite de reposer la même question pour deux produits d'une même marque.
 */
export async function promosPour(attente, pays, anciennes, anciensNormaux, dejaLues) {
  const sources = { BE: promosBelges, FR: promosFrancaises };
  const reponses = await Promise.allSettled(pays.map((p) => sources[p](attente, dejaLues)));
  const promos = reponses.flatMap((r, i) =>
    (r.status === "fulfilled" ? r.value : anciennes.filter((p) => p.pays === pays[i]))).filter(Boolean);
  const trouvees = trouver(attente, promos);
  const codes = new Set([attente.ean, ...trouvees.filter((p) => p.niveau === "exact").map((p) => p.ean)].filter(Boolean));
  const releves = await relevesNormaux([...codes].slice(0, CODES_MAX), pays, dejaLues);
  return {
    trouvees,
    normaux: prixNormaux(attente, promos, releves, anciensNormaux, dateDuJour()),
    complet: reponses.every((r) => r.status === "fulfilled"),
  };
}

/** Nom et marque d'un code-barres (nom vide si seule la marque est connue), ou null si aucun catalogue ne le connaît. */
export async function ficheDuCode(ean) {
  const champs = "product_type=all&lc=fr&fields=product_name_fr,product_name,brands,categories_tags_fr";
  const reponse = await fetch(`https://world.openfoodfacts.org/api/v2/product/${ean}?${champs}`,
    { signal: AbortSignal.timeout(15_000) });
  if (!reponse.ok && reponse.status !== 404) throw new Error(`réponse ${reponse.status}`);
  const { product } = await reponse.json();
  const fiche = product && lireFiche(product);
  if (fiche?.produit) return fiche;
  const [promo] = (await chercher(ean, "active")).filter((l) => l.ean === ean);
  if (promo) return { produit: promo.name.slice(0, 80), marque: promo.brand ?? "" };
  return fiche?.marque ? fiche : null;
}
