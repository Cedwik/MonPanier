// Règles de correspondance entre un produit attendu et une promotion.
// Le même comportement existe en Java (android/.../Coeur.java) : tests/cas.json vérifie les deux.

const MOTS_VIDES = new Set(
  "a au aux d de des du en et l la le les un une avec n no nr met van het een the of ou".split(" "),
);

// Les folders belges sont surtout en néerlandais : chaque ligne réunit des mots équivalents.
const EQUIVALENTS = [
  "bio biologique biologisch biologische biologici biologico organic",
  "pate pates pasta", "lait melk", "beurre boter", "fromage kaas", "cafe koffie", "peche peches perzik perziken peach", "citron citroen lemon", "grain grains bonen koffiebonen", "moulu moulue gemalen", "the thee",
  "huile olie", "olive olives olijf olijven olijfolie", "riz rijst", "pain brood",
  "oeuf oeufs ei eieren", "poulet kip kipfilet", "jambon ham", "saumon zalm", "thon tonijn",
  "biere bier", "vin wijn", "eau water", "sucre suiker", "farine bloem", "chocolat chocolade",
  "yaourt yoghurt", "creme room", "pomme pommes appel appels", "banane bananen banaan",
  "tomate tomates tomaat tomaten", "terre aardappel aardappelen", "frites frieten friet",
  "couche couches luier luiers", "lessive wasmiddel", "vaisselle afwasmiddel vaatwas vaatwastabletten",
  "shampooing shampoo", "dentifrice tandpasta", "toilette toiletpapier", "glace ijs roomijs",
  "biscuit biscuits koek koeken koekjes", "jus sap sinaasappelsap", "confiture confituur",
  "miel honing", "viande vlees", "hache gehakt", "crevette crevettes garnalen", "legumes groenten",
  "fraise fraises aardbei aardbeien", "complet complete integrale volkoren", "entier volle",
].map((ligne) => ligne.split(" "));

// Un folder annonce souvent « pasta De Cecco » sans citer chaque forme de pâtes.
const FAMILLES = [
  ["pasta", "spaghetti penne fusilli rigatoni tagliatelle linguine farfalle macaroni lasagne capellini conchiglie orecchiette"],
].map(([famille, membres]) => [famille, new Set(membres.split(" "))]);

const MOTS_DE_GAMME = new Set("assortiment gamme gamma alle tous toutes producten produits".split(" "));
const FAUX_AMIS = new Set(["pindakaas", "halfvolle"]);

export const ENSEIGNES = [
  "Albert Heijn", "Aldi", "Bio-Planet", "Carrefour", "Colruyt",
  "Delhaize", "Intermarché", "Jumbo", "Lidl", "Spar",
];

export const ENSEIGNES_FRANCE = ["Auchan", "Casino", "E.Leclerc", "Franprix", "Monoprix", "Super U"];

export const PAYS = { BE: "Belgique", FR: "France" };

export function normaliser(texte) {
  return String(texte ?? "")
    .normalize("NFD").replace(/[\u0300-\u036f]/g, "")
    .replace(/œ/gi, "oe").toLowerCase()
    .replace(/[^a-z0-9]+/g, " ")
    // « n12 » s'écrit aussi « n° 12 ».
    .replace(/\bn(?=\d)/g, "n ").trim();
}

// La source écrit « albert_heijn_be » pour la Belgique.
export const cleEnseigne = (nom) => normaliser(nom).replace(/ be$/, "").replace(/ /g, "");

export function mots(texte) {
  return normaliser(texte).split(" ").filter((m) => m && !MOTS_VIDES.has(m));
}

const singulier = (m) => (m.length > 3 && m.endsWith("s") ? m.slice(0, -1) : m);

function variantes(mot) {
  return EQUIVALENTS.find((groupe) => groupe.includes(mot) || groupe.includes(singulier(mot))) ?? [mot];
}

