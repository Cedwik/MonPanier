package be.monpanier.app;

import android.app.Activity;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.json.JSONException;

/** Ajouter ou modifier un produit attendu. */
public class SaisieActivity extends Activity {
    private static WeakReference<SaisieActivity> actuel = new WeakReference<>(null);

    private Depot depot;
    private Attente ancienne;
    private EditText produit;
    private AutoCompleteTextView marque;
    private String marqueProposee = "";
    private String ean = "";
    private boolean recherche;
    private TextView etatScan;
    private LinearLayout ligneCode;
    private TextView texteCode;
    private EditText prix;
    private EditText prixNormal;
    private EditText contenance;
    private TextView erreurProduit;
    private TextView erreurPrix;
    private TextView erreurPrixNormal;
    private TextView erreurContenance;
    private final List<CheckBox> enseignes = new ArrayList<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        actuel = new WeakReference<>(this);
        depot = new Depot(this);
        String id = getIntent().getStringExtra("id");
        for (Attente a : depot.attentes()) if (a.id().equals(id)) ancienne = a;

        LinearLayout champs = Ui.colonne(this);
        champs.addView(Ui.titre(this, ancienne == null ? "Quel produit attendez\u2060-\u2060vous en promo\u00a0?"
                : "Modifier ce produit", 36), Ui.large(this, 16));
        champs.addView(Ui.bouton(this, "Scanner un code", false, v -> scanner()), Ui.large(this, 16));
        etatScan = Ui.gras(this, "", 16, R.color.texte);
        etatScan.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        etatScan.setVisibility(View.GONE);
        champs.addView(etatScan, Ui.large(this, 12));
        AutoCompleteTextView choixProduit = Ui.champAvecChoix(champs, "Produit", new ChoixAdapter(this, c -> c.produits));
        produit = choixProduit;
        produit.setFilters(new InputFilter[] {new InputFilter.LengthFilter(80)});
        erreurProduit = Ui.erreur(champs);
        marque = Ui.champAvecChoix(champs, "Marque (facultatif, mais plus précis)", new ChoixAdapter(this, c -> c.marques));
        ligneCode = Ui.ligne(this);
        texteCode = Ui.texte(this, "", 16, R.color.second);
        ligneCode.addView(texteCode, Ui.place(this, 0, 1, 0));
        ligneCode.addView(Ui.bouton(this, "Oublier", false, v -> noterCode("")));
        champs.addView(ligneCode, Ui.large(this, 12));
        choixProduit.setOnItemClickListener((liste, v, i, n) -> {
            noterCode("");
            String m = ((Catalogue.Ligne) liste.getItemAtPosition(i)).marque();
            // Une marque tapée à la main reste ; celle d'un choix précédent est remplacée.
            if (!m.isEmpty() || marque.getText().toString().equals(marqueProposee)) {
                marque.setText(m, false);
                marqueProposee = m;
            }
        });
        marque.setFilters(new InputFilter[] {new InputFilter.LengthFilter(60)});
        prix = champPrix(champs, "Prix maximum, en euros (facultatif)");
        erreurPrix = Ui.erreur(champs);
        prixNormal = champPrix(champs, "Prix normal, en euros (pour voir la différence)");
        erreurPrixNormal = Ui.erreur(champs);
        contenance = Ui.champ(champs, "Prix normal pour quelle contenance ? (ex. 500 g)", InputType.TYPE_CLASS_TEXT);
        contenance.setFilters(new InputFilter[] {new InputFilter.LengthFilter(20)});
        erreurContenance = Ui.erreur(champs);
        champs.addView(Ui.gras(this, "Enseignes (aucune cochée : toutes)", 16, R.color.texte), Ui.large(this, 16));
        List<String> noms = new ArrayList<>(Coeur.ENSEIGNES);
        if (depot.pays().contains("FR") || (ancienne != null
                && ancienne.enseignes().stream().anyMatch(Coeur.ENSEIGNES_FRANCE::contains))) noms.addAll(Coeur.ENSEIGNES_FRANCE);
        for (int i = 0; i < noms.size(); i += 2) {
            LinearLayout ligne = Ui.ligne(this);
            for (String nom : noms.subList(i, i + 2)) {
                CheckBox c = new CheckBox(this);
                c.setText(nom);
                c.setTextSize(16);
                c.setTypeface(getResources().getFont(R.font.texte));
                c.setMinHeight(Ui.dp(this, 48));
                enseignes.add(c);
                ligne.addView(c, Ui.place(this, 0, 1, 0));
            }
            champs.addView(ligne);
        }
        if (ancienne != null && b == null) {
            choixProduit.setText(ancienne.produit(), false);
            marque.setText(ancienne.marque(), false);
            if (ancienne.prixMax() != null) prix.setText(String.valueOf(ancienne.prixMax()).replace('.', ','));
            if (ancienne.prixNormal() != null) prixNormal.setText(String.valueOf(ancienne.prixNormal()).replace('.', ','));
            contenance.setText(ancienne.contenance());
            for (CheckBox c : enseignes) c.setChecked(ancienne.enseignes().contains(c.getText().toString()));
        }

