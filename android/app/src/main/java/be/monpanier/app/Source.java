package be.monpanier.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Seul endroit qui lit les promos : PrijsProfeet pour la Belgique, Open Prices (ODbL) pour la France. Une instance par vérification : une même question n'est posée qu'une fois. */
final class Source {
    private static final String API = "https://www.prijsprofeet.be/api/v1/search";
    private static final int PAGES_MAX = 3; // 300 promotions par recherche
    private final Map<String, JSONArray> dejaLues = new HashMap<>();
    private List<Promo> releves;

    static String aujourdhui() {
        return LocalDate.now(ZoneId.of("Europe/Brussels")).toString();
    }

    record Lecture(List<Promo> trouvees, boolean complet) {}

    /** Si un pays ne répond pas, ses promos déjà connues restent. */
    Lecture promosPour(Attente a, Set<String> pays, List<Promo> anciennes) {
        List<Promo> promos = new ArrayList<>();
        boolean complet = true;
        for (String p : pays) {
            try {
                promos.addAll(p.equals("FR") ? relevesFrancais() : promosBelges(a));
            } catch (IOException e) {
                complet = false;
                for (Promo ancienne : anciennes) if (ancienne.pays().equals(p)) promos.add(ancienne);
            }
        }
        return new Lecture(Coeur.trouver(a, promos), complet);
    }

    private List<Promo> promosBelges(Attente a) throws IOException {
        String jour = aujourdhui();
        List<Promo> promos = new ArrayList<>();
        for (String q : Coeur.requetes(a)) {
            for (String statut : new String[] {"active", "upcoming"}) {
                JSONArray lot = chercher(q, statut);
                for (int i = 0; i < lot.length(); i++) {
                    JSONObject o = lot.optJSONObject(i);
                    Promo p = o == null ? null : Coeur.lirePromo(o, jour);
                    if (p != null) promos.add(p);
                }
            }
        }
        return promos;
    }

    /** Toutes les promos relevées en France depuis deux semaines : assez peu nombreuses pour être lues d'un coup. */
    private List<Promo> relevesFrancais() throws IOException {
        if (releves != null) return releves;
        List<Promo> r = new ArrayList<>();
        String depuis = LocalDate.parse(aujourdhui()).minusDays(Coeur.JOURS_RELEVES).toString();
        for (int page = 1; page <= PAGES_MAX; page++) {
            try {
                JSONObject reponse = new JSONObject(telecharger("https://prices.openfoodfacts.org/api/v1/prices"
                        + "?price_is_discounted=true&location__osm_address_country_code=FR&currency=EUR&order_by=-date"
                        + "&date__gte=" + depuis + "&size=100&page=" + page));
                JSONArray lot = reponse.getJSONArray("items");
                for (int i = 0; i < lot.length(); i++) {
                    Promo p = Coeur.lireReleve(lot.getJSONObject(i));
                    if (p != null) r.add(p);
                }
                if (page >= reponse.optInt("pages")) break;
            } catch (JSONException e) {
                throw new IOException("réponse inattendue", e);
            }
        }
        releves = r;
        return r;
    }

    /** Nom et marque d'un code-barres (nom vide si seule la marque est connue), ou null si aucun catalogue ne le connaît. */
    Coeur.Fiche ficheDuCode(String ean) throws IOException {
        Coeur.Fiche fiche;
        try {
            JSONObject o = new JSONObject(telecharger("https://world.openfoodfacts.org/api/v2/product/" + ean
                    + "?product_type=all&lc=fr&fields=product_name_fr,product_name,brands,categories_tags_fr")).optJSONObject("product");
            fiche = o == null ? null : Coeur.lireFiche(o);
            if (fiche != null && !fiche.produit().isEmpty()) return fiche;
        } catch (JSONException e) {
            throw new IOException("réponse inattendue", e);
        }
        JSONArray lot = chercher(ean, "active");
        for (int i = 0; i < lot.length(); i++) {
            JSONObject o = lot.optJSONObject(i);
            if (o != null && ean.equals(o.optString("ean"))) {
                return new Coeur.Fiche(o.optString("name"), o.isNull("brand") ? "" : o.optString("brand"));
            }
        }
        return fiche != null && !fiche.marque().isEmpty() ? fiche : null;
    }

    private JSONArray chercher(String q, String statut) throws IOException {
        String cle = statut + "|" + q;
        JSONArray lignes = dejaLues.get(cle);
        if (lignes != null) return lignes;
        lignes = new JSONArray();
        for (int page = 1; page <= PAGES_MAX; page++) {
            try {
                JSONObject reponse = new JSONObject(telecharger(API + "?q=" + URLEncoder.encode(q, "UTF-8")
                        + "&promotion_status=" + statut + "&page_size=100&page=" + page));
                JSONArray lot = reponse.getJSONArray("results");
                for (int i = 0; i < lot.length(); i++) lignes.put(lot.get(i));
                if (lot.length() == 0 || lignes.length() >= reponse.optInt("total")) break;
            } catch (JSONException e) {
                throw new IOException("réponse inattendue", e);
            }
        }
        dejaLues.put(cle, lignes);
        return lignes;
    }

    private static String telecharger(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(20_000);
        c.setRequestProperty("User-Agent", "MonPanier/" + BuildConfig.VERSION_NAME + " (Android)");
        try {
            if (c.getResponseCode() == 404) return "{}";
            if (c.getResponseCode() != 200) throw new IOException("réponse " + c.getResponseCode());
            try (InputStream f = c.getInputStream()) {
                ByteArrayOutputStream tampon = new ByteArrayOutputStream();
                byte[] bloc = new byte[8192];
                for (int n; (n = f.read(bloc)) > 0; ) tampon.write(bloc, 0, n);
                return new String(tampon.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
        }
    }
}
