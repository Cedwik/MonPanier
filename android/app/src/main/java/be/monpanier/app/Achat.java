package be.monpanier.app;

/**
 * Un produit suivi par changedetection.io.
 *
 * @param dernierPrix prix juste avant le dernier changement, null s'il n'a jamais changé
 * @param enStock null si la boutique ne le dit pas
 * @param verifieLe millisecondes, 0 si la boutique n'a pas encore été lue
 */
record Achat(String id, String nom, String lien, Double prix, String devise, Double dernierPrix, Boolean enStock,
        long verifieLe, String erreur, boolean enPause, Double souhaite) {

    /** Hausse (positive) ou baisse (négative) en centimes, 0 si aucune n'est connue. */
    long ecart() {
        return prix == null || dernierPrix == null ? 0 : Math.round((prix - dernierPrix) * 100);
    }

    /** Même règle que changedetection.io : un prix égal au prix souhaité ne suffit pas. */
    boolean sousLeSouhait() {
        return prix != null && souhaite != null && prix < souhaite;
    }

    Achat avecSouhait(Double prixSouhaite) {
        return new Achat(id, nom, lien, prix, devise, dernierPrix, enStock, verifieLe, erreur, enPause, prixSouhaite);
    }
}