        noterCode(b != null ? b.getString("ean", "") : ancienne != null ? ancienne.ean() : "");
        // Un nom effacé annonce un autre produit : l'ancien code ne doit pas le suivre.
        produit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int debut, int avant, int apres) {}
            @Override public void onTextChanged(CharSequence s, int debut, int avant, int apres) {
                if (s.length() == 0 && avant > 0) noterCode("");
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        ScrollView defilement = new ScrollView(this);
        defilement.setVerticalScrollBarEnabled(false);
        defilement.addView(champs);
        LinearLayout racine = Ui.colonne(this);
        racine.addView(defilement, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout actions = Ui.ligne(this);
        actions.addView(Ui.bouton(this, "Annuler", false, v -> finish()));
        LinearLayout.LayoutParams p = Ui.place(this, 0, 1, 0);
        p.setMarginStart(Ui.dp(this, 12));
        actions.addView(Ui.bouton(this, ancienne == null ? "Ajouter" : "Enregistrer", true, v -> valider()), p);
        LinearLayout.LayoutParams pa = Ui.large(this, 8);
        pa.bottomMargin = Ui.dp(this, 12);
        racine.addView(actions, pa);
        Ui.montrer(this, racine);
        produit.requestFocus();
        if (b != null && b.getBoolean("recherche")) chercher(ean);
        if (b == null && getIntent().getBooleanExtra("scanner", false)) scanner();
        if (b == null && getIntent().getBooleanExtra("prixNormal", false)) prixNormal.requestFocus();
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("ean", ean);
        b.putBoolean("recherche", recherche);
    }

    private void noterCode(String code) {
        ean = code;
        texteCode.setText("Code-barres " + code);
        ligneCode.setVisibility(code.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void dire(String message) {
        etatScan.setText(message);
        etatScan.setVisibility(View.VISIBLE);
    }

    /** Le viseur est celui des services Google Play : l'application n'a pas besoin d'accéder à l'appareil photo. */
    private void scanner() {
        suivre(GmsBarcodeScanning.getClient(this, new GmsBarcodeScannerOptions.Builder().enableAutoZoom().build())
                .startScan().continueWith(t -> String.valueOf(t.getResult().getRawValue())));
    }

    void suivre(Task<String> scan) {
        // Jamais addOnSuccessListener(this, …) : Android arrête cet écran pendant que le viseur est devant,
        // et une écoute liée à l'écran disparaît alors sans rien transmettre.
        scan.addOnSuccessListener(lu -> transmettre(ecran -> ecran.recevoir(lu)))
                .addOnCanceledListener(() -> transmettre(ecran -> ecran.dire("Aucun code lu.")))
                .addOnFailureListener(e -> transmettre(ecran -> ecran.dire("Le scanner n'est pas encore prêt. Vérifiez la connexion et "
                        + "les services Google Play, puis recommencez dans une minute.")));
    }

    /** L'écran a pu être recréé entre-temps (rotation, mémoire) : le résultat va à celui qui existe maintenant. */
    private static void transmettre(Consumer<SaisieActivity> suite) {
        SaisieActivity ecran = actuel.get();
        if (ecran != null && !ecran.isDestroyed()) suite.accept(ecran);
    }

    /** Suite d'un scan : une liste partagée est importée, un code produit remplit le formulaire. */
    void recevoir(String lu) {
        if (lu.contains("liste=")) {
            try {
                int n = depot.ajouter(Coeur.importer(lu)).size();
                dire(n == 0 ? "Ces produits sont déjà dans votre liste." : "Produits ajoutés : " + n + ".");
            } catch (JSONException e) {
                dire("Cette liste n'est pas lisible.");
            }
            return;
        }
        String code = Coeur.lireCode(lu);
        if (code == null) {
            dire("Ce code ne désigne pas un produit. Visez le code-barres de l'emballage.");
            return;
        }
        produit.setText("");
        marque.setText("");
        chercher(code);
    }

    private void chercher(String code) {
        noterCode(code);
        recherche = true;
        dire("Recherche du produit…");
        Controle.chercherCode(code, (fiche, reponse) -> {
            recherche = false;
            if (isDestroyed() || !ean.equals(code) || produit.length() > 0) return;
            if (fiche != null) remplir(fiche);
            else dire(reponse ? "Produit absent des catalogues. Écrivez son nom, son code est gardé."
                    : "Le catalogue n'a pas répondu. Écrivez le nom du produit, son code est gardé.");
        });
    }

    void remplir(Coeur.Fiche fiche) {
        if (!fiche.produit().isEmpty()) ((AutoCompleteTextView) produit).setText(fiche.produit(), false);
        marque.setText(fiche.marque(), false);
        marqueProposee = fiche.marque();
        dire(fiche.produit().isEmpty() ? "Marque trouvée, mais pas le nom. Écrivez le produit, son code est gardé."
                : "Produit trouvé. Vérifiez le nom, puis ajoutez-le.");
    }

    private static EditText champPrix(LinearLayout champs, String libelle) {
        EditText e = Ui.champ(champs, libelle, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setKeyListener(DigitsKeyListener.getInstance("0123456789,."));
        return e;
    }

    /** null si le champ est vide, NaN si ce n'est pas un prix. */
    private static Double lirePrix(EditText champ) {
        String t = champ.getText().toString().trim().replace(',', '.');
        if (t.isEmpty()) return null;
        try {
            double v = Double.parseDouble(t);
            return v > 0 ? v : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static boolean estFaux(Double prix) {
        return prix != null && prix.isNaN();
    }

    private void valider() {
        String nom = produit.getText().toString().trim();
        Double max = lirePrix(prix);
        Double normal = lirePrix(prixNormal);
        String taille = contenance.getText().toString().trim();
        List<String> cochees = new ArrayList<>();
        for (CheckBox c : enseignes) if (c.isChecked()) cochees.add(c.getText().toString());
        Attente lue = new Attente("", nom, marque.getText().toString().trim(), ean, max, normal, taille, cochees);
        // Identifiant neuf si la recherche change : une vérification déjà lancée ne doit pas s'y appliquer.
        Attente saisie = lue.avecId(ancienne != null && ancienne.memeRecherche(lue) ? ancienne.id() : UUID.randomUUID().toString());

        List<Attente> liste = depot.attentes();
        boolean doublon = liste.stream().anyMatch(a ->
                (ancienne == null || !a.id().equals(ancienne.id())) && Coeur.memeAttente(a, saisie));
        String probleme = Coeur.mots(nom).isEmpty() ? "Écrivez le nom du produit."
                : doublon ? "Ce produit est déjà dans votre liste." : null;
        Ui.afficher(erreurProduit, probleme);
        String prixFaux = "Écrivez un prix, par exemple 1,50.";
        Ui.afficher(erreurPrix, estFaux(max) ? prixFaux : null);
        Ui.afficher(erreurPrixNormal, estFaux(normal) ? prixFaux : null);
        boolean tailleFausse = !taille.isEmpty() && Coeur.contenance(taille) == null;
        Ui.afficher(erreurContenance, tailleFausse ? "Écrivez une contenance, par exemple 500 g ou 1 l." : null);
        EditText aCorriger = probleme != null ? produit : estFaux(max) ? prix : estFaux(normal) ? prixNormal
                : tailleFausse ? contenance : null;
        if (aCorriger != null) {
            aCorriger.requestFocus();
            return;
        }
        if (ancienne == null) liste.add(0, saisie);
        else liste.replaceAll(a -> a.id().equals(ancienne.id()) ? saisie : a);
        depot.enregistrer(liste);
        finish();
    }
}
