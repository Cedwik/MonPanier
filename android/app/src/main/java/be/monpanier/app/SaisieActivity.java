package be.monpanier.app;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.view.ViewGroup.LayoutParams;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Ajouter ou modifier un produit attendu. */
public class SaisieActivity extends Activity {
    private Depot depot;
    private Attente ancienne;
    private EditText produit;
    private AutoCompleteTextView marque;
    private String marqueProposee = "";
    private EditText prix;
    private TextView erreurProduit;
    private TextView erreurPrix;
    private final List<CheckBox> enseignes = new ArrayList<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        depot = new Depot(this);
        String id = getIntent().getStringExtra("id");
        for (Attente a : depot.attentes()) if (a.id().equals(id)) ancienne = a;

        LinearLayout champs = Ui.colonne(this);
        champs.addView(Ui.titre(this, ancienne == null ? "Quel produit attendez\u2060-\u2060vous en promo\u00a0?"
                : "Modifier ce produit", 36), Ui.large(this, 16));
        AutoCompleteTextView choixProduit = Ui.champAvecChoix(champs, "Produit", new ChoixAdapter(this, c -> c.produits));
        produit = choixProduit;
        produit.setFilters(new InputFilter[] {new InputFilter.LengthFilter(80)});
        erreurProduit = Ui.erreur(champs);
        marque = Ui.champAvecChoix(champs, "Marque (facultatif, mais plus précis)", new ChoixAdapter(this, c -> c.marques));
        choixProduit.setOnItemClickListener((liste, v, i, n) -> {
            String m = ((Catalogue.Ligne) liste.getItemAtPosition(i)).marque();
            // Une marque tapée à la main reste ; celle d'un choix précédent est remplacée.
            if (!m.isEmpty() || marque.getText().toString().equals(marqueProposee)) {
                marque.setText(m, false);
                marqueProposee = m;
            }
        });
        marque.setFilters(new InputFilter[] {new InputFilter.LengthFilter(60)});
        prix = Ui.champ(champs, "Prix maximum, en euros (facultatif)",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        prix.setKeyListener(DigitsKeyListener.getInstance("0123456789,."));
        erreurPrix = Ui.erreur(champs);
        champs.addView(Ui.gras(this, "Enseignes (aucune cochée : toutes)", 16, R.color.texte), Ui.large(this, 16));
        for (int i = 0; i < Coeur.ENSEIGNES.size(); i += 2) {
            LinearLayout ligne = Ui.ligne(this);
            for (String nom : Coeur.ENSEIGNES.subList(i, i + 2)) {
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
            for (CheckBox c : enseignes) c.setChecked(ancienne.enseignes().contains(c.getText().toString()));
        }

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
    }

    private void valider() {
        String nom = produit.getText().toString().trim();
        String saisiePrix = prix.getText().toString().trim().replace(',', '.');
        Double max = null;
        boolean prixFaux = false;
        if (!saisiePrix.isEmpty()) {
            try {
                max = Double.valueOf(saisiePrix);
                prixFaux = max <= 0;
            } catch (NumberFormatException e) {
                prixFaux = true;
            }
        }
        List<String> cochees = new ArrayList<>();
        for (CheckBox c : enseignes) if (c.isChecked()) cochees.add(c.getText().toString());
        // Identifiant neuf même en modification : une vérification déjà lancée ne doit pas s'y appliquer.
        Attente saisie = new Attente(UUID.randomUUID().toString(), nom, marque.getText().toString().trim(), max, cochees);

        List<Attente> liste = depot.attentes();
        boolean doublon = liste.stream().anyMatch(a ->
                (ancienne == null || !a.id().equals(ancienne.id())) && Coeur.memeAttente(a, saisie));
        String probleme = Coeur.mots(nom).isEmpty() ? "Écrivez le nom du produit."
                : doublon ? "Ce produit est déjà dans votre liste." : null;
        Ui.afficher(erreurProduit, probleme);
        Ui.afficher(erreurPrix, prixFaux ? "Écrivez un prix, par exemple 1,50." : null);
        if (probleme != null) {
            produit.requestFocus();
            return;
        }
        if (prixFaux) {
            prix.requestFocus();
            return;
        }
        if (ancienne == null) liste.add(0, saisie);
        else liste.replaceAll(a -> a.id().equals(ancienne.id()) ? saisie : a);
        depot.enregistrer(liste);
        finish();
    }
}
