package be.monpanier.app;

import java.util.List;
import java.util.Objects;

/** Un produit dont on attend la promotion. {@code prixNormal} et {@code contenance} sont écrits à la main, s'ils le sont. */
record Attente(String id, String produit, String marque, String ean, Double prixMax, Double prixNormal, String contenance,
               List<String> enseignes) {
    Attente(String id, String produit, String marque, String ean, Double prixMax, List<String> enseignes) {
        this(id, produit, marque, ean, prixMax, null, "", enseignes);
    }

    Attente avecId(String id) {
        return new Attente(id, produit, marque, ean, prixMax, prixNormal, contenance, enseignes);
    }

    /** Rien n'a changé dans ce qu'on cherche : les promos et les prix déjà lus restent valables. */
    boolean memeRecherche(Attente a) {
        return produit.equals(a.produit) && marque.equals(a.marque) && ean.equals(a.ean) && Objects.equals(prixMax, a.prixMax)
                && enseignes.equals(a.enseignes);
    }

    /** Le prix normal écrit à la main, au format des autres prix normaux, ou null. */
    Promo monPrix() {
        return prixNormal == null ? null : new Promo(Promo.MOI, produit, "", "", "", "", "", prixNormal, null, null, null, null,
                false, false, contenance, "", null, Promo.Niveau.EXACT);
    }
}
