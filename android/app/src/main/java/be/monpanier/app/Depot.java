package be.monpanier.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Tout ce que l'application garde, sur le téléphone uniquement. */
final class Depot {
    /** Conditions de PrijsProfeet : aucun prix affiché au-delà de 24 h. */
    private static final long PEREMPTION = 24 * 3600_000L;
    private static final Object VERROU = new Object();

    record Resultat(long quand, List<Promo> trouvees, boolean probleme) {}

    private final SharedPreferences prefs;

    Depot(Context c) {
        prefs = c.getApplicationContext().getSharedPreferences("monpanier", Context.MODE_PRIVATE);
    }

    /** Pays où chercher : « BE », « FR » ou les deux. */
    Set<String> pays() {
        return new TreeSet<>(prefs.getStringSet("pays", Set.of("BE", "FR")));
    }

    /** Les résultats notés pour l'ancien choix sont oubliés : tout sera vérifié à nouveau. */
    void choisirPays(Set<String> pays) {
        SharedPreferences.Editor e = prefs.edit().putStringSet("pays", pays);
        for (String cle : prefs.getAll().keySet()) if (cle.startsWith("resultat.")) e.remove(cle);
        e.apply();
    }

    boolean tailleReduite() {
        return prefs.getBoolean("taille_reduite", false);
    }

    void choisirTaille(boolean reduite) {
        prefs.edit().putBoolean("taille_reduite", reduite).apply();
    }

    List<Attente> attentes() {
        List<Attente> r = new ArrayList<>();
        try {
            JSONArray t = new JSONArray(prefs.getString("attentes", "[]"));
            for (int i = 0; i < t.length(); i++) r.add(Coeur.depuisJson(t.getJSONObject(i)));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return r;
    }

    void enregistrer(List<Attente> attentes) {
        try {
            JSONArray t = new JSONArray();
            for (Attente a : attentes) t.put(Coeur.versJson(a).put("id", a.id()));
            prefs.edit().putString("attentes", t.toString()).apply();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Ajoute les produits absents de la liste et les renvoie. */
    List<Attente> ajouter(List<Attente> lues) {
        List<Attente> liste = attentes();
        List<Attente> nouvelles = new ArrayList<>();
        for (Attente a : lues) {
            if (liste.stream().noneMatch(b -> Coeur.memeAttente(a, b))) {
                liste.add(nouvelles.size(), a);
                nouvelles.add(a);
            }
        }
        enregistrer(liste);
        return nouvelles;
    }

    /** null si le produit n'a jamais été vérifié ou l'a été il y a plus de 24 h. */
    Resultat resultat(String id) {
        String brut = prefs.getString("resultat." + id, null);
        if (brut == null) return null;
        try {
            JSONObject o = new JSONObject(brut);
            long quand = o.getLong("quand");
            if (System.currentTimeMillis() - quand > PEREMPTION) return null;
            List<Promo> promos = new ArrayList<>();
            JSONArray t = o.getJSONArray("trouvees");
            String jour = Source.aujourdhui();
            for (int i = 0; i < t.length(); i++) {
                Promo p = lire(t.getJSONObject(i));
                if (p.fin() == null || p.fin().compareTo(jour) >= 0) promos.add(p);
            }
            return new Resultat(quand, promos, o.getBoolean("probleme"));
        } catch (JSONException e) {
            return null;
        }
    }

    void noter(String id, Resultat r) {
        try {
            JSONArray t = new JSONArray();
            for (Promo p : r.trouvees()) t.put(ecrire(p));
            prefs.edit().putString("resultat." + id, new JSONObject().put("quand", r.quand())
                    .put("trouvees", t).put("probleme", r.probleme()).toString()).apply();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Prix hors promo déjà vus pour ce produit, dans tous les pays. */
    List<Promo> normaux(String id) {
        List<Promo> r = new ArrayList<>();
        try {
            JSONArray t = new JSONArray(prefs.getString("normaux." + id, "[]"));
            for (int i = 0; i < t.length(); i++) r.add(lire(t.getJSONObject(i)));
        } catch (JSONException e) {
            return List.of();
        }
        return r;
    }

    void noterNormaux(String id, List<Promo> normaux) {
        try {
            JSONArray t = new JSONArray();
            for (Promo p : normaux) t.put(ecrire(p));
            prefs.edit().putString("normaux." + id, t.toString()).apply();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Oublie les résultats des produits retirés de la liste. */
    void nettoyer() {
        Set<String> gardes = new HashSet<>();
        for (Attente a : attentes()) gardes.addAll(List.of("resultat." + a.id(), "normaux." + a.id()));
        SharedPreferences.Editor e = prefs.edit();
        for (String cle : prefs.getAll().keySet()) {
            if ((cle.startsWith("resultat.") || cle.startsWith("normaux.")) && !gardes.contains(cle)) e.remove(cle);
        }
        e.apply();
    }

    /** Marque ces promotions comme connues et renvoie celles qui ne l'étaient pas. */
    List<Promo> nouvelles(Attente a, List<Promo> promos) {
        synchronized (VERROU) {
            String jour = Source.aujourdhui();
            Set<String> connues = new HashSet<>();
            for (String c : prefs.getStringSet("signalees", Set.of())) {
                String fin = c.substring(c.lastIndexOf('|') + 1);
                if (fin.isEmpty() || fin.compareTo(jour) >= 0) connues.add(c);
            }
            List<Promo> r = new ArrayList<>();
            for (Promo p : promos) if (connues.add(a.id() + "|" + p.cle())) r.add(p);
            prefs.edit().putStringSet("signalees", connues).apply();
            return r;
        }
    }

    private static JSONObject ecrire(Promo p) throws JSONException {
        return new JSONObject().put("cle", p.cle()).put("nom", p.nom()).put("marque", p.marque()).put("ean", p.ean())
                .put("enseigne", p.enseigne()).put("pays", p.pays()).put("ville", p.ville()).put("prix", p.prix()).put("prixAvant", p.prixAvant())
                .put("reduction", p.reduction()).put("debut", p.debut()).put("fin", p.fin())
                .put("aVenir", p.aVenir()).put("bio", p.bio()).put("quantite", p.quantite())
                .put("condition", p.condition()).put("lien", p.lien()).put("niveau", p.niveau().name());
    }

    private static Promo lire(JSONObject o) throws JSONException {
        return new Promo(o.getString("cle"), o.getString("nom"), o.getString("marque"), o.optString("ean"),
                o.getString("enseigne"), o.optString("pays", "BE"), o.optString("ville"),
                o.has("prix") ? o.getDouble("prix") : null, o.has("prixAvant") ? o.getDouble("prixAvant") : null,
                o.has("reduction") ? o.getInt("reduction") : null, o.optString("debut", null),
                o.optString("fin", null), o.getBoolean("aVenir"), o.getBoolean("bio"), o.getString("quantite"),
                o.getString("condition"),
                o.optString("lien", null), Promo.Niveau.valueOf(o.getString("niveau")));
    }
}
