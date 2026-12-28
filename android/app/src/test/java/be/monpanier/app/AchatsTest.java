package be.monpanier.app;

import static be.monpanier.app.EcransTest.montrer;
import static be.monpanier.app.EcransTest.trouver;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.xmlpull.v1.XmlPullParser;

/** « Autres achats », face à un faux Zima qui répond comme changedetection.io 0.71.5. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "fr-w392dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AchatsTest {
    private static final String CLE = "cle-de-test";

    /** Assez de HTTP pour ces écrans : une demande par connexion. */
    private static final class FauxZima implements AutoCloseable {
        final Map<String, JSONObject> produits = Collections.synchronizedMap(new LinkedHashMap<>());
        final List<String> demandes = Collections.synchronizedList(new ArrayList<>());
        volatile String dernierCorps = "";
        volatile String redirection;
        volatile String page;
        private final ServerSocket prise = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));

        FauxZima() throws IOException {
            Thread t = new Thread(() -> {
                while (!prise.isClosed()) {
                    try (Socket s = prise.accept()) {
                        repondre(s);
                    } catch (Exception e) {
                        if (!prise.isClosed()) throw new IllegalStateException(e);
                    }
                }
            });
            t.setDaemon(true);
            t.start();
        }

        String adresse() { return "http://127.0.0.1:" + prise.getLocalPort(); }

        private void repondre(Socket s) throws Exception {
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String[] demande = r.readLine().split(" ");
            String cle = "";
            int taille = 0;
            for (String l; !(l = r.readLine()).isEmpty(); ) {
                if (l.toLowerCase().startsWith("x-api-key:")) cle = l.substring(10).trim();
                if (l.toLowerCase().startsWith("content-length:")) taille = Integer.parseInt(l.substring(15).trim());
            }
            StringBuilder corps = new StringBuilder();
            while (corps.toString().getBytes(StandardCharsets.UTF_8).length < taille) corps.append((char) r.read());
            demandes.add(demande[0] + " " + demande[1]);
            String chemin = demande[1].replace("/api/v1/watch", "").replaceFirst("^/", "");
            int code = 200;
            String reponse;
            if (page != null) reponse = page;
            else if (redirection != null) {
                code = 302;
                reponse = "";
            } else if (!cle.equals(CLE)) {
                code = 403;
                reponse = "\"Invalid access - API key invalid.\"";
            } else if (demande[0].equals("POST")) {
                dernierCorps = corps.toString();
                JSONObject recu = new JSONObject(dernierCorps);
                if (recu.getString("url").contains("interdit")) {
                    code = 400;
                    reponse = "\"Invalid or unsupported URL\"";
                } else {
                    code = 201;
                    produits.put("neuf", recu.put("last_checked", 0).put("last_error", false).put("processor_state_restock_diff", new JSONObject()));
                    reponse = "{\"uuid\": \"neuf\"}";
                }
            } else if (demande[0].equals("DELETE")) {
                code = produits.remove(chemin) == null ? 400 : 204;
                reponse = code == 204 ? "" : "{\"message\": \"No watch exists\"}";
            } else if (chemin.isEmpty()) {
                JSONObject tous = new JSONObject();
                synchronized (produits) {
                    for (Map.Entry<String, JSONObject> p : produits.entrySet()) {
                        JSONObject copie = new JSONObject(p.getValue().toString());
                        copie.remove("processor_config_restock_diff"); // la vraie liste ne le donne pas
                        tous.put(p.getKey(), copie);
                    }
                }
                reponse = tous.toString();
            } else {
                JSONObject p = produits.get(chemin);
                code = p == null ? 404 : 200;
                reponse = p == null ? "{}" : p.toString();
            }
            byte[] octets = reponse.getBytes(StandardCharsets.UTF_8);
            s.getOutputStream().write(("HTTP/1.1 " + code + " X\r\n" + (redirection == null ? "" : "Location: " + redirection + "\r\n")
                    + (code == 204 ? "" : "Content-Length: " + octets.length + "\r\n") + "Connection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            s.getOutputStream().write(octets);
        }

        @Override public void close() throws IOException { prise.close(); }
    }

    private static JSONObject produit(String titre, String etat, Double souhaite) throws Exception {
        JSONObject o = new JSONObject().put("title", titre == null ? JSONObject.NULL : titre).put("page_title", "Titre de la page")
                .put("url", "https://boutique.be/" + (titre == null ? "page" : titre.length())).put("processor", "restock_diff").put("last_checked", 1798487770)
                .put("last_error", false).put("paused", false).put("processor_state_restock_diff", new JSONObject(etat));
        if (souhaite != null) o.put("processor_config_restock_diff", new JSONObject().put("price_change_min", souhaite));
        return o;
    }

    private Context c;
    private DepotZima depot;
    private FauxZima zima;

    @Before public void preparer() throws Exception {
        c = RuntimeEnvironment.getApplication();
        depot = new DepotZima(c);
        zima = new FauxZima();
        depot.regler(zima.adresse(), CLE);
        zima.produits.put("u1", produit("Disque dur 8 To", "{\"in_stock\":true,\"price\":149.9,\"currency\":\"EUR\",\"last_price\":169.9}", 155.0));
        zima.produits.put("u2", produit("Barrette RAM 32 Go", "{\"in_stock\":false,\"price\":89.0,\"currency\":\"EUR\",\"last_price\":79.0}", 70.0));
        zima.produits.put("u3", produit(null, "{\"in_stock\":null,\"price\":null,\"currency\":null,\"last_price\":null}", null)
                .put("last_error", "Error - 404 (Page not found) received"));
        zima.produits.put("u4", new JSONObject().put("title", "Page de texte").put("url", "https://a.be").put("processor", "text_json_diff"));
    }

    @After public void fermer() throws Exception {
        zima.close();
    }

    private static void attendre(BooleanSupplier fait) throws Exception {
        for (int i = 0; i < 500 && !fait.getAsBoolean(); i++) {
            Thread.sleep(10);
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        }
        assertTrue("délai dépassé", fait.getAsBoolean());
    }

    private static String texte(Activity a) {
        StringBuilder s = new StringBuilder();
        EcransTest.textes(a.getWindow().getDecorView(), s);
        return s.toString().replace('\u00a0', ' ').replace('\u202f', ' ');
    }

    private static void toucher(Activity a, String nom) {
        trouver(a.getWindow().getDecorView(), TextView.class, nom).performClick();
    }

    private MainActivity ouvrir() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        toucher(a, "Autres achats");
        attendre(() -> !texte(a).contains("Lecture du Zima"));
        return a;
    }

    private static List<EditText> champs(View v) {
        List<EditText> r = new ArrayList<>();
        if (v instanceof EditText e) r.add(e);
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) r.addAll(champs(g.getChildAt(i)));
        return r;
    }

    @Test public void adresse() {
        assertEquals("http://192.168.1.20:5005", Zima.lireAdresse(" 192.168.1.20 "));
        assertEquals("http://192.168.1.20:5005", Zima.lireAdresse("http://192.168.1.20:5005/api/v1/watch"));
        assertEquals("http://zima.local:8080", Zima.lireAdresse("zima.local:8080"));
        assertEquals("https://zima.exemple.ts.net", Zima.lireAdresse("https://zima.exemple.ts.net/"));
        for (String faux : new String[] {"", "http://", "ftp://zima", "mon zima", "moi:secret@zima", "192.168.1.20:99999"}) {
            assertNull(faux, Zima.lireAdresse(faux));
        }
        assertTrue(Zima.cleValable("abc123"));
        assertFalse(Zima.cleValable("abc\n123"));
        assertFalse(Zima.cleValable("clé"));
    }

    @Test public void lien() {
        assertEquals("https://boutique.be/d?x=1", Zima.lireLien("Regarde ce disque https://boutique.be/d?x=1 à bon prix"));
        assertEquals("https://www.boutique.be/disque", Zima.lireLien("www.boutique.be/disque"));
        for (String faux : new String[] {"", "disque dur", "javascript:alert(1)", "http://"}) assertNull(faux, Zima.lireLien(faux));
    }

    @Test public void afficheLesSeulsProduitsSuivisPourLeurPrix() throws Exception {
        MainActivity a = ouvrir();
        String t = texte(a);
        montrer(a, "achats");
        assertTrue(t, t.contains("149,90 €") && t.contains("Baisse de 20,00 €, contre 169,90 € avant.") && t.contains("Sous votre prix souhaité de 155,00 €."));
        assertTrue(t, t.contains("Hausse de 10,00 €") && t.contains("Prix souhaité : moins de 70,00 €.") && t.contains("Épuisé.") && t.contains("En stock."));
        assertFalse(t, t.contains("Page de texte"));
        assertFalse(t, t.contains("PrijsProfeet"));
        assertTrue(t, t.contains("Vérifié le 28 décembre à "));
        List<Achat> lus = depot.achats();
        assertEquals(3, lus.size());
        Achat sansTitre = lus.get(2);
        assertEquals("Titre de la page", sansTitre.nom());
        assertNull(sansTitre.prix());
        assertNull(sansTitre.enStock());
        assertEquals("Error - 404 (Page not found) received", sansTitre.erreur());
        assertFalse(texte(a).contains("Scanner"));
        toucher(a, "Courses");
        assertTrue(texte(a).contains("Scanner"));
    }

    @Test @Config(qualifiers = "+night") public void enSombre() throws Exception {
        montrer(ouvrir(), "achats-sombre");
    }

    @Test public void tailleReduite() throws Exception {
        new Depot(c).choisirTaille(true);
        MainActivity a = ouvrir();
        String t = texte(a);
        montrer(a, "achats-reduit");
        assertTrue(t, t.contains("Baisse de 20,00 €, sous votre prix souhaité, en stock") && !t.contains("Voir la boutique"));
    }

    @Test public void horsDeLaMaison() throws Exception {
        MainActivity a = ouvrir();
        zima.close();
        toucher(a, "Actualiser");
        attendre(() -> texte(a).contains("Le Zima ne répond pas."));
        String t = texte(a);
        montrer(a, "achats-dehors");
        assertTrue(t, t.contains("Derniers prix connus, lus le ") && t.contains("149,90 €"));
        toucher(a, "Retirer");
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        attendre(() -> texte(a).contains("n'est pas retiré. Le Zima ne répond pas."));
        assertEquals(3, depot.achats().size());
    }

    @Test public void retirerDemandeConfirmation() throws Exception {
        MainActivity a = ouvrir();
        toucher(a, "Retirer");
        AlertDialog d = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(Shadows.shadowOf(d).getMessage().toString().contains("« Barrette RAM 32 Go »"));
        d.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        assertTrue(zima.produits.containsKey("u2"));
        toucher(a, "Retirer");
        zima.produits.remove("u2"); // retiré entre-temps depuis changedetection.io
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        attendre(() -> depot.achats().size() == 2);
        toucher(a, "Retirer");
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        attendre(() -> depot.achats().size() == 1);
        assertFalse(zima.produits.containsKey("u1"));
    }

    @Test public void ajouter() throws Exception {
        AjoutAchatActivity a = Robolectric.buildActivity(AjoutAchatActivity.class).setup().get();
        toucher(a, "Ajouter");
        assertTrue(texte(a).contains("Écrivez le nom du produit.") && texte(a).contains("Collez le lien complet"));
        List<EditText> e = champs(a.getWindow().getDecorView());
        e.get(0).setText("NAS deux baies");
        e.get(1).setText("https://interdit.be/nas");
        e.get(2).setText("199,5");
        montrer(a, "ajout-achat");
        toucher(a, "Ajouter");
        attendre(() -> texte(a).contains("n'accepte pas ce lien"));
        assertFalse(a.isFinishing());
        e.get(1).setText("https://boutique.be/nas");
        toucher(a, "Ajouter");
        attendre(a::isFinishing);
        JSONObject envoye = new JSONObject(zima.dernierCorps);
        assertEquals("NAS deux baies", envoye.getString("title"));
        assertEquals("https://boutique.be/nas", envoye.getString("url"));
        assertEquals("restock_diff", envoye.getString("processor"));
        JSONObject reglages = envoye.getJSONObject("processor_config_restock_diff");
        assertEquals(199.5, reglages.getDouble("price_change_min"), 0);
        // Sans ces deux réglages, changedetection.io n'alerte jamais.
        assertTrue(reglages.getBoolean("follow_price_changes"));
        assertEquals("in_stock_only", reglages.getString("in_stock_processing"));
        MainActivity liste = ouvrir();
        assertTrue(texte(liste), texte(liste).contains("NAS deux baies") && texte(liste).contains("Pas encore vérifié."));
    }

    @Test public void reglerEtTester() throws Exception {
        depot.regler("", "");
        MainActivity vide = Robolectric.buildActivity(MainActivity.class).setup().get();
        toucher(vide, "Autres achats");
        assertTrue(texte(vide).contains("Indiquer mon Zima") && !texte(vide).contains("Ajouter un achat"));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue("le bouton est bien affiché", trouver(vide.getWindow().getDecorView(), TextView.class, "Indiquer mon Zima").getHeight() > 0);
        montrer(vide, "achats-vide");
        assertTrue(zima.demandes.isEmpty());

        ReglagesActivity a = Robolectric.buildActivity(ReglagesActivity.class, new Intent().putExtra("zima", true)).setup().get();
        toucher(a, "Tester la connexion");
        assertTrue(texte(a).contains("Écrivez l'adresse du Zima.") && texte(a).contains("Écrivez la clé API."));
        List<EditText> e = champs(a.getWindow().getDecorView());
        e.get(0).setText(zima.adresse().replace("http://", ""));
        e.get(1).setText("mauvaise");
        toucher(a, "Tester la connexion");
        attendre(() -> texte(a).contains("refuse la clé API"));
        e.get(1).setText(CLE);
        toucher(a, "Tester la connexion");
        attendre(() -> texte(a).contains("Connexion réussie. Produits suivis pour leur prix : 3."));
        montrer(a, "reglages-zima");
        zima.page = "<html>Autre logiciel</html>";
        toucher(a, "Tester la connexion");
        attendre(() -> texte(a).contains("ce n'est pas l'API de changedetection.io"));
        assertEquals(zima.adresse(), depot.adresse());
        assertEquals(CLE, depot.cle());
    }

    @Test public void laCleNeSuitPasUneRedirection() throws Exception {
        try (FauxZima ailleurs = new FauxZima()) {
            zima.redirection = ailleurs.adresse() + "/api/v1/watch";
            Zima.Echec e = assertThrows(Zima.Echec.class, () -> new Zima(zima.adresse(), CLE).lister());
            assertEquals(Zima.Panne.AUTRE_LOGICIEL, e.panne);
            assertTrue(ailleurs.demandes.isEmpty());
        }
    }

    @Test public void changerDeZimaOublieLesPrix() throws Exception {
        ouvrir();
        depot.regler(depot.adresse(), "autre");
        assertEquals(3, depot.achats().size());
        depot.regler("http://10.0.0.2:5005", CLE);
        assertTrue(depot.achats().isEmpty());
        assertEquals(0, depot.quand());
    }

    /** La clé vit dans « zima.xml », que les deux générations de règles de sauvegarde doivent exclure. */
    @Test public void laCleResteSurLeTelephone() throws Exception {
        assertEquals(CLE, c.getSharedPreferences("zima", 0).getString("cle", ""));
        assertFalse(c.getSharedPreferences("monpanier", 0).getAll().toString().contains(CLE));
        for (int[] regle : new int[][] {{R.xml.sauvegarde, 1}, {R.xml.sauvegarde_12, 2}}) {
            int exclusions = 0;
            XmlPullParser x = c.getResources().getXml(regle[0]);
            for (int t = x.getEventType(); t != XmlPullParser.END_DOCUMENT; t = x.next()) {
                if (t == XmlPullParser.START_TAG && x.getName().equals("exclude") && "zima.xml".equals(x.getAttributeValue(null, "path"))
                        && "sharedpref".equals(x.getAttributeValue(null, "domain"))) exclusions++;
            }
            assertEquals(regle[1], exclusions);
        }
    }

    @Test public void glisserChangeDOnglet() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        glisser(a, 600, 200, 900, 1300);
        assertFalse("un défilement vertical ne change pas d'onglet", a.surAchats());
        glisser(a, 600, 200, 900, 930);
        assertTrue(a.surAchats());
        glisser(a, 200, 600, 900, 930);
        assertFalse(a.surAchats());
    }

    private static void glisser(Activity a, float x1, float x2, float y1, float y2) {
        long t = SystemClock.uptimeMillis();
        a.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x1, y1, 0));
        for (int i = 1; i <= 10; i++) {
            a.dispatchTouchEvent(MotionEvent.obtain(t, t + i * 10, MotionEvent.ACTION_MOVE, x1 + (x2 - x1) * i / 10, y1 + (y2 - y1) * i / 10, 0));
        }
        a.dispatchTouchEvent(MotionEvent.obtain(t, t + 110, MotionEvent.ACTION_UP, x2, y2, 0));
    }
}
