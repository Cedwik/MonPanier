import { listeDeroulante } from "./choix.js";
import { contenance, ENSEIGNES, ENSEIGNES_FRANCE, estMonPrix, exporter, importer, indexer, lienCatalogues, lireCode, marquesDe, memeAttente, memeMagasin, memeRecherche, moinsCher, monPrix, mots, PAYS, suggerer } from "./coeur.js";
import { scanPossible, scanner } from "./scan.js";
import { dateDuJour, ficheDuCode, promosPour } from "./source.js";

const VERSION = { numero: "1.8", date: "27/12/2026" };
const CLE_LISTE = "monpanier.attentes";
const CLE_PAYS = "monpanier.pays";
const CLE_TAILLE = "monpanier.taille";
const CLE_PROMOS = "monpanier.promos";
const CLE_NORMAUX = "monpanier.normaux";
const FRAICHEUR = 6 * 3600e3; // on relit la source après 6 h
const PEREMPTION = 24 * 3600e3; // conditions de PrijsProfeet : rien d'affiché au-delà de 24 h

const $ = (id) => document.getElementById(id);
const lire = (cle, defaut) => {
  try { return JSON.parse(localStorage.getItem(cle)) ?? defaut; } catch { return defaut; }
};
const ecrire = (cle, valeur) => localStorage.setItem(cle, JSON.stringify(valeur));

const TITRE_AJOUT = $("titre-formulaire").textContent;

let attentes = lire(CLE_LISTE, []);
let promos = lire(CLE_PROMOS, {}); // id -> { quand, trouvees } ou { quand, trouvees, probleme }
let normaux = lire(CLE_NORMAUX, {}); // id -> prix hors promo déjà vus
let pays = lire(CLE_PAYS, Object.keys(PAYS));
let reduite = lire(CLE_TAILLE, "normale") === "reduite";
const ouverts = new Set(); // articles dépliés en taille réduite
let enEdition = null;
let ean = "";
let enCours = false;
let minuterieAnnonce;

const euros = (v) => v.toLocaleString("fr-BE", { style: "currency", currency: "EUR" });
const date = (iso) => new Date(`${iso}T12:00:00`).toLocaleDateString("fr-BE", { day: "numeric", month: "long" });

function el(nom, proprietes = {}, ...enfants) {
  const n = Object.assign(document.createElement(nom), proprietes);
  n.append(...enfants.filter((e) => e != null && e !== "" && e !== false));
  return n;
}

function resultat(attente) {
  const r = promos[attente.id];
  return r && Date.now() - r.quand < PEREMPTION ? r : null;
}

function enregistrer() {
  ecrire(CLE_LISTE, attentes);
  const ids = new Set(attentes.map((a) => a.id));
  const garder = (o) => Object.fromEntries(Object.entries(o).filter(([id]) => ids.has(id)));
  promos = garder(promos);
  normaux = garder(normaux);
  ecrire(CLE_PROMOS, promos);
  ecrire(CLE_NORMAUX, normaux);
}

function prixNormal(a, p) {
  const connus = (normaux[a.id] ?? []).filter((n) => pays.includes(n.pays));
  if (p?.prixAvant != null) connus.push({ ...p, prix: p.prixAvant, debut: p.pays === "FR" ? p.debut : dateDuJour() });
  if (monPrix(a)) connus.push(monPrix(a));
  return moinsCher(connus, p);
}

/** « 1,85 € chez Delhaize », avec la date quand le prix n'est pas du jour. */
function ouNormal(n, promo) {
  if (estMonPrix(n)) return `${euros(n.prix)}, votre prix`;
  const ici = promo && memeMagasin(n, promo);
  return [
    `${euros(n.prix)} ${ici ? "dans ce magasin" : `chez ${n.enseigne}`}`,
    !ici && n.pays === "FR" && [n.ville, "France"].filter(Boolean).join(", "),
    n.debut !== dateDuJour() && `vu le ${date(n.debut)}`,
  ].filter(Boolean).join(", ");
}