function present(mot, motsDuNom) {
  return variantes(mot).some((v) =>
    motsDuNom.some((n) =>
      singulier(n) === singulier(v) ||
      // Mots composés néerlandais : « volkorenbrood » est un « brood ».
      (v.length >= 4 && n.endsWith(v) && !FAUX_AMIS.has(n))));
}

const estNuance = (mot) => /^\d/.test(mot) || variantes(mot)[0] === "bio";

// En France, le relevé porte le nom du magasin : « Carrefour City », « Centre Commercial E.Leclerc ».
const memeEnseigne = (nom, promo) => (promo.pays === "FR"
  ? cleEnseigne(promo.enseigne).includes(cleEnseigne(nom))
  : cleEnseigne(promo.enseigne) === cleEnseigne(nom));

/** Renvoie "exact", "possible" (à vérifier en magasin) ou null. */
export function comparer(attente, promo) {
  if (attente.enseignes?.length && !attente.enseignes.some((e) => memeEnseigne(e, promo))) return null;
  if (attente.prixMax != null && promo.prix != null && promo.prix > attente.prixMax) return null;

  const codes = [sansZeros(attente.ean), sansZeros(promo.ean)];
  if (codes[0] && codes[0] === codes[1]) return "exact";
  const niveau = comparerNoms(attente, promo);
  // Même nom mais autre code : souvent un autre format, à vérifier.
  return niveau && codes[0] && codes[1] ? "possible" : niveau;
}

const sansZeros = (code) => String(code ?? "").replace(/^0+/, "");

function comparerNoms(attente, promo) {
  const nom = mots(`${promo.marque ?? ""} ${promo.nom}`);
  if (promo.bio) nom.push("bio");
  const marque = mots(attente.marque);
  if (!marque.every((m) => nom.some((n) => singulier(n) === singulier(m)))) return null;

  const demandes = mots(attente.produit).filter((m) => !marque.includes(m));
  const absents = demandes.filter((m) => !present(m, nom));
  if (!absents.length) return "exact";

  const importants = absents.filter((m) => !estNuance(m));
  if (!importants.length) return "possible";
  if (!marque.length) return null;
  const annonceGenerale = nom.some((n) => MOTS_DE_GAMME.has(n));
  const memeFamille = importants.every((m) =>
    FAMILLES.some(([famille, membres]) => membres.has(m) && present(famille, nom)));
  // Un nom choisi dans la liste est plus long que celui d'un folder : la moitié des mots suffit pour signaler.
  const total = demandes.filter((m) => !estNuance(m)).length;
  const moitie = importants.length * 2 <= total;
  return annonceGenerale || memeFamille || moitie ? "possible" : null;
}

/** Textes à envoyer à la recherche : la marque si elle est connue, sinon le produit (français puis néerlandais). */
export function requetes(attente) {
  return [attente.ean, ...requetesParNom(attente)].filter(Boolean);
}

function requetesParNom(attente) {
  if (mots(attente.marque).length) return [normaliser(attente.marque)];
  const utiles = mots(attente.produit).filter((m) => !estNuance(m));
  const base = utiles.length ? utiles : mots(attente.produit);
  const traduits = base.map((m) => {
    const groupe = EQUIVALENTS.find((g) => g.includes(m));
    return groupe ? NEERLANDAIS.get(groupe) : m;
  });
  return [...new Set([base.join(" "), traduits.join(" ")])].filter(Boolean);
}

const PREMIER_MOT_NL = new Set((
  "biologisch pasta melk boter kaas koffie thee olie olijf rijst brood eieren kip ham zalm tonijn bier wijn " +
  "water suiker bloem chocolade yoghurt room appel banaan tomaat aardappel frieten luiers wasmiddel " +
  "afwasmiddel shampoo tandpasta toiletpapier ijs koekjes sap confituur honing vlees gehakt garnalen " +
  "groenten aardbeien volkoren volle bonen gemalen perzik citroen").split(" "));
const NEERLANDAIS = new Map(EQUIVALENTS.map((g) => [g, g.find((m) => PREMIER_MOT_NL.has(m)) ?? g[0]]));

