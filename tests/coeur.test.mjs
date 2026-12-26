import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { comparer, exporter, importer, indexer, lienCatalogues, lireCode, lireFiche, lirePromo, lireReleve, requetes, suggerer, trouver } from "../site/coeur.js";

const cas = JSON.parse(readFileSync(new URL("./cas.json", import.meta.url)));

for (const c of cas.comparer) {
  test(`comparer : ${c.quoi}`, () => assert.equal(comparer(c.attente, c.promo), c.attendu));
}
for (const c of cas.requetes) {
  test(`requetes : ${c.attente.produit}`, () => assert.deepEqual(requetes(c.attente), c.attendu));
}
for (const c of cas.codes) test(`code : ${c.lu}`, () => assert.equal(lireCode(c.lu), c.attendu));
for (const c of cas.catalogues) test(`catalogues : ${c.attendu}`, () => assert.equal(lienCatalogues({ marque: "", ...c.attente }, c.enseigne), c.attendu));
for (const [i, c] of cas.releves.entries()) {
  test(`releve ${i}`, () => {
    const promo = lireReleve(c.brut);
    if (!c.attendu) return assert.equal(promo, null);
    for (const [champ, valeur] of Object.entries(c.attendu)) assert.equal(promo[champ], valeur, champ);
  });
}
for (const c of cas.fiches) {
  test(`fiche : ${c.attendu[0]}`, () => assert.deepEqual(Object.values(lireFiche(c.fiche)), c.attendu));
}
for (const c of cas.suggerer) {
  test(`suggerer : ${c.saisie}`, () =>
    assert.deepEqual(suggerer(indexer(cas.catalogue), c.saisie).map((l) => l.produit), c.attendu));
}
for (const c of cas.lire) {
  test(`lire : ${c.quoi}`, () => {
    const promo = lirePromo(c.brut, "2026-12-26");
    if (!c.attendu) return assert.equal(promo, null);
    assert.equal(promo.condition, c.attendu.condition ?? "");
    for (const [champ, valeur] of Object.entries(c.attendu)) assert.equal(promo[champ], valeur, champ);
  });
}
test("trouver : le sûr avant le possible, sans doublon", () => {
  const p = (cle, nom, reduction) => ({ cle, nom, enseigne: "Spar", prix: 1, reduction, aVenir: false });
  const r = trouver({ produit: "spaghetti bio", marque: "De Cecco" },
    [p("a", "De Cecco pasta", 50), p("b", "De Cecco spaghetti bio", 10), p("b", "De Cecco spaghetti bio", 10)]);
  assert.deepEqual(r.map((x) => [x.cle, x.niveau]), [["b", "exact"], ["a", "possible"]]);
});
test("la liste survit à l'export", () => {
  const liste = [{ produit: "Pâtes n° 12 œuf", marque: "De Cecco", ean: "8001250008749", prixMax: 1.5, enseignes: ["Intermarché"] }];
  assert.deepEqual(importer(`https://exemple.be/#liste=${exporter(liste)}`), liste);
  assert.throws(() => importer("n'importe quoi"));
});
