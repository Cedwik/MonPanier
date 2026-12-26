package be.monpanier.app;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;

/** Produits et marques proposés pendant la saisie : le même fichier que le site, livré avec l'application. */
final class Catalogue {
    record Ligne(String produit, String marque, String nom, List<String> mots) {
        static Ligne de(String produit, String marque) {
            String nom = Coeur.normaliser(produit);
            return new Ligne(produit, marque, nom, Arrays.asList((nom + " " + Coeur.normaliser(marque)).trim().split(" ")));
        }
    }

    private static final int LIMITE = 8;
    private static Catalogue charge;

    final List<Ligne> produits = new ArrayList<>();
    final List<Ligne> marques = new ArrayList<>();

    Catalogue(JSONArray lignes) throws JSONException {
        Set<String> noms = new LinkedHashSet<>();
        for (int i = 0; i < lignes.length(); i++) {
            JSONArray l = lignes.getJSONArray(i);
            produits.add(Ligne.de(l.getString(0), l.getString(1)));
            if (!l.getString(1).isEmpty()) noms.add(l.getString(1));
        }
        for (String m : noms) marques.add(Ligne.de(m, ""));
    }

    /** Lecture du fichier : à appeler hors du fil d'affichage. */
    static synchronized Catalogue lire(Context c) {
        if (charge == null) {
            try (InputStream f = c.getAssets().open("catalogue.json")) {
                ByteArrayOutputStream tampon = new ByteArrayOutputStream();
                byte[] bloc = new byte[8192];
                for (int n; (n = f.read(bloc)) > 0; ) tampon.write(bloc, 0, n);
                charge = new Catalogue(new JSONArray(new String(tampon.toByteArray(), StandardCharsets.UTF_8)));
            } catch (IOException | JSONException e) {
                throw new IllegalStateException(e);
            }
        }
        return charge;
    }

    /** Lignes dont un mot commence par chacun des mots tapés. Même règle que suggerer() dans site/coeur.js. */
    static List<Ligne> suggerer(List<Ligne> index, String saisie) {
        String cherche = Coeur.normaliser(saisie);
        if (cherche.length() < 2) return List.of();
        List<Ligne> enTete = new ArrayList<>();
        List<Ligne> autres = new ArrayList<>();
        for (Ligne l : index) {
            boolean tous = true;
            for (String debut : cherche.split(" ")) {
                tous &= l.mots().stream().anyMatch(m -> m.startsWith(debut));
            }
            if (tous) (l.nom().startsWith(cherche) ? enTete : autres).add(l);
        }
        enTete.addAll(autres);
        return enTete.subList(0, Math.min(LIMITE, enTete.size()));
    }
}
