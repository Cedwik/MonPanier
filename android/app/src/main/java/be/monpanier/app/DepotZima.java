package be.monpanier.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Adresse et clé du Zima, avec les derniers prix connus. Fichier à part, exclu de la sauvegarde Android et du
 * transfert vers un autre téléphone (res/xml/sauvegarde*.xml) : ne pas le renommer sans changer ces règles.
 */
final class DepotZima {
    private final SharedPreferences prefs;

    DepotZima(Context c) {
        prefs = c.getApplicationContext().getSharedPreferences("zima", Context.MODE_PRIVATE);
    }

    String adresse() {
        return prefs.getString("adresse", "");
    }

    String cle() {
        return prefs.getString("cle", "");
    }

    boolean regle() {
        return !adresse().isEmpty() && !cle().isEmpty();
    }

    /** Les prix d'un autre Zima sont oubliés avec son adresse. */
    void regler(String adresse, String cle) {
        SharedPreferences.Editor e = prefs.edit().putString("adresse", adresse).putString("cle", cle);
        if (!adresse.equals(adresse())) e.remove("achats").remove("quand");
        e.apply();
    }

    /** Moment de la dernière lecture réussie, 0 si aucune. */
    long quand() {
        return prefs.getLong("quand", 0);
    }

    List<Achat> achats() {
        List<Achat> r = new ArrayList<>();
        try {
            JSONArray t = new JSONArray(prefs.getString("achats", "[]"));
            for (int i = 0; i < t.length(); i++) {
                JSONObject o = t.getJSONObject(i);
                r.add(new Achat(o.getString("id"), o.getString("nom"), o.getString("lien"), nombre(o, "prix"), o.getString("devise"),
                        nombre(o, "dernierPrix"), o.has("enStock") ? o.getBoolean("enStock") : null, o.getLong("verifieLe"),
                        o.getString("erreur"), o.getBoolean("enPause"), nombre(o, "souhaite")));
            }
        } catch (JSONException e) {
            return new ArrayList<>();
        }
        return r;
    }

    void noter(List<Achat> achats, long quand) {
        try {
            JSONArray t = new JSONArray();
            for (Achat a : achats) {
                t.put(new JSONObject().put("id", a.id()).put("nom", a.nom()).put("lien", a.lien()).put("prix", a.prix())
                        .put("devise", a.devise()).put("dernierPrix", a.dernierPrix()).put("enStock", a.enStock())
                        .put("verifieLe", a.verifieLe()).put("erreur", a.erreur()).put("enPause", a.enPause())
                        .put("souhaite", a.souhaite()));
            }
            prefs.edit().putString("achats", t.toString()).putLong("quand", quand).apply();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Double nombre(JSONObject o, String champ) throws JSONException {
        return o.has(champ) ? o.getDouble(champ) : null;
    }
}