const nombre = (v) => (v == null || v === "" || Number.isNaN(Number(v)) ? null : Number(v));
const jour = (v) => (v ? String(v).slice(0, 10) : null);

/** Le prix annoncé est un prix par pièce : il ne vaut souvent que pour plusieurs achats ou avec une carte. */
function condition(brut) {
  const lot = Number(brut.multi_buy_quantity) || (brut.promotion_type === "one_plus_one" ? 2 : 0);
  return [lot > 1 && `par pièce, pour ${lot} achetés`, brut.card_required && `avec la carte ${brut.card_required}`]
    .filter(Boolean).join(", ");
}

/** Convertit une ligne de l'API PrijsProfeet. Renvoie null si ce n'est pas une promotion en cours ou à venir. */
export function lirePromo(brut, aujourdhui) {
  const prix = nombre(brut.price);
  const prixAvant = nombre(brut.original_price);
  const fin = jour(brut.valid_until);
  const debut = jour(brut.valid_from);
  if (fin && fin < aujourdhui) return null;
  const statut = brut.promotion_status;
  const baisse = prix != null && prixAvant != null && prixAvant > prix;
  if (statut ? statut !== "active" && statut !== "upcoming" : !baisse && !brut.promotion_type) return null;
  const reduction = nombre(brut.savings_percentage)
    ?? (baisse ? (1 - prix / prixAvant) * 100 : null);
  // product_id contient la date du relevé : seul base_product_id reste le même d'un jour à l'autre.
  const id = String(brut.base_product_id ?? brut.product_id ?? brut.id ?? `${brut.retailer}-${brut.name}`);
  return {
    cle: `${id}|${fin ?? ""}`,
    nom: String(brut.name ?? ""),
    marque: brut.brand ?? "",
    ean: String(brut.ean ?? ""),
    enseigne: nomEnseigne(brut.retailer),
    pays: "BE",
    ville: "",
    prix,
    prixAvant: baisse ? prixAvant : null,
    reduction: reduction ? Math.round(reduction) : null,
    debut,
    fin,
    aVenir: statut === "upcoming" || Boolean(debut && debut > aujourdhui),
    condition: condition(brut),
    bio: (brut.dietary_tags ?? []).includes("bio"),
    quantite: brut.quantity ? String(brut.quantity) : "",
    lien: /^https:\/\//.test(brut.product_url ?? "") ? brut.product_url : null,
  };
}

export const JOURS_RELEVES = 14;

