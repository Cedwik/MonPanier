package be.monpanier.app;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.ViewGroup.LayoutParams;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Confie un nouveau produit à changedetection.io. Rien n'est gardé si le Zima ne l'a pas reçu. */
public class AjoutAchatActivity extends Activity {
    private DepotZima depot;
    private EditText nom;
    private EditText lien;
    private EditText souhaite;
    private TextView erreurNom;
    private TextView erreurLien;
    private TextView erreurPrix;
    private TextView erreurEnvoi;
    private Button ajouter;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        depot = new DepotZima(this);
        LinearLayout champs = Ui.colonne(this);
        champs.addView(Ui.titre(this, "Quel achat voulez\u2060-\u2060vous suivre\u00a0?", 36), Ui.large(this, 16));
        nom = Ui.champ(champs, "Nom", Ui.TEXTE_COURT);
        nom.setFilters(new InputFilter[] {new InputFilter.LengthFilter(120)});
        erreurNom = Ui.erreur(champs);
        lien = Ui.champ(champs, "Lien de la page du produit", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        erreurLien = Ui.erreur(champs);
        souhaite = Ui.champPrix(champs, "Prix souhaité (facultatif)");
        erreurPrix = Ui.erreur(champs);
        champs.addView(Ui.texte(this, "Vous serez alerté quand le prix change en dessous de ce montant. Sans montant, à chaque changement de prix. "
                + "Les alertes partent du Zima, pas de cette application.", 16, R.color.second), Ui.large(this, 8));

        ScrollView defilement = new ScrollView(this);
        defilement.setVerticalScrollBarEnabled(false);
        defilement.addView(champs);
        LinearLayout racine = Ui.colonne(this);
        racine.addView(defilement, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        erreurEnvoi = Ui.erreur(racine);
        LinearLayout actions = Ui.ligne(this);
        actions.addView(Ui.bouton(this, "Annuler", false, v -> finish()));
        LinearLayout.LayoutParams p = Ui.place(this, 0, 1, 0);
        p.setMarginStart(Ui.dp(this, 12));
        ajouter = Ui.bouton(this, "Ajouter", true, v -> valider());
        actions.addView(ajouter, p);
        LinearLayout.LayoutParams pa = Ui.large(this, 8);
        pa.bottomMargin = Ui.dp(this, 12);
        racine.addView(actions, pa);
        Ui.montrer(this, racine);
        nom.requestFocus();
    }

    private void valider() {
        String n = nom.getText().toString().trim();
        String l = Zima.lireLien(lien.getText().toString());
        Double prix = Ui.lirePrix(souhaite);
        boolean prixFaux = Ui.estFaux(prix);
        boolean dejaSuivi = l != null && depot.achats().stream().anyMatch(a -> a.lien().equals(l));
        Ui.afficher(erreurNom, n.isEmpty() ? "Écrivez le nom du produit." : null);
        Ui.afficher(erreurLien, l == null ? "Collez le lien complet de la boutique, par exemple https://boutique.be/disque."
                : dejaSuivi ? "Ce lien est déjà suivi." : null);
        Ui.afficher(erreurPrix, prixFaux ? "Écrivez un prix, par exemple 149,90." : null);
        Ui.afficher(erreurEnvoi, null);
        EditText aCorriger = n.isEmpty() ? nom : l == null || dejaSuivi ? lien : prixFaux ? souhaite : null;
        if (aCorriger != null) {
            aCorriger.requestFocus();
            return;
        }
        envoi(true);
        Zima.lancer(depot, zima -> zima.ajouter(n, l, prix), echec -> {
            if (isDestroyed()) return;
            if (echec == null) {
                finish();
                return;
            }
            envoi(false);
            Ui.afficher(erreurEnvoi, echec.panne == Zima.Panne.REFUS && echec.code == 400
                    ? "changedetection.io n'accepte pas ce lien. Ouvrez la page du produit et recopiez son adresse."
                    : "Produit non ajouté. " + echec.message());
        });
    }

    private void envoi(boolean enCours) {
        ajouter.setEnabled(!enCours);
        ajouter.setAlpha(enCours ? .5f : 1);
        ajouter.setText(enCours ? "Envoi au Zima…" : "Ajouter");
    }
}
