package be.monpanier.app;

/** Une promotion lue chez PrijsProfeet. {@code niveau} vaut EXACT, POSSIBLE, ou null avant comparaison. */
record Promo(String cle, String nom, String marque, String ean, String enseigne, Double prix, Double prixAvant,
             Integer reduction, String debut, String fin, boolean aVenir, boolean bio, String quantite,
             String condition, String lien, Niveau niveau) {

    enum Niveau { EXACT, POSSIBLE }

    Promo avec(Niveau n) {
        return new Promo(cle, nom, marque, ean, enseigne, prix, prixAvant, reduction, debut, fin, aVenir, bio,
                quantite, condition, lien, n);
    }
}