/** Le prix normal le moins cher face à cette promo, et ce que la promo fait gagner. */
function dessinerEcart(p, a) {
  const n = prixNormal(a, p);
  if (!n) return el("div", { className: "normal" }, "Prix normal inconnu pour ce format.");
  const ecart = p.prix == null ? null : Math.round((n.prix - p.prix) * 100) / 100;
  return el("div", { className: "normal" },
    `Prix normal le moins cher : ${ouNormal(n, p)}.`,
    ecart != null && el("strong", {}, ecart > 0 ? `La promo est ${euros(ecart)} moins chère.`
      : ecart < 0 ? `La promo est ${euros(-ecart)} plus chère.` : "La promo est au même prix."));
}

function dessinerPromo(p, a) {
  const quand = p.pays === "FR" ? `vu le ${date(p.debut)}${p.ville && ` à ${p.ville}`}` : [p.aVenir && p.debut && `à partir du ${date(p.debut)}`, p.fin && `jusqu'au ${date(p.fin)}`]
    .filter(Boolean).join(", ");
  const avant = [p.prixAvant != null && `au lieu de ${euros(p.prixAvant)}`, p.reduction && `−${p.reduction} %`]
    .filter(Boolean).join(", ");
  return el("li", { className: `promo ${p.niveau} ${p.pays}` },
    el("div", { className: "prix" }, p.prix != null ? euros(p.prix) : "Promo"),
    el("div", {},
      el("strong", {}, p.pays === "FR" ? `${p.enseigne}, France` : p.enseigne),
      el("div", {}, [p.nom, p.quantite].filter(Boolean).join(", ")),
      p.condition && el("div", { className: "condition" }, `Prix ${p.condition}`),
      avant && el("div", { className: "avant" }, avant),
      dessinerEcart(p, a),
      quand && el("div", {}, quand.charAt(0).toUpperCase() + quand.slice(1)),
      p.niveau === "possible" && el("div", { className: "doute" }, "Votre produit n'est pas cité mot pour mot : à vérifier."),
      p.lien && el("a", { href: p.lien, target: "_blank", rel: "noopener" }, "Voir l'offre")));
}

/** Ligne unique de la taille réduite. */
function dessinerResume(a) {
  const r = resultat(a);
  const p = r?.trouvees[0];
  const ouvert = ouverts.has(a.id);
  const normal = prixNormal(a, p);
  const detail = p ? [p.enseigne, p.pays === "FR" && `${p.ville} (France)`.trim(), p.condition, p.aVenir && p.debut && `à partir du ${date(p.debut)}`,
    p.niveau === "possible" && "à vérifier", normal && `prix normal ${euros(normal.prix)}`].filter(Boolean).join(", ")
    : r?.probleme ? "Vérification impossible" : r ? ["Pas de promo pour le moment", normal && `prix normal ${euros(normal.prix)}`].filter(Boolean).join(", ") : a.marque;
  return el("button", {
    type: "button", className: "resume", ariaExpanded: String(ouvert),
    onclick: () => {
      if (!ouverts.delete(a.id)) ouverts.add(a.id);
      dessiner();
      document.querySelector(`[data-id="${a.id}"] .resume`).focus();
    },
  },
  el("span", {}, el("strong", {}, a.produit), el("span", { className: "second" }, detail)),
  p && el("span", { className: `prix-court ${p.niveau} ${p.pays}` }, p.prix != null ? euros(p.prix) : "Promo"));
}

function dessinerAttente(a) {
  const li = el("li", {});
  li.dataset.id = a.id;
  if (reduite) li.append(dessinerResume(a));
  if (!reduite || ouverts.has(a.id)) li.append(...dessinerDetails(a));
  return li;
}

