package be.monpanier.app;

/** Une promotion en Belgique (« BE ») ou en France (« FR »). {@code niveau} vaut EXACT, POSSIBLE, ou null avant comparaison. */
record Promo(String cle, String nom, String marque, String ean, String enseigne, String pays, String ville, Double prix, Double prixAvant,
             Integer reduction, String debut, String fin, boolean aVenir, boolean bio, String quantite,
             String condition, String lien, Niveau niveau) {

    boolean enFrance() {
        return pays.equals("FR");
    }

    enum Niveau { EXACT, POSSIBLE }

    Promo avec(Niveau n) {
        return new Promo(cle, nom, marque, ean, enseigne, pays, ville, prix, prixAvant, reduction, debut, fin, aVenir, bio,
                quantite, condition, lien, n);
    }
}
