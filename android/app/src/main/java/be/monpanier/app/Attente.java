package be.monpanier.app;

import java.util.List;

/** Un produit dont on attend la promotion. */
record Attente(String id, String produit, String marque, Double prixMax, List<String> enseignes) {}