function dessinerDetails(a) {
  const r = resultat(a);
  const details = [
    a.marque,
    a.prixMax != null && `${euros(a.prixMax)} maximum`,
    a.enseignes.length ? a.enseignes.join(", ") : "Toutes enseignes",
  ].filter(Boolean).join(", ");
  // Aucune promo comparable à un prix normal : on montre au moins celui du produit.
  const normal = r && !r.trouvees.some((p) => prixNormal(a, p)) && prixNormal(a);
  const blocs = [
    el("div", { className: "attente" },
      el("div", {},
        el("h3", {}, a.produit),
        el("p", {}, details),
        r && !r.trouvees.length && !r.probleme && el("p", {}, "Pas de promo pour le moment."),
        normal && el("p", {}, `Prix normal le moins cher : ${ouNormal(normal)}${normal.quantite && ` (${normal.quantite})`}.`)),
      el("div", { className: "outils" },
        el("button", { type: "button", className: "discret", ariaLabel: `Modifier ${a.produit}`, onclick: () => modifier(a) }, "Modifier"),
        el("button", { type: "button", className: "discret", ariaLabel: `Retirer ${a.produit}`, onclick: () => demanderRetrait(a) }, "Retirer")))];
  if (r?.trouvees.length) {
    const visibles = r.trouvees.slice(0, 4);
    const ul = el("ul", { className: "promos" }, ...visibles.map((p) => dessinerPromo(p, a)));
    blocs.push(ul);
    const reste = r.trouvees.slice(4);
    if (reste.length) {
      blocs.push(el("button", {
        type: "button", className: "discret reste",
        onclick: (e) => { ul.append(...reste.map((p) => dessinerPromo(p, a))); e.target.remove(); },
      }, reste.length === 1 ? "Voir 1 autre offre" : `Voir ${reste.length} autres offres`));
    }
  }
  const inconnu = r && (r.trouvees.length ? r.trouvees.some((p) => !prixNormal(a, p)) : !normal);
  if (inconnu && a.prixNormal == null) {
    blocs.push(el("button", { type: "button", className: "discret reste", onclick: () => modifier(a, "prix-normal") },
      "Indiquer le prix normal"));
  }
  if (pays.includes("FR")) {
    blocs.push(el("p", { className: "catalogues" },
      el("span", {}, "Catalogues français"),
      ...[["Auchan", "Auchan"], ["E.Leclerc", "E.Leclerc"], ["Tous", ""]].map(([texte, enseigne]) =>
        el("a", { href: lienCatalogues(a, enseigne), target: "_blank", rel: "noopener" }, texte))));
  }
  if (r?.probleme) blocs.push(el("p", { className: "probleme" }, r.probleme));
  return blocs;
}

function rang(a) {
  const premiere = resultat(a)?.trouvees[0];
  return !premiere ? 2 : premiere.niveau === "exact" ? 0 : 1;
}

function dessiner() {
  $("liste").classList.toggle("reduite", reduite);
  $("liste").replaceChildren(...[...attentes].sort((a, b) => rang(a) - rang(b)).map(dessinerAttente));
  $("vide").hidden = attentes.length > 0;
  $("verifier").hidden = attentes.length === 0;
  $("verifier").disabled = enCours;
  const dates = attentes.map((a) => resultat(a)?.quand).filter(Boolean);
  $("etat").textContent = enCours ? "Lecture des promotions…"
    : dates.length ? `Vérifié le ${new Date(Math.min(...dates)).toLocaleString("fr-BE", { day: "numeric", month: "long", hour: "2-digit", minute: "2-digit" })}`
    : "";
}

async function verifier(cibles) {
  if (enCours || !cibles.length) return;
  enCours = true;
  dessiner();
  const dejaLues = new Map();
  // Une à une : la source limite le nombre de demandes par minute.
  for (const a of cibles) {
    const anciennes = resultat(a);
    const { trouvees, normaux: lus, complet } =
      await promosPour(a, pays, anciennes?.trouvees ?? [], normaux[a.id] ?? [], dejaLues);
    normaux[a.id] = lus;
    promos[a.id] = complet ? { quand: Date.now(), trouvees } : {
      quand: anciennes?.quand ?? Date.now(),
      trouvees,
      probleme: navigator.onLine
        ? "Une source de promotions n'a pas répondu. Touchez «\u00a0Vérifier\u00a0» dans quelques minutes."
        : "Pas de connexion internet. Touchez «\u00a0Vérifier\u00a0» une fois reconnecté.",
    };
  }
  enCours = false;
  enregistrer();
  dessiner();
  const nouvelles = attentes.filter((a) => !promos[a.id]);
  if (nouvelles.length) verifier(nouvelles);
}