/** Date au format AAAA-MM-JJ, décalée de quelques jours. */
export function decaler(jour, jours) {
  const d = new Date(`${jour}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + jours);
  return d.toISOString().slice(0, 10);
}

/** Convertit un relevé Open Prices : un prix vu en rayon par un client, sans date de fin connue. */
export function lireReleve(brut) {
  const nom = brut.product?.product_name;
  const lieu = brut.location;
  const prix = nombre(brut.price);
  if (!nom || !lieu || prix == null || !brut.date || brut.currency !== "EUR") return null;
  const prixAvant = nombre(brut.price_without_discount);
  const baisse = prixAvant != null && prixAvant > prix;
  const jourVu = jour(brut.date);
  return {
    cle: `fr-${brut.product_code}-${brut.location_id}|${decaler(jourVu, JOURS_RELEVES)}`,
    nom,
    marque: brut.product.brands ?? "",
    ean: String(brut.product_code ?? ""),
    enseigne: String(lieu.osm_brand || lieu.osm_name || "Magasin"),
    pays: lieu.osm_address_country_code === "BE" ? "BE" : "FR",
    ville: String(lieu.osm_address_city ?? ""),
    prix,
    prixAvant: baisse ? prixAvant : null,
    reduction: baisse ? Math.round((1 - prix / prixAvant) * 100) : null,
    debut: jourVu,
    fin: null,
    aVenir: false,
    condition: { QUANTITY: "pour plusieurs achetés", LOYALTY_PROGRAM: "avec la carte du magasin" }[brut.discount_type] ?? "",
    bio: (brut.product.labels_tags ?? []).includes("en:organic"),
    quantite: String(brut.product.quantity ?? ""),
    lien: null,
  };
}

/** Recherche dans les catalogues français de Bonial : leurs adresses par marque ne se devinent pas à coup sûr. */
export function lienCatalogues(attente, enseigne = "") {
  const quoi = ["site:bonial.fr promo", enseigne, attente.marque || attente.produit].filter(Boolean).join(" ");
  return `https://www.google.com/search?q=${encodeURIComponent(quoi)}`;
}

export function nomEnseigne(cle) {
  return ENSEIGNES.find((e) => cleEnseigne(e) === cleEnseigne(cle)) ?? String(cle ?? "");
}

/** Promotions qui répondent à l'attente, les plus sûres et les plus fortes d'abord. */
export function trouver(attente, promos) {
  const vues = new Set();
  return promos
    .map((promo) => ({ ...promo, niveau: comparer(attente, promo) }))
    .filter((p) => p.niveau && !vues.has(p.cle) && vues.add(p.cle))
    .sort((a, b) =>
      (a.niveau === "exact" ? 0 : 1) - (b.niveau === "exact" ? 0 : 1) ||
      Number(a.aVenir) - Number(b.aVenir) ||
      (b.reduction ?? 0) - (a.reduction ?? 0));
}

const JOURS_NORMAUX = 180;

/** Contenance en grammes, millilitres ou pièces : « 6 x 1,5 l » vaut 9000 ml. null si elle ne se lit pas. */
export function contenance(quantite) {
  const m = /(?:(\d+)\s*[x×*]\s*)?(\d+(?:[.,]\d+)?)\s*(kg|gram|gr|g|ml|cl|dl|liter|litres?|l|stuks?|st|pi[eè]ces?|pcs)(?![a-z])/i.exec(quantite ?? "");
  if (!m) return null;
  const unite = m[3].toLowerCase();
  const [base, facteur] = unite === "kg" ? ["g", 1000] : unite.startsWith("g") ? ["g", 1]
    : unite === "ml" ? ["ml", 1] : unite === "cl" ? ["ml", 10] : unite === "dl" ? ["ml", 100]
      : unite.startsWith("l") ? ["ml", 1000] : ["piece", 1];
  return { base, valeur: (Number(m[1]) || 1) * Number(m[2].replace(",", ".")) * facteur };
}

/**
 * Prix hors promo connus pour ce produit, au même format que les promos (« debut » est le jour où le prix a été vu) :
 * le prix d'avant de chaque promo, les relevés en rayon, et ceux déjà notés depuis six mois.
 */
export function prixNormaux(attente, promos, releves, anciens, aujourdhui) {
  const voulu = { ...attente, prixMax: null };
  const avantPromo = trouver(voulu, promos).filter((p) => p.prixAvant != null)
    .map((p) => ({ ...p, prix: p.prixAvant, debut: p.pays === "FR" ? p.debut : aujourdhui }));
  const enRayon = releves.filter((p) => !attente.enseignes?.length || attente.enseignes.some((e) => memeEnseigne(e, p)))
    .map((p) => ({ ...p, niveau: "exact" }));
  const parMagasin = new Map();
  const limite = decaler(aujourdhui, -JOURS_NORMAUX);
  for (const p of [...anciens, ...avantPromo, ...enRayon]) {
    const cle = [p.pays, p.enseigne, p.ville, p.ean || p.nom].join("|");
    const connu = parMagasin.get(cle);
    if (p.debut >= limite && (!connu || p.debut >= connu.debut)) {
      parMagasin.set(cle, { ...p, prixAvant: null, reduction: null, fin: null, aVenir: false, condition: "", lien: null });
    }
  }
  return [...parMagasin.values()];
}

const MOI = "moi";

/** Le prix normal écrit à la main par l'utilisateur, au format des autres prix normaux. */
export const monPrix = (attente) => (attente.prixNormal == null ? null : {
  cle: MOI, nom: attente.produit, ean: "", enseigne: "", pays: "", ville: "",
  prix: attente.prixNormal, quantite: attente.contenance ?? "", niveau: "exact",
});
export const estMonPrix = (n) => n.cle === MOI;

/** Rien n'a changé dans ce qu'on cherche : les promos et les prix déjà lus restent valables. */
export const memeRecherche = (a, b) => ["produit", "marque", "ean", "prixMax"].every((c) => a[c] === b[c])
  && a.enseignes.join() === b.enseignes.join();

/** Le prix normal le moins cher : pour la même contenance que cette promo, ou au kilo ou au litre sans promo. */
export function moinsCher(normaux, promo = null) {
  if (promo) {
    const voulue = contenance(promo.quantite);
    return normaux.filter((n) => {
      if (memeMagasin(n, promo) && n.ean === promo.ean && n.nom === promo.nom) return true;
      const lue = contenance(n.quantite);
      const egales = voulue && lue && voulue.base === lue.base && Math.abs(voulue.valeur - lue.valeur) < 0.01 * lue.valeur;
      if (estMonPrix(n)) return egales || !voulue || !lue;
      if (promo.ean && n.ean === promo.ean) return egales || !voulue || !lue;
      return egales && n.niveau === "exact" && promo.niveau === "exact";
    }).sort((a, b) => a.prix - b.prix)[0] ?? null;
  }
  const surs = normaux.filter((n) => n.niveau === "exact");
  const moi = surs.find(estMonPrix);
  if (moi && !contenance(moi.quantite)) return moi; // sans contenance, rien à comparer au kilo
  const mesures = surs.filter((n) => contenance(n.quantite));
  const valeur = (n) => (mesures.length ? n.prix / contenance(n.quantite).valeur : n.prix);
  return (mesures.length ? mesures : surs).sort((a, b) => valeur(a) - valeur(b))[0] ?? null;
}

export const memeMagasin = (a, b) => a.pays === b.pays && a.enseigne === b.enseigne && a.ville === b.ville;

/** Prépare le catalogue ([produit, marque] du plus courant au plus rare) pour une recherche à chaque lettre. */
export function indexer(catalogue) {
  return catalogue.map(([produit, marque]) => {
    const nom = normaliser(produit);
    return { produit, marque, nom, mots: `${nom} ${normaliser(marque)}`.trim().split(" ") };
  });
}

/** Entrées dont un mot commence par chacun des mots tapés, dans n'importe quel ordre. */
export function suggerer(index, saisie, limite = 8) {
  const cherche = normaliser(saisie);
  if (cherche.length < 2) return [];
  const debuts = cherche.split(" ");
  const trouves = index.filter((l) => debuts.every((d) => l.mots.some((m) => m.startsWith(d))));
  const enTete = trouves.filter((l) => l.nom.startsWith(cherche));
  return [...new Set([...enTete, ...trouves])].slice(0, limite);
}

/** Les marques du catalogue, sous la même forme, pour le champ Marque. */
export function marquesDe(catalogue) {
  return indexer([...new Set(catalogue.map(([, marque]) => marque))].filter(Boolean).map((m) => [m, ""]));
}

/** Code produit contenu dans un code-barres ou un QR code, ou null. */
export function lireCode(texte) {
  const t = String(texte ?? "").trim();
  // QR code « GS1 Digital Link » (https://…/01/05412345678908) ou Data Matrix (01 suivi de 14 chiffres).
  const code = /^\d{8}$|^\d{12,14}$/.test(t) ? t
    : /\/01\/(\d{8,14})(?!\d)/.exec(t)?.[1] ?? /^(?:\]\w\d)?\(?01\)?(\d{14})/.exec(t)?.[1];
  if (!code) return null;
  const somme = [...code].reverse().reduce((s, c, i) => s + Number(c) * (i % 2 ? 3 : 1), 0);
  if (somme % 10 || !Number(code)) return null;
  return code.length === 14 && code.startsWith("0") ? code.slice(1) : code;
}

