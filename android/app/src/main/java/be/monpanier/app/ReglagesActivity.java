package be.monpanier.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.Set;
import org.json.JSONException;

public class ReglagesActivity extends Activity {
    private Depot depot;
    private TextView etatAlertes;
    private DepotZima zima;
    private TextView titreZima;
    private EditText adresseZima;
    private EditText cleZima;
    private TextView erreurAdresse;
    private TextView erreurCle;
    private TextView retourZima;
    private Button testerZima;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        depot = new Depot(this);
        Alerte.creerCanal(this);
        LinearLayout l = Ui.colonne(this);
        LinearLayout entete = Ui.ligne(this);
        entete.addView(Ui.titre(this, "Réglages", 32), Ui.place(this, 0, 1, 0));
        entete.addView(Ui.bouton(this, "Fermer", false, v -> finish()));
        l.addView(entete, Ui.large(this, 12));

        l.addView(Ui.gras(this, "Alertes", 19, R.color.texte), Ui.large(this, 24));
        etatAlertes = Ui.texte(this, "", 16, R.color.second);
        l.addView(etatAlertes, Ui.large(this, 4));
        l.addView(Ui.bouton(this, "Régler les notifications", false, v ->
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()))), Ui.large(this, 12));

        l.addView(Ui.gras(this, "Pays", 19, R.color.texte), Ui.large(this, 28));
        LinearLayout lignePays = Ui.ligne(this);
        TextView erreurPays = Ui.gras(this, "Gardez au moins un pays.", 15, R.color.erreur);
        erreurPays.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        erreurPays.setVisibility(View.GONE);
        for (String code : new String[] {"BE", "FR"}) {
            CheckBox c = new CheckBox(this);
            c.setText(code.equals("FR") ? "France" : "Belgique");
            c.setTextSize(16);
            c.setTypeface(getResources().getFont(R.font.texte));
            c.setMinHeight(Ui.dp(this, 48));
            c.setChecked(depot.pays().contains(code));
            c.setOnClickListener(v -> {
                Set<String> choisis = depot.pays();
                if (c.isChecked()) choisis.add(code);
                else choisis.remove(code);
                erreurPays.setVisibility(choisis.isEmpty() ? View.VISIBLE : View.GONE);
                if (choisis.isEmpty()) c.setChecked(true);
                else depot.choisirPays(choisis);
            });
            lignePays.addView(c, Ui.place(this, 0, 1, 0));
        }
        l.addView(lignePays, Ui.large(this, 4));
        l.addView(erreurPays);
        l.addView(Ui.texte(this, "Les promos françaises sont en bleu. Elles sont relevées en rayon par des clients et restent rares : "
                + "pour les folders, ouvrez les catalogues ci-dessous ou les liens sous chaque produit.", 16, R.color.second));

        l.addView(Ui.lien(this, "Catalogues des hypers Auchan", "https://www.auchan.fr/catalogue/hypermarche"));
        l.addView(Ui.lien(this, "Catalogues E.Leclerc à Lille (Bonial)", "https://www.bonial.fr/Lille/E-Leclerc/p-r140"));

        ajouterZima(l);

        l.addView(Ui.gras(this, "Taille des articles", 19, R.color.texte), Ui.large(this, 28));
        RadioGroup tailles = new RadioGroup(this);
        tailles.setOrientation(LinearLayout.HORIZONTAL);
        for (boolean reduite : new boolean[] {false, true}) {
            RadioButton r = new RadioButton(this);
            r.setId(View.generateViewId());
            r.setText(reduite ? "Réduite" : "Normale");
            r.setTextSize(16);
            r.setTypeface(getResources().getFont(R.font.texte));
            r.setMinHeight(Ui.dp(this, 48));
            tailles.addView(r, new RadioGroup.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            r.setChecked(depot.tailleReduite() == reduite);
            r.setOnClickListener(v -> depot.choisirTaille(reduite));
        }
        l.addView(tailles, Ui.large(this, 4));
        l.addView(Ui.texte(this, "En taille réduite, touchez un article pour voir ses détails.", 16, R.color.second));

        l.addView(Ui.gras(this, "Passer ma liste sur un autre appareil", 19, R.color.texte), Ui.large(this, 28));
        l.addView(Ui.texte(this, "Votre liste reste sur ce téléphone. Envoyez ce code vers l'autre appareil, puis collez-le dans les Réglages du site ou de l'application.",
                16, R.color.second), Ui.large(this, 4));
        l.addView(Ui.bouton(this, "Envoyer le code", true, v -> partager()), Ui.large(this, 12));
        EditText recu = Ui.champ(l, "Code ou lien reçu", android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        TextView retour = Ui.texte(this, "", 16, R.color.texte);
        retour.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        l.addView(Ui.bouton(this, "Ajouter cette liste", false, v -> {
            try {
                int n = depot.ajouter(Coeur.importer(recu.getText().toString())).size();
                retour.setText(n == 0 ? "Ces produits sont déjà dans votre liste." : "Produits ajoutés : " + n + ".");
                recu.setText("");
            } catch (JSONException e) {
                retour.setText("Ce code n'est pas complet. Recopiez-le en entier depuis l'autre appareil.");
            }
        }), Ui.large(this, 12));
        l.addView(retour, Ui.large(this, 8));
        l.addView(Ui.gras(this, "Noms proposés pendant la saisie", 19, R.color.texte), Ui.large(this, 28));
        TextView odbl = Ui.texte(this, "Tirés d'Open Food Facts, Open Beauty Facts et Open Products Facts, sous licence ODbL. Un code scanné y est recherché.",
                16, R.color.second);
        odbl.setMinHeight(Ui.dp(this, 48));
        odbl.setOnClickListener(v -> Ui.ouvrir(this, "https://be.openfoodfacts.org/"));
        l.addView(odbl, Ui.large(this, 4));
        l.addView(Ui.texte(this, "Version " + BuildConfig.VERSION_NAME + " du " + BuildConfig.DATE_VERSION, 15,
                R.color.second), Ui.large(this, 28));

        ScrollView s = new ScrollView(this);
        s.addView(l);
        Ui.montrer(this, s);
        if (b == null && getIntent().getBooleanExtra("zima", false)) {
            adresseZima.requestFocus();
            titreZima.post(() -> s.scrollTo(0, titreZima.getTop()));
        }
    }

    private void ajouterZima(LinearLayout l) {
        zima = new DepotZima(this);
        titreZima = Ui.gras(this, "Autres achats, sur votre Zima", 19, R.color.texte);
        l.addView(titreZima, Ui.large(this, 28));
        l.addView(Ui.texte(this, "L'adresse et la clé restent sur ce téléphone. La clé se trouve dans changedetection.io, Settings, onglet API.",
                16, R.color.second), Ui.large(this, 4));
        adresseZima = Ui.champ(l, "Adresse du Zima (ex. 192.168.1.20, port 5005)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        adresseZima.setText(zima.adresse());
        erreurAdresse = Ui.erreur(l);
        cleZima = Ui.champ(l, "Clé API", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        cleZima.setText(zima.cle());
        cleZima.setSaveEnabled(false); // la clé ne passe pas par l'état que le système garde de l'écran
        cleZima.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        erreurCle = Ui.erreur(l);
        retourZima = Ui.gras(this, "", 16, R.color.texte);
        retourZima.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        testerZima = Ui.bouton(this, "Tester la connexion", false, v -> tester());
        l.addView(testerZima, Ui.large(this, 12));
        l.addView(retourZima, Ui.large(this, 8));
    }

    /** Garde l'adresse et la clé si elles sont lisibles ; deux champs vides oublient le Zima. */
    private boolean garderZima() {
        String saisie = adresseZima.getText().toString().trim();
        String cle = cleZima.getText().toString().trim();
        String adresse = saisie.isEmpty() ? "" : Zima.lireAdresse(saisie);
        boolean cleFausse = !cle.isEmpty() && !Zima.cleValable(cle);
        Ui.afficher(erreurAdresse, adresse == null ? "Écrivez une adresse, par exemple 192.168.1.20." : null);
        Ui.afficher(erreurCle, cleFausse ? "Cette clé contient un espace ou un caractère inattendu. Recopiez-la." : null);
        if (adresse == null || cleFausse) return false;
        zima.regler(adresse, cle);
        return true;
    }

    private void tester() {
        retourZima.setText("");
        if (!garderZima()) return;
        if (!zima.regle()) {
            if (zima.adresse().isEmpty()) Ui.afficher(erreurAdresse, "Écrivez l'adresse du Zima.");
            if (zima.cle().isEmpty()) Ui.afficher(erreurCle, "Écrivez la clé API.");
            return;
        }
        adresseZima.setText(zima.adresse());
        testerZima.setEnabled(false);
        testerZima.setAlpha(.5f);
        retourZima.setTextColor(getColor(R.color.texte));
        retourZima.setText("Test en cours…");
        int[] produits = new int[1];
        Zima.lancer(zima, z -> produits[0] = z.lister().size(), echec -> {
            if (isDestroyed()) return;
            testerZima.setEnabled(true);
            testerZima.setAlpha(1);
            retourZima.setTextColor(getColor(echec == null ? R.color.texte : R.color.erreur));
            retourZima.setText(echec == null ? "Connexion réussie. Produits suivis pour leur prix : " + produits[0] + "." : echec.message());
        });
    }

    @Override protected void onPause() {
        super.onPause();
        garderZima();
    }

    @Override protected void onResume() {
        super.onResume();
        etatAlertes.setText(Alerte.permise(this)
                ? "Actives. Vos produits sont vérifiés environ deux fois par jour, même application fermée."
                : "Bloquées. Autorisez les notifications pour être averti d'une promo.");
    }

    private void partager() {
        List<Attente> attentes = depot.attentes();
        try {
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "liste=" + Coeur.exporter(attentes)), "Envoyer ma liste"));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