function noterCode(code) {
  ean = code;
  $("code").hidden = !code;
  $("code").firstElementChild.textContent = `Code-barres ${code}`;
}

function remplir(a) {
  $("produit").value = a?.produit ?? "";
  $("marque").value = a?.marque ?? "";
  $("prix").value = a?.prixMax != null ? String(a.prixMax).replace(".", ",") : "";
  $("prix-normal").value = a?.prixNormal != null ? String(a.prixNormal).replace(".", ",") : "";
  $("contenance").value = a?.contenance ?? "";
  for (const c of $("enseignes").querySelectorAll("input")) c.checked = a?.enseignes.includes(c.value) ?? false;
  $("precisions").open = Boolean(a && (a.prixMax != null || a.prixNormal != null || a.enseignes.length));
  enEdition = a?.id ?? null;
  noterCode(a?.ean ?? "");
  $("etat-scan").textContent = "";
  $("titre-formulaire").textContent = a ? "Modifier ce produit" : TITRE_AJOUT;
  $("valider").textContent = a ? "Enregistrer" : "Ajouter";
  $("abandonner").hidden = !a;
  for (const id of ["produit", "prix", "prix-normal", "contenance"]) $(`erreur-${id}`).textContent = "";
}

function modifier(a, champ = "produit") {
  remplir(a);
  if (champ !== "produit") $("precisions").open = true;
  $(champ).focus();
}

function annoncer(texte, annuler) {
  clearTimeout(minuterieAnnonce);
  $("annonce").firstElementChild.textContent = texte;
  $("annonce").lastElementChild.onclick = () => { annuler(); $("annonce").hidden = true; };
  $("annonce").hidden = false;
  minuterieAnnonce = setTimeout(() => { $("annonce").hidden = true; }, 8000);
}

function demanderRetrait(a) {
  const boite = $("confirmation");
  $("question").textContent = `Retirer «\u00a0${a.produit}\u00a0» de la liste\u00a0?`;
  boite.returnValue = "non"; // Échap ferme sans rien retirer
  boite.onclose = () => { if (boite.returnValue === "oui") retirer(a); };
  boite.showModal();
}

function retirer(a) {
  const place = attentes.indexOf(a);
  const trouve = promos[a.id];
  attentes = attentes.filter((x) => x !== a);
  if (enEdition === a.id) remplir(null);
  enregistrer();
  dessiner();
  annoncer(`« ${a.produit} » retiré`, () => {
    attentes.splice(place, 0, a);
    if (trouve) promos[a.id] = trouve;
    enregistrer();
    dessiner();
  });
}

function ajouterListe(lignes) {
  const nouvelles = lignes
    .filter((l, i) => !attentes.some((a) => memeAttente(a, l)) && lignes.findIndex((x) => memeAttente(x, l)) === i)
    .map((l) => ({ id: crypto.randomUUID(), ...l }));
  attentes = [...nouvelles, ...attentes];
  enregistrer();
  dessiner();
  verifier(nouvelles);
  return nouvelles.length;
}

/** null si le champ est vide, NaN si ce n'est pas un prix. */
function lirePrix(id) {
  const texte = $(id).value.replace("€", "").replace(",", ".").trim();
  return !texte ? null : Number(texte) > 0 ? Number(texte) : NaN;
}

