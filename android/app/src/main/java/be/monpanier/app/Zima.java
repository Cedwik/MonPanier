package be.monpanier.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;

/** Dialogue avec changedetection.io, installé sur le Zima. La clé ne part que vers l'adresse des Réglages. */
final class Zima {
    static final int PORT = 5005;
    private static final String TYPE = "restock_diff";
    private static final Pattern LIEN = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE);
    private static final ExecutorService FILE = Executors.newSingleThreadExecutor();
    private static final Handler ECRAN = new Handler(Looper.getMainLooper());

    enum Panne { INJOIGNABLE, CLE_REFUSEE, AUTRE_LOGICIEL, REFUS }

    static final class Echec extends IOException {
        final Panne panne;
        final int code;

        Echec(Panne panne, int code, Throwable cause) {
            super(panne + " " + code, cause);
            this.panne = panne;
            this.code = code;
        }

        String message() {
            return switch (panne) {
                case INJOIGNABLE -> "Le Zima ne répond pas. Vérifiez son adresse et le Wi-Fi de la maison.";
                case CLE_REFUSEE -> "Le Zima répond, mais refuse la clé API. Recopiez-la depuis changedetection.io.";
                case AUTRE_LOGICIEL -> "Cette adresse répond, mais ce n'est pas l'API de changedetection.io. Vérifiez l'adresse et le port.";
                case REFUS -> "changedetection.io a refusé la demande (code " + code + ").";
            };
        }
    }

    private final String adresse;
    private final String cle;

    Zima(String adresse, String cle) {
        this.adresse = adresse;
        this.cle = cle;
    }

    /** « 192.168.1.20 » devient « http://192.168.1.20:5005 » ; null si ce n'est pas une adresse. */
    static String lireAdresse(String saisie) {
        String s = saisie.trim();
        if (!s.contains("://")) s = "http://" + s;
        try {
            URI u = new URI(s);
            String schema = u.getScheme().toLowerCase(java.util.Locale.ROOT);
            if (u.getHost() == null || u.getRawUserInfo() != null) return null;
            if (!schema.equals("http") && !schema.equals("https")) return null;
            int port = u.getPort() == -1 && schema.equals("http") ? PORT : u.getPort();
            if (port > 65535) return null;
            return schema + "://" + u.getHost() + (port == -1 ? "" : ":" + port);
        } catch (URISyntaxException e) {
            return null;
        }
    }

    /** Une clé collée avec un retour à la ligne ou un accent ferait échouer l'en-tête. */
    static boolean cleValable(String cle) {
        return cle.matches("[\\x21-\\x7e]+");
    }

    /** Trouve le lien dans un texte partagé par une boutique ; null s'il n'y en a pas. */
    static String lireLien(String saisie) {
        String s = saisie.trim();
        Matcher m = LIEN.matcher(s);
        if (m.find()) s = m.group();
        else if (s.matches("[^\\s/@]+\\.[^\\s/@]{2,}(/\\S*)?")) s = "https://" + s;
        else return null;
        try {
            return new URL(s).getHost().contains(".") ? s : null;
        } catch (java.net.MalformedURLException e) {
            return null;
        }
    }

    /** Les produits suivis pour leur prix, sans le prix souhaité que cette liste ne donne pas. */
    static List<Achat> lireListe(JSONObject reponse) {
        List<Achat> r = new ArrayList<>();
        for (Iterator<String> i = reponse.keys(); i.hasNext(); ) {
            String id = i.next();
            JSONObject o = reponse.optJSONObject(id);
            if (o == null || !TYPE.equals(o.optString("processor"))) continue;
            String lien = o.optString("url");
            String nom = texte(o, "title");
            if (nom.isEmpty()) nom = texte(o, "page_title");
            if (nom.isEmpty()) nom = lien;
            JSONObject etat = o.optJSONObject("processor_state_restock_diff");
            if (etat == null) etat = new JSONObject();
            r.add(new Achat(id, nom, lien, nombre(etat, "price"), texte(etat, "currency"), nombre(etat, "last_price"),
                    etat.opt("in_stock") instanceof Boolean b ? b : null, o.optLong("last_checked") * 1000,
                    texte(o, "last_error"), o.optBoolean("paused"), null));
        }
        r.sort(java.util.Comparator.comparing(Achat::nom, String.CASE_INSENSITIVE_ORDER).thenComparing(Achat::id));
        return r;
    }

    /** changedetection.io écrit « false » ou null quand il n'y a rien à dire. */
    private static String texte(JSONObject o, String champ) {
        return o.opt(champ) instanceof String s ? s.trim() : "";
    }

    private static Double nombre(JSONObject o, String champ) {
        double v = o.optDouble(champ);
        return Double.isNaN(v) || Double.isInfinite(v) ? null : v;
    }

    List<Achat> lister() throws Echec {
        return lireListe(objet(appeler("GET", "/watch", null)));
    }

    /** Un appel par produit. Si l'un échoue, son dernier prix souhaité connu reste. */
    private List<Achat> listerAvecSouhaits(List<Achat> connus) throws Echec {
        Map<String, Double> souhaits = new HashMap<>();
        for (Achat a : connus) souhaits.put(a.id(), a.souhaite());
        List<Achat> r = new ArrayList<>();
        for (Achat a : lister()) {
            Double souhait = souhaits.get(a.id());
            try {
                JSONObject reglages = objet(appeler("GET", "/watch/" + a.id(), null)).optJSONObject("processor_config_restock_diff");
                souhait = reglages == null ? null : nombre(reglages, "price_change_min");
                if (souhait != null && souhait <= 0) souhait = null;
            } catch (Echec e) {
                if (e.panne == Panne.INJOIGNABLE) throw e;
            }
            r.add(a.avecSouhait(souhait));
        }
        return r;
    }

    void ajouter(String nom, String lien, Double souhaite) throws Echec {
        try {
            // Ces deux réglages sont ceux par défaut, mais ils s'effacent dès qu'on en envoie un seul :
            // sans eux, changedetection.io garde le prix souhaité et ne signale plus jamais rien.
            JSONObject reglages = new JSONObject().put("follow_price_changes", true).put("in_stock_processing", "in_stock_only");
            if (souhaite != null) reglages.put("price_change_min", souhaite);
            appeler("POST", "/watch", new JSONObject().put("url", lien).put("title", nom).put("processor", TYPE)
                    .put("processor_config_restock_diff", reglages));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    void retirer(String id) throws Echec {
        try {
            appeler("DELETE", "/watch/" + id, null);
        } catch (Echec e) {
            // Déjà retiré depuis changedetection.io : la demande est satisfaite.
            if (e.panne == Panne.REFUS && (e.code == 404 || e.code == 400) && lister().stream().noneMatch(a -> a.id().equals(id))) return;
            throw e;
        }
    }

    private static JSONObject objet(String brut) throws Echec {
        try {
            return new JSONObject(brut);
        } catch (JSONException e) {
            // Une liste vide peut arriver sous la forme « [] ».
            if (brut.trim().equals("[]")) return new JSONObject();
            throw new Echec(Panne.AUTRE_LOGICIEL, 200, e);
        }
    }

    private String appeler(String methode, String chemin, JSONObject corps) throws Echec {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(adresse + "/api/v1" + chemin).openConnection();
            c.setInstanceFollowRedirects(false); // la clé ne suit pas une redirection vers ailleurs
            c.setConnectTimeout(5_000);
            c.setReadTimeout(20_000);
            c.setRequestMethod(methode);
            c.setRequestProperty("x-api-key", cle);
            c.setRequestProperty("Accept", "application/json");
            if (corps != null) {
                byte[] octets = corps.toString().getBytes(StandardCharsets.UTF_8);
                c.setRequestProperty("Content-Type", "application/json");
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(octets.length);
                c.getOutputStream().write(octets);
            }
            int code = c.getResponseCode();
            if (code == 401 || code == 403) throw new Echec(Panne.CLE_REFUSEE, code, null);
            if (code >= 300 && code < 400) throw new Echec(Panne.AUTRE_LOGICIEL, code, null);
            if (code >= 400) throw new Echec(Panne.REFUS, code, null);
            try (InputStream f = c.getInputStream()) {
                ByteArrayOutputStream tampon = new ByteArrayOutputStream();
                byte[] bloc = new byte[8192];
                for (int n; (n = f.read(bloc)) > 0; ) tampon.write(bloc, 0, n);
                return new String(tampon.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Echec e) {
            throw e;
        } catch (IOException e) {
            throw new Echec(Panne.INJOIGNABLE, 0, e);
        } finally {
            if (c != null) c.disconnect();
        }
    }

    interface Suite { void fini(Echec echec); }

    interface Travail { void faire(Zima zima) throws Echec; }

    /** Relit tout et garde le résultat, sauf si le Zima a changé d'adresse pendant la lecture. */
    static void actualiser(Context contexte, Suite suite) {
        DepotZima depot = new DepotZima(contexte);
        lancer(depot, zima -> {
            List<Achat> lus = zima.listerAvecSouhaits(depot.achats());
            if (zima.adresse.equals(depot.adresse())) depot.noter(lus, System.currentTimeMillis());
        }, suite);
    }

    /** Une demande à la fois, dans l'ordre : une lecture en cours ne ressuscite pas un produit retiré. */
    static void lancer(DepotZima depot, Travail travail, Suite suite) {
        Zima zima = new Zima(depot.adresse(), depot.cle());
        FILE.execute(() -> {
            Echec echec = null;
            try {
                travail.faire(zima);
            } catch (Echec e) {
                echec = e;
            }
            Echec resultat = echec;
            ECRAN.post(() -> suite.fini(resultat));
        });
    }
}