const FORMATS = /\(.*?\)|[®™©]|(\d+\s*x\s*)?\d+([.,]\d+)?\s*(kg|g|gr|mg|ml|cl|dl|l|litres?|pi[eè]ces?|portions?|st)(?![\p{L}\d])/giu;

// Les folders annoncent « Nutella », pas « Ferrero » : le nom du groupe ferait rater la promotion.
const GROUPES = /^(ferrero|nestle|unilever|henkel|procter|mondelez|l ?oreal|mars|danone|kraft|pepsico|ab inbev|maroc|coke zero|coca cola (services|company))( |$)/;

const propre = (s) => String(s ?? "").replace(/&quot;|["“”]/g, "").replace(/&amp;/g, "&").replace(/\s+/g, " ").trim();
const majuscule = (s) => s.charAt(0).toLocaleUpperCase("fr") + s.slice(1);
const criard = (s) => s.length > 4 && s === s.toLocaleUpperCase("fr");

/** Nom et marque utilisables, tirés d'une fiche Open Food Facts. */
export function lireFiche(fiche) {
  let produit = propre(propre(fiche.product_name_fr || fiche.product_name).replace(FORMATS, " ")).replace(/[\s,;:/-]+$/, "");
  // Fiche sans nom : la catégorie la plus précise (« Huiles d'olive ») dit déjà ce que c'est.
  if (!produit) {
    produit = propre((fiche.categories_tags_fr ?? []).filter((c) => !/^\w\w:/.test(c)).at(-1)?.replace(FORMATS, " "));
  }
  if (criard(produit)) produit = produit.toLocaleLowerCase("fr");
  produit = majuscule(produit);
  const marques = propre(fiche.brands).split(",").map((m) => m.trim()).filter((m) => m && !GROUPES.test(normaliser(m)));
  const nom = ` ${normaliser(produit)} `;
  // La marque écrite dans le nom d'abord, puis la première.
  let marque = marques.find((m) => nom.includes(` ${normaliser(m)} `)) ?? marques[0] ?? "";
  if (nom.trim() === normaliser(marque)) marque = "";
  if (criard(marque) || marque === marque.toLocaleLowerCase("fr")) {
    marque = marque.toLocaleLowerCase("fr").replace(/(^|[\s-])\p{L}/gu, (m) => m.toLocaleUpperCase("fr"));
  }
  return { produit, marque };
}

/** Liste transportable d'un appareil à l'autre, sans compte ni serveur. */
export function exporter(attentes) {
  const utile = attentes.map(({ produit, marque, ean, prixMax, prixNormal, contenance: taille, enseignes }) =>
    ({ produit, marque, ean, prixMax, prixNormal, contenance: taille, enseignes }));
  const octets = new TextEncoder().encode(JSON.stringify(utile));
  return btoa(String.fromCharCode(...octets)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function importer(texte) {
  const code = /liste=([\w-]+)/.exec(texte)?.[1] ?? texte.trim();
  const octets = Uint8Array.from(atob(code.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));
  const lignes = JSON.parse(new TextDecoder().decode(octets));
  if (!Array.isArray(lignes)) throw new Error("liste illisible");
  return lignes.filter((l) => mots(l?.produit).length).map((l) => ({
    produit: String(l.produit).slice(0, 80),
    marque: String(l.marque ?? "").slice(0, 60),
    ean: lireCode(l.ean) ?? "",
    prixMax: nombre(l.prixMax),
    prixNormal: nombre(l.prixNormal),
    contenance: String(l.contenance ?? "").slice(0, 20),
    enseignes: Array.isArray(l.enseignes) ? l.enseignes.filter((e) => [...ENSEIGNES, ...ENSEIGNES_FRANCE].includes(e)) : [],
  }));
}

export const memeAttente = (a, b) =>
  mots(a.produit).join(" ") === mots(b.produit).join(" ") && mots(a.marque).join(" ") === mots(b.marque).join(" ");