$("ajout").addEventListener("submit", (e) => {
  e.preventDefault();
  const produit = $("produit").value.trim();
  const prixMax = lirePrix("prix");
  const prixNormalSaisi = lirePrix("prix-normal");
  const taille = $("contenance").value.trim();
  const erreurs = {
    produit: !mots(produit).length && "Écrivez le nom du produit.",
    prix: Number.isNaN(prixMax) && "Écrivez un prix, par exemple 1,50.",
    "prix-normal": Number.isNaN(prixNormalSaisi) && "Écrivez un prix, par exemple 1,50.",
    contenance: taille && !contenance(taille) && "Écrivez une contenance, par exemple 500 g ou 1 l.",
  };
  for (const [id, erreur] of Object.entries(erreurs)) $(`erreur-${id}`).textContent = erreur || "";
  const premiere = Object.keys(erreurs).find((id) => erreurs[id]);
  if (premiere) {
    if (premiere !== "produit") $("precisions").open = true;
    return $(premiere).focus();
  }

  const saisie = {
    produit, marque: $("marque").value.trim(), ean, prixMax, prixNormal: prixNormalSaisi, contenance: taille,
    enseignes: [...$("enseignes").querySelectorAll("input:checked")].map((c) => c.value),
  };
  if (attentes.some((a) => a.id !== enEdition && memeAttente(a, saisie))) {
    $("erreur-produit").textContent = "Ce produit est déjà dans votre liste.";
    return $("produit").focus();
  }
  const ancienne = attentes.find((a) => a.id === enEdition);
  const inchangee = ancienne && memeRecherche(ancienne, saisie);
  // Identifiant neuf si la recherche change : une vérification déjà lancée ne doit pas s'y appliquer.
  const cible = { id: inchangee ? ancienne.id : crypto.randomUUID(), ...saisie };
  attentes = enEdition ? attentes.map((a) => (a.id === enEdition ? cible : a)) : [cible, ...attentes];
  remplir(null);
  enregistrer();
  dessiner();
  if (!inchangee) verifier([cible]);
});

let produitsConnus = [];
let marquesConnues = [];
let marqueProposee = "";
listeDeroulante($("produit"), (texte) => suggerer(produitsConnus, texte), (l) => {
  $("produit").value = l.produit;
  noterCode("");
  // Une marque tapée à la main reste ; celle d'un choix précédent est remplacée.
  if (l.marque || $("marque").value === marqueProposee) $("marque").value = marqueProposee = l.marque;
});
listeDeroulante($("marque"), (texte) => suggerer(marquesConnues, texte), (l) => { $("marque").value = l.produit; });
fetch("donnees/catalogue.json").then((r) => r.json()).then((catalogue) => {
  produitsConnus = indexer(catalogue);
  marquesConnues = marquesDe(catalogue);
}).catch(() => { /* sans catalogue, la saisie libre fonctionne comme avant */ });

