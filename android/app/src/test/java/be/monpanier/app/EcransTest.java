package be.monpanier.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.TextView;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;

/** Ouvre chaque écran avec de vraies vues. Avec -Dcaptures=dossier, enregistre aussi des images. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "fr-w392dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EcransTest {
    private static final String FIN = "2099-12-31";
    private Context c;
    private Depot depot;
    private final Attente pates = new Attente("a", "Spaghetti n° 12 bio", "De Cecco", "", null, List.of());
    private final Attente cafe = new Attente("b", "Café moulu", "", "", 6.0, List.of("Colruyt", "Delhaize"));
    private final Attente lessive = new Attente("c", "Lessive", "", "", null, List.of());

    private static Promo promo(String cle, String nom, String enseigne, double prix, double avant, Promo.Niveau n) {
        return new Promo(cle + "|" + FIN, nom, "", "", enseigne, "BE", "", prix, avant, 50, null, FIN, false, false, "500 g",
                "par pièce, pour 2 achetés", null, n);
    }

    @Before public void preparer() {
        c = RuntimeEnvironment.getApplication();
        depot = new Depot(c);
        depot.enregistrer(List.of(lessive, pates, cafe));
        long t = System.currentTimeMillis();
        depot.noter("a", new Depot.Resultat(t, List.of(
                promo("1", "De Cecco Pasta of Gnocchi di patate", "Intermarché", .97, 1.95, Promo.Niveau.POSSIBLE)), false));
        depot.noter("b", new Depot.Resultat(t, List.of(
                promo("2", "Koffie Dessert gemalen", "Colruyt", 5.49, 10.98, Promo.Niveau.EXACT)), false));
        depot.noter("c", new Depot.Resultat(t, List.of(), false));
    }

    private static void textes(View v, StringBuilder s) {
        if (v instanceof TextView t && v.getVisibility() == View.VISIBLE) s.append(t.getText()).append('\n');
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) textes(g.getChildAt(i), s);
    }

    private static <T extends TextView> T trouver(View v, Class<T> type, String texte) {
        if (type.isInstance(v) && ((TextView) v).getText().toString().equals(texte)) return type.cast(v);
        if (v instanceof ViewGroup g) {
            for (int i = 0; i < g.getChildCount(); i++) {
                T r = trouver(g.getChildAt(i), type, texte);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static String montrer(Activity a, String nom) throws Exception {
        View v = a.getWindow().getDecorView();
        String dossier = System.getProperty("captures");
        if (dossier != null) {
            Bitmap image = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
            v.draw(new Canvas(image));
            try (FileOutputStream f = new FileOutputStream(new File(dossier, nom + ".png"))) {
                image.compress(Bitmap.CompressFormat.PNG, 100, f);
            }
        }
        StringBuilder s = new StringBuilder();
        textes(v, s);
        return s.toString();
    }

    @Test public void listeLesPromosSuresDAbord() throws Exception {
        String t = montrer(Robolectric.buildActivity(MainActivity.class).setup().get(), "liste");
        assertTrue(t, t.contains("Café moulu") && t.indexOf("Café moulu") < t.indexOf("Spaghetti"));
        assertTrue(t, t.contains("à vérifier") && t.contains("PrijsProfeet"));
    }

    @Test @Config(qualifiers = "+night") public void listeEnSombre() throws Exception {
        montrer(Robolectric.buildActivity(MainActivity.class).setup().get(), "liste-sombre");
    }

    @Test public void prixNormal() throws Exception {
        String hier = java.time.LocalDate.parse(Source.aujourdhui()).minusDays(1).toString();
        Promo cafe = depot.resultat("b").trouvees().get(0);
        depot.noterNormaux("b", List.of(cafe.normale(10.98, Source.aujourdhui(), Promo.Niveau.EXACT),
                new Promo("x", "Café", "", "", "Delhaize", "BE", "", 7.99, null, null, hier, null, false, false, "500 g", "", null,
                        Promo.Niveau.EXACT)));
        depot.noterNormaux("c", List.of(new Promo("y", "Lessive", "", "", "Lidl", "FR", "Lille", 4.5, null, null, hier, null, false, false,
                "1 l", "", null, Promo.Niveau.EXACT)));
        String t = montrer(Robolectric.buildActivity(MainActivity.class).setup().get(), "prix-normal").replace('\u00a0', ' ');
        assertTrue(t, t.contains("Prix normal le moins cher : 7,99 € chez Delhaize, vu le ") && t.contains("La promo est 2,50 € moins chère."));
        depot.choisirTaille(true);
        t = montrer(Robolectric.buildActivity(MainActivity.class).setup().get(), "prix-normal-reduit").replace('\u00a0', ' ');
        assertTrue(t, t.contains("prix normal 7,99 €") && t.contains("Pas de promo pour le moment, prix normal 4,50 €"));
    }

    @Test public void ecrireSonPrixNormal() throws Exception {
        depot.noter("c", new Depot.Resultat(System.currentTimeMillis(), List.of(new Promo("z|" + FIN, "Wasmiddel", "", "", "Aldi", "BE",
                "", 4.0, null, null, null, FIN, false, false, "1 l", "", null, Promo.Niveau.EXACT)), false));
        depot.enregistrer(List.of(lessive));
        MainActivity liste = Robolectric.buildActivity(MainActivity.class).setup().get();
        String t = montrer(liste, "prix-inconnu");
        assertTrue(t, t.contains("Prix normal inconnu pour ce format."));
        trouver(liste.getWindow().getDecorView(), TextView.class, "Indiquer le prix normal").performClick();

        SaisieActivity a = Robolectric.buildActivity(SaisieActivity.class,
                Shadows.shadowOf(liste).getNextStartedActivity()).setup().get();
        EditText champ = (EditText) a.getWindow().getDecorView().findFocus();
        champ.setText("6,50");
        montrer(a, "saisie-prix-normal");
        trouver(a.getWindow().getDecorView(), TextView.class, "Enregistrer").performClick();

        Attente lue = depot.attentes().get(0);
        assertEquals("c", lue.id()); // les promos déjà lues restent
        assertEquals((Double) 6.5, lue.prixNormal());
        t = montrer(Robolectric.buildActivity(MainActivity.class).setup().get(), "prix-ecrit").replace('\u00a0', ' ');
        assertTrue(t, t.contains("Prix normal le moins cher : 6,50 €, votre prix.") && t.contains("La promo est 2,50 € moins chère."));
    }

    private void ajouterPromoFrancaise() {
        Depot.Resultat r = depot.resultat("a");
        List<Promo> promos = new ArrayList<>();
        promos.add(new Promo("fr-1|" + FIN, "Spaghetti n°12 bio", "De Cecco", "", "Carrefour", "FR", "Lille", 1.19, 1.99, 40,
                "2026-12-24", null, false, true, "500 g", "", null, Promo.Niveau.EXACT));
        promos.addAll(r.trouvees());
        depot.noter("a", new Depot.Resultat(r.quand(), promos, false));
    }

    @Test public void promoFrancaise() throws Exception {
        ajouterPromoFrancaise();
        depot.noter("b", new Depot.Resultat(System.currentTimeMillis(), List.of(), false));
        String t = montrer(Robolectric.buildActivity(MainActivity.class).setup().get(), "liste-france");
        assertTrue(t, t.contains("Carrefour, France") && t.contains("Vu le 24 décembre à Lille"));
        depot.choisirTaille(true);
        montrer(Robolectric.buildActivity(MainActivity.class).setup().get(), "liste-france-reduite");
    }

    @Test public void choisirLesPays() {
        View v = Robolectric.buildActivity(ReglagesActivity.class).setup().get().getWindow().getDecorView();
        trouver(v, CheckBox.class, "France").performClick();
        assertEquals(Set.of("BE"), depot.pays());
        assertNull(depot.resultat("a"));
        trouver(v, CheckBox.class, "Belgique").performClick();
        assertEquals(Set.of("BE"), depot.pays());
        assertTrue(trouver(v, CheckBox.class, "Belgique").isChecked());
        assertTrue(trouver(v, TextView.class, "Gardez au moins un pays.").isShown());
    }

    @Test public void tailleReduite() throws Exception {
        Activity reglages = Robolectric.buildActivity(ReglagesActivity.class).setup().get();
        trouver(reglages.getWindow().getDecorView(), RadioButton.class, "Réduite").performClick();
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        String t = montrer(a, "liste-reduite");
        assertTrue(t, t.contains("Café moulu") && t.contains("Lessive") && t.contains("à vérifier"));
        assertNull(trouver(v, TextView.class, "Retirer"));
        ((View) trouver(v, TextView.class, "Café moulu").getParent().getParent()).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(trouver(v, TextView.class, "Retirer"));
        montrer(a, "liste-reduite-ouverte");
    }

    @Test public void retirerPuisAnnuler() {
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        trouver(v, TextView.class, "Retirer").performClick();
        AlertDialog question = ShadowAlertDialog.getLatestAlertDialog();
        question.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(3, depot.attentes().size());
        trouver(v, TextView.class, "Retirer").performClick();
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2, depot.attentes().size());
        trouver(v, TextView.class, "Annuler").performClick();
        assertEquals(List.of("c", "a", "b"), depot.attentes().stream().map(Attente::id).toList());
    }

    @Test public void saisieRefuseLeVideEtLeDoublonPuisAjoute() throws Exception {
        Activity a = Robolectric.buildActivity(SaisieActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        TextView ajouter = trouver(v, TextView.class, "Ajouter");
        ajouter.performClick();
        assertTrue(montrer(a, "saisie").contains("Écrivez le nom du produit."));
        EditText produit = trouver(v, EditText.class, "");
        produit.setText("lessive");
        ajouter.performClick();
        assertFalse(a.isFinishing());
        produit.setText("Riz");
        ajouter.performClick();
        assertTrue(a.isFinishing());
        assertEquals("Riz", depot.attentes().get(0).produit());
    }

    @Test public void choisirDansLaListeRemplitLaMarque() {
        Activity a = Robolectric.buildActivity(SaisieActivity.class).setup().get();
        AutoCompleteTextView produit = trouver(a.getWindow().getDecorView(), AutoCompleteTextView.class, "");
        List<Catalogue.Ligne> l = Catalogue.suggerer(Catalogue.lire(c).produits, "de cecco spagh");
        assertEquals("De Cecco", l.get(0).marque());
        ListView liste = new ListView(a);
        liste.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_list_item_1, l));
        produit.getOnItemClickListener().onItemClick(liste, null, 0, 0);
        assertNotNull(trouver(a.getWindow().getDecorView(), AutoCompleteTextView.class, "De Cecco"));
        liste.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_list_item_1,
                List.of(Catalogue.Ligne.de("Nutella", ""))));
        produit.getOnItemClickListener().onItemClick(liste, null, 0, 0);
        assertNull(trouver(a.getWindow().getDecorView(), AutoCompleteTextView.class, "De Cecco"));
    }

    @Test public void unCodeScanneEstGardeAvecLeProduit() {
        SaisieActivity a = Robolectric.buildActivity(SaisieActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        a.recevoir("https://www.exemple.be/");
        assertNull(trouver(v, TextView.class, "Code-barres 8001250008749"));
        a.recevoir("8001250008749");
        a.remplir(new Coeur.Fiche("Spaghetti n12", "De Cecco"));
        assertTrue(trouver(v, TextView.class, "Code-barres 8001250008749").isShown());
        trouver(v, TextView.class, "Ajouter").performClick();
        assertEquals("8001250008749", depot.attentes().get(0).ean());
        assertEquals("De Cecco", depot.attentes().get(0).marque());
    }

    /** Le viseur passe devant l'application, qu'Android arrête pendant ce temps. */
    @Test public void leCodeArriveAlorsQueLeViseurCacheLEcran() {
        ActivityController<SaisieActivity> ecran = Robolectric.buildActivity(SaisieActivity.class).setup();
        TaskCompletionSource<String> scan = new TaskCompletionSource<>();
        ecran.get().suivre(scan.getTask());
        ecran.pause().stop();
        scan.setResult("5425027280153");
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        ecran.restart().start().resume();
        assertTrue(trouver(ecran.get().getWindow().getDecorView(), TextView.class, "Code-barres 5425027280153").isShown());
    }

    @Test public void leCodeArriveApresUneRotation() {
        ActivityController<SaisieActivity> ecran = Robolectric.buildActivity(SaisieActivity.class).setup();
        TaskCompletionSource<String> scan = new TaskCompletionSource<>();
        ecran.get().suivre(scan.getTask());
        ecran.recreate();
        scan.setResult("5425027280153");
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(trouver(ecran.get().getWindow().getDecorView(), TextView.class, "Code-barres 5425027280153").isShown());
    }

    @Test public void unScanSansResultatLeDit() {
        SaisieActivity a = Robolectric.buildActivity(SaisieActivity.class).setup().get();
        a.suivre(Tasks.forCanceled());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(trouver(a.getWindow().getDecorView(), TextView.class, "Aucun code lu.").isShown());
    }

    @Test public void modifierGardeLaPlace() {
        Activity a = Robolectric.buildActivity(SaisieActivity.class, new Intent().putExtra("id", "b")).setup().get();
        trouver(a.getWindow().getDecorView(), TextView.class, "Enregistrer").performClick();
        Attente r = depot.attentes().get(2);
        assertEquals("Café moulu", r.produit());
        assertEquals(List.of("Colruyt", "Delhaize"), r.enseignes());
    }

    @Test public void reglages() throws Exception {
        assertTrue(montrer(Robolectric.buildActivity(ReglagesActivity.class).setup().get(), "reglages").contains("Version "));
    }

    @Test public void uneAlerteParPromo() {
        List<Promo> promos = depot.resultat("b").trouvees();
        assertEquals(1, depot.nouvelles(cafe, promos).size());
        assertEquals(0, depot.nouvelles(cafe, promos).size());
        Alerte.envoyer(c, cafe, promos);
        Notification n = Shadows.shadowOf(c.getSystemService(NotificationManager.class)).getAllNotifications().get(0);
        assertEquals("Café moulu en promo chez Colruyt", n.extras.getString(Notification.EXTRA_TITLE));
        assertNotNull(n.contentIntent);
    }
}
