package be.monpanier.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class CoeurTest {
    private static final String JOUR = "2026-12-26";

    private static List<JSONObject> cas(String nom) throws Exception {
        String texte = new String(Files.readAllBytes(Paths.get(System.getProperty("cas"))), StandardCharsets.UTF_8);
        JSONArray t = new JSONObject(texte).getJSONArray(nom);
        List<JSONObject> r = new ArrayList<>();
        for (int i = 0; i < t.length(); i++) r.add(t.getJSONObject(i));
        return r;
    }

    @Test public void comparer() throws Exception {
        for (JSONObject c : cas("comparer")) {
            JSONObject p = c.getJSONObject("promo");
            Promo promo = new Promo("x", p.getString("nom"), p.optString("marque"), p.optString("ean"), p.getString("enseigne"),
                    p.optString("pays", "BE"), "",
                    p.getDouble("prix"), null, null, null, null, false, p.optBoolean("bio"), "", "", null, null);
            Promo.Niveau n = Coeur.comparer(Coeur.depuisJson(c.getJSONObject("attente")), promo);
            assertEquals(c.getString("quoi"), c.isNull("attendu") ? null : c.getString("attendu"),
                    n == null ? null : n.name().toLowerCase());
        }
    }

    @Test public void requetes() throws Exception {
        for (JSONObject c : cas("requetes")) {
            assertEquals(c.getJSONArray("attendu").toString(),
                    new JSONArray(Coeur.requetes(Coeur.depuisJson(c.getJSONObject("attente")))).toString());
        }
    }

    @Test public void codes() throws Exception {
        for (JSONObject c : cas("codes")) {
            assertEquals(c.getString("lu"), c.isNull("attendu") ? null : c.getString("attendu"),
                    Coeur.lireCode(c.getString("lu")));
        }
    }

    private static Promo normal(JSONObject o) throws Exception {
        return new Promo(o.optString("cle"), o.getString("nom"), "", o.getString("ean"), o.getString("enseigne"), "BE", "", o.getDouble("prix"), null, null,
                "2026-12-27", null, false, false, o.getString("quantite"), "", null,
                Promo.Niveau.valueOf(o.getString("niveau").toUpperCase(java.util.Locale.ROOT)));
    }

    @Test public void prixNormalLeMoinsCher() throws Exception {
        for (JSONObject c : cas("moinsCher")) {
            List<Promo> normaux = new java.util.ArrayList<>();
            for (int i = 0; i < c.getJSONArray("normaux").length(); i++) normaux.add(normal(c.getJSONArray("normaux").getJSONObject(i)));
            Promo p = Coeur.moinsCher(normaux, c.isNull("promo") ? null : normal(c.getJSONObject("promo")));
            assertEquals(c.getString("quoi"), c.isNull("attendu") ? null : c.getString("attendu"), p == null ? null : p.enseigne());
        }
    }

    @Test public void contenances() throws Exception {
        String texte = new String(Files.readAllBytes(Paths.get(System.getProperty("cas"))), StandardCharsets.UTF_8);
        JSONArray t = new JSONObject(texte).getJSONArray("contenances");
        for (int i = 0; i < t.length(); i++) {
            Coeur.Contenance c = Coeur.contenance(t.getJSONArray(i).getString(0));
            String base = t.getJSONArray(i).getString(1);
            assertEquals(base.isEmpty() ? null : new Coeur.Contenance(base, t.getJSONArray(i).getDouble(2)), c);
        }
    }

    @Test public void prixNormauxEtMemoire() {
        Attente a = new Attente("a", "riz", "", "", 1.0, List.of("Colruyt", "Lidl", "Aldi"));
        List<Promo> lus = Coeur.prixNormaux(a, List.of(riz("Colruyt", 2, 3.0, null), riz("Delhaize", 1, 2.0, null)),
                List.of(riz("Lidl", 2.5, null, "2026-12-01")),
                List.of(riz("Colruyt", 9, null, "2026-12-02"), riz("Aldi", 1, null, "2026-01-01")), "2026-12-27");
        assertEquals(2, lus.size());
        assertEquals("Colruyt 3.0 2026-12-27", lus.get(0).enseigne() + " " + lus.get(0).prix() + " " + lus.get(0).debut());
        assertEquals("Lidl", lus.get(1).enseigne());
    }

    private static Promo riz(String enseigne, double prix, Double avant, String vu) {
        return new Promo(enseigne, "Riz", "", "", enseigne, "BE", "", prix, avant, null, vu, null, false, false, "1 kg", "", null,
                Promo.Niveau.EXACT);
    }

    @Test public void relevesFrancais() throws Exception {
        for (JSONObject c : cas("releves")) {
            Promo p = Coeur.lireReleve(c.getJSONObject("brut"));
            if (c.isNull("attendu")) { assertNull(p); continue; }
            JSONObject a = c.getJSONObject("attendu");
            assertEquals(a.getString("cle"), p.cle());
            assertEquals(a.getString("enseigne"), p.enseigne());
            assertEquals(a.getString("ville"), p.ville());
            assertEquals(a.getString("pays"), p.pays());
            assertEquals((Integer) a.getInt("reduction"), p.reduction());
            assertEquals(a.getString("condition"), p.condition());
            assertEquals(a.getBoolean("bio"), p.bio());
        }
    }

    @Test public void catalogues() throws Exception {
        for (JSONObject c : cas("catalogues")) {
            assertEquals(c.getString("attendu"), Coeur.lienCatalogues(Coeur.depuisJson(c.getJSONObject("attente")), c.optString("enseigne")));
        }
    }

    @Test public void fiches() throws Exception {
        for (JSONObject c : cas("fiches")) {
            Coeur.Fiche f = Coeur.lireFiche(c.getJSONObject("fiche"));
            assertEquals(c.getJSONArray("attendu").toString(), new JSONArray(List.of(f.produit(), f.marque())).toString());
        }
    }

    @Test public void suggerer() throws Exception {
        String texte = new String(Files.readAllBytes(Paths.get(System.getProperty("cas"))), StandardCharsets.UTF_8);
        Catalogue catalogue = new Catalogue(new JSONObject(texte).getJSONArray("catalogue"));
        for (JSONObject c : cas("suggerer")) {
            JSONArray r = new JSONArray();
            for (Catalogue.Ligne l : Catalogue.suggerer(catalogue.produits, c.getString("saisie"))) r.put(l.produit());
            assertEquals(c.getString("saisie"), c.getJSONArray("attendu").toString(), r.toString());
        }
    }

    @Test public void lire() throws Exception {
        for (JSONObject c : cas("lire")) {
            Promo p = Coeur.lirePromo(c.getJSONObject("brut"), JOUR);
            if (c.isNull("attendu")) { assertNull(c.getString("quoi"), p); continue; }
            JSONObject a = c.getJSONObject("attendu");
            assertNotNull(c.getString("quoi"), p);
            assertEquals(a.getString("cle"), p.cle());
            assertEquals(a.getString("enseigne"), p.enseigne());
            assertEquals(a.optString("condition"), p.condition());
            assertEquals(a.getBoolean("aVenir"), p.aVenir());
            assertEquals(a.isNull("reduction") ? null : (Integer) a.getInt("reduction"), p.reduction());
        }
    }

    @Test public void lienDuSite() throws Exception {
        // Lien produit par site/coeur.js.
        List<Attente> r = Coeur.importer("https://exemple.be/#liste=W3sicHJvZHVpdCI6IlDDonRlcyBuwrAgMTIgxZN1ZiIsIm1hcnF1ZSI6IkRlIENlY2NvIiwicHJpeE1heCI6MS41LCJlbnNlaWduZXMiOlsiSW50ZXJtYXJjaMOpIl19XQ");
        assertEquals("Pâtes n° 12 œuf", r.get(0).produit());
        assertEquals(Double.valueOf(1.5), r.get(0).prixMax());
        assertEquals(List.of("Intermarché"), r.get(0).enseignes());
        assertEquals(r.get(0).produit(), Coeur.importer(Coeur.exporter(r)).get(0).produit());
    }
}