// Un nom effacé annonce un autre produit : l'ancien code ne doit pas le suivre.
$("produit").addEventListener("input", () => { if (!$("produit").value) noterCode(""); });
$("code").lastElementChild.onclick = () => noterCode("");
$("fermer-viseur").onclick = () => $("viseur").close();
$("scanner").hidden = !scanPossible();
$("scanner").onclick = async () => {
  const dire = (texte) => { $("etat-scan").textContent = texte; };
  let lu;
  try {
    lu = await scanner($("viseur"), $("image"));
  } catch {
    return dire("L'appareil photo n'est pas accessible. Autorisez-le pour ce site, puis recommencez.");
  }
  if (lu === null) return;
  if (/liste=/.test(lu)) {
    try {
      const n = ajouterListe(importer(lu));
      return dire(n ? `Produits ajoutés : ${n}.` : "Ces produits sont déjà dans votre liste.");
    } catch { return dire("Cette liste n'est pas lisible."); }
  }
  const code = lireCode(lu);
  if (!code) return dire("Ce code ne désigne pas un produit. Visez le code-barres de l'emballage.");
  $("produit").value = $("marque").value = "";
  noterCode(code);
  dire("Recherche du produit…");
  let fiche;
  try {
    fiche = await ficheDuCode(code);
  } catch {
    dire("Le catalogue n'a pas répondu. Écrivez le nom du produit, son code est gardé.");
  }
  if (ean !== code || $("produit").value) return;
  if (fiche && !fiche.produit) {
    $("marque").value = marqueProposee = fiche.marque;
    dire("Marque trouvée, mais pas le nom. Écrivez le produit, son code est gardé.");
  } else if (fiche) {
    $("produit").value = fiche.produit.slice(0, 80);
    $("marque").value = marqueProposee = fiche.marque.slice(0, 60);
    dire("Produit trouvé. Vérifiez le nom, puis ajoutez-le.");
  } else if (fiche === null) {
    dire("Produit absent des catalogues. Écrivez son nom, son code est gardé.");
  }
  $(fiche?.produit ? "valider" : "produit").focus();
};
$("abandonner").onclick = () => remplir(null);
$("verifier").onclick = () => verifier(attentes);
$("ouvrir-reglages").onclick = () => { $("retour-import").textContent = ""; $("reglages").showModal(); };
for (const choix of $("tailles").querySelectorAll("input")) {
  choix.checked = (choix.value === "reduite") === reduite;
  choix.onchange = () => {
    reduite = choix.value === "reduite";
    ouverts.clear();
    ecrire(CLE_TAILLE, choix.value);
    dessiner();
  };
}
$("fermer").onclick = () => $("reglages").close();
$("copier").onclick = async () => {
  const lien = `${location.origin}${location.pathname}#liste=${exporter(attentes)}`;
  try {
    await navigator.clipboard.writeText(lien);
    $("retour-import").textContent = "Lien copié.";
  } catch {
    $("recu").value = lien;
    $("recu").select();
    $("retour-import").textContent = "Copie refusée par le navigateur. Le lien est dans le champ, copiez-le à la main.";
  }
};
$("importer").onclick = () => {
  try {
    const n = ajouterListe(importer($("recu").value));
    $("retour-import").textContent = n ? `Produits ajoutés : ${n}.` : "Ces produits sont déjà dans votre liste.";
    $("recu").value = "";
  } catch {
    $("retour-import").textContent = "Ce lien n'est pas complet. Recopiez-le en entier depuis l'autre appareil.";
  }
};

$("enseignes").append(...[...ENSEIGNES, ...ENSEIGNES_FRANCE].map((nom) =>
  el("label", {}, el("input", { type: "checkbox", value: nom }), nom)));
function montrerEnseignes() {
  for (const c of $("enseignes").querySelectorAll("input")) {
    c.parentElement.hidden = !pays.includes("FR") && ENSEIGNES_FRANCE.includes(c.value);
  }
}
montrerEnseignes();
$("choix-pays").append(...Object.entries(PAYS).map(([code, nom]) => {
  const c = el("input", { type: "checkbox", value: code, checked: pays.includes(code) });
  c.onchange = () => {
    const choisis = Object.keys(PAYS).filter((p) => (p === code ? c.checked : pays.includes(p)));
    $("erreur-pays").textContent = choisis.length ? "" : "Gardez au moins un pays.";
    if (!choisis.length) { c.checked = true; return; }
    pays = choisis;
    ecrire(CLE_PAYS, pays);
    promos = {};
    enregistrer();
    montrerEnseignes();
    dessiner();
    verifier(attentes);
  };
  return el("label", {}, c, nom);
}));
$("version").textContent = `Version ${VERSION.numero} du ${VERSION.date}`;
dessiner();

if (location.hash.startsWith("#liste=")) {
  try { ajouterListe(importer(location.hash)); } catch { $("etat").textContent = "Le lien reçu n'est pas complet."; }
  history.replaceState(null, "", location.pathname);
}
verifier(attentes.filter((a) => !resultat(a) || resultat(a).probleme || Date.now() - resultat(a).quand > FRAICHEUR));
