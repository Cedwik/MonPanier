package be.monpanier.app;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewGroup.LayoutParams;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Onglet « Autres achats » : les produits que changedetection.io suit sur le Zima. */
final class PageAchats {
    /** Un produit tout juste ajouté est lu par le Zima dans les secondes qui suivent. */
    private static final int RELECTURES = 3;
    private static final long ATTENTE_RELECTURE = 5_000;

    final LinearLayout vue;
    private final MainActivity ecran;
    private final DepotZima depot;
    private final Depot reglages;
    private final Lignes lignes = new Lignes();
    private final ListView liste;
    private final TextView etat;
    private final TextView erreur;
    private final Button actualiser;
    private final TextView vide;
    private final Button regler;
    private final Button ajouter;
    private final Set<String> ouverts = new HashSet<>();
    private final Runnable relire = this::actualiser;
    private List<Achat> achats = new ArrayList<>();
    private int relectures;
    private boolean enCours;

    PageAchats(MainActivity ecran) {
        this.ecran = ecran;
        depot = new DepotZima(ecran);
        reglages = new Depot(ecran);
        vue = Ui.colonne(ecran);

        LinearLayout ligneEtat = Ui.ligne(ecran);
        etat = Ui.texte(ecran, "", 15, R.color.second);
        etat.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ligneEtat.addView(etat, Ui.place(ecran, 0, 1, 0));
        actualiser = Ui.bouton(ecran, "Actualiser", false, v -> {
            relectures = 0;
            actualiser();
        });
        ligneEtat.addView(actualiser);
        vue.addView(ligneEtat, Ui.large(ecran, 12));
        erreur = Ui.erreur(vue);

        liste = new ListView(ecran);
        liste.setDivider(null);
        liste.setVerticalScrollBarEnabled(false);
        liste.setSelector(android.R.color.transparent);
        liste.setAdapter(lignes);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        pl.topMargin = Ui.dp(ecran, 12);
        vue.addView(liste, pl);

        LinearLayout blocVide = Ui.colonne(ecran);
        blocVide.setGravity(Gravity.CENTER);
        vide = Ui.texte(ecran, "", 17, R.color.second);
        vide.setGravity(Gravity.CENTER);
        blocVide.addView(vide, Ui.large(ecran, 0));
        regler = Ui.bouton(ecran, "Indiquer mon Zima", true,
                v -> ecran.startActivity(new Intent(ecran, ReglagesActivity.class).putExtra("zima", true)));
        blocVide.addView(regler, Ui.place(ecran, LayoutParams.WRAP_CONTENT, 0, 16));
        vue.addView(blocVide, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        liste.setEmptyView(blocVide);

        ajouter = Ui.bouton(ecran, "Ajouter un achat", true,
                v -> ecran.startActivity(new Intent(ecran, AjoutAchatActivity.class)));
        LinearLayout.LayoutParams pa = Ui.large(ecran, 8);
        pa.bottomMargin = Ui.dp(ecran, 12);
        vue.addView(ajouter, pa);
    }

    /** L'onglet vient d'apparaître. */
    void montrer() {
        relectures = 0;
        liste.setDividerHeight(Ui.dp(ecran, reglages.tailleReduite() ? 6 : 14));
        dessiner();
        actualiser();
    }

    void cacher() {
        vue.removeCallbacks(relire);
    }

    private void actualiser() {
        vue.removeCallbacks(relire);
        if (enCours || !depot.regle()) return;
        enCours = true;
        dessiner();
        Zima.actualiser(ecran, echec -> {
            enCours = false;
            if (ecran.isDestroyed()) return;
            Ui.afficher(erreur, echec == null ? null : echec.message());
            dessiner();
            if (echec == null && ecran.surAchats() && relectures < RELECTURES
                    && achats.stream().anyMatch(a -> a.verifieLe() == 0 && !a.enPause())) {
                relectures++;
                vue.postDelayed(relire, ATTENTE_RELECTURE);
            }
        });
    }

    private void dessiner() {
        achats = depot.achats();
        boolean regle = depot.regle();
        if (!regle) Ui.afficher(erreur, null);
        actualiser.setVisibility(regle ? View.VISIBLE : View.GONE);
        actualiser.setEnabled(!enCours);
        actualiser.setAlpha(enCours ? .5f : 1);
        ajouter.setVisibility(regle ? View.VISIBLE : View.GONE);
        regler.setVisibility(regle ? View.GONE : View.VISIBLE);
        boolean panne = erreur.getVisibility() == View.VISIBLE;
        etat.setText(!regle ? "" : enCours ? "Lecture du Zima…" : depot.quand() == 0 ? ""
                : (panne ? "Derniers prix connus, lus le " : "Lu le ") + Ui.moment(depot.quand()));
        vide.setText(!regle ? "Suivez ici le prix d'un disque, d'un NAS ou de tout autre achat. Les prix sont relevés par changedetection.io, sur votre Zima."
                : depot.quand() > 0 ? "Rien à suivre pour le moment. Collez le lien d'une boutique et son prix viendra se poser ici."
                : enCours ? "" : "Aucun prix n'a encore été lu.");
        lignes.notifyDataSetChanged();
    }

    private void demanderRetrait(Achat a) {
        new AlertDialog.Builder(ecran)
                .setMessage("Retirer « " + a.nom() + " » ? Le Zima cessera de le suivre et effacera son historique de prix.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Retirer", (d, n) -> retirer(a))
                .show();
    }

    private void retirer(Achat a) {
        etat.setText("Retrait en cours…");
        Zima.lancer(depot, zima -> zima.retirer(a.id()), echec -> {
            if (echec == null) {
                List<Achat> restants = depot.achats();
                restants.removeIf(b -> b.id().equals(a.id()));
                depot.noter(restants, depot.quand());
            }
            if (ecran.isDestroyed()) return;
            Ui.afficher(erreur, echec == null ? null : "« " + a.nom() + " » n'est pas retiré. " + echec.message());
            dessiner();
        });
    }

    private class Lignes extends BaseAdapter {
        @Override public int getCount() { return achats.size(); }
        @Override public Achat getItem(int i) { return achats.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int i) { return false; }
        @Override public View getView(int i, View v, ViewGroup parent) { return etiquette(getItem(i), i % 2 == 1); }
    }

    private View etiquette(Achat a, boolean paire) {
        LinearLayout bloc = Ui.colonne(ecran);
        bloc.setBackgroundColor(ecran.getColor(paire ? R.color.surface_paire : R.color.surface));
        boolean reduite = reglages.tailleReduite();
        if (reduite) bloc.addView(resume(a));
        if (!reduite || ouverts.contains(a.id())) bloc.addView(details(a, reduite));
        View rail = new View(ecran);
        rail.setBackgroundColor(ecran.getColor(R.color.rail));
        bloc.addView(rail, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(ecran, reduite ? 4 : 7)));
        return bloc;
    }

    private static String prix(Achat a) {
        return a.prix() == null ? "Prix inconnu" : Ui.montant(a.prix(), a.devise());
    }

    private static String stock(Achat a) {
        return a.enStock() == null ? "Stock inconnu" : a.enStock() ? "En stock" : "Épuisé";
    }

    /** Le sens est toujours écrit : pas de couleur ni de flèche seule. */
    private static String mouvement(Achat a) {
        long centimes = a.ecart();
        return centimes == 0 ? "" : (centimes < 0 ? "Baisse de " : "Hausse de ") + Ui.montant(Math.abs(centimes) / 100.0, a.devise());
    }

    private View resume(Achat a) {
        List<String> infos = new ArrayList<>();
        if (!mouvement(a).isEmpty()) infos.add(mouvement(a));
        if (a.sousLeSouhait()) infos.add("sous votre prix souhaité");
        infos.add(infos.isEmpty() ? stock(a) : stock(a).toLowerCase(Ui.BELGE));
        if (!a.erreur().isEmpty()) infos.add("dernière lecture impossible");
        LinearLayout l = Ui.ligne(ecran);
        l.setMinimumHeight(Ui.dp(ecran, 56));
        l.setPadding(Ui.dp(ecran, 16), Ui.dp(ecran, 6), Ui.dp(ecran, 16), Ui.dp(ecran, 6));
        l.setBackground(new RippleDrawable(ColorStateList.valueOf(ecran.getColor(R.color.onde)), null, new ColorDrawable(0xffffffff)));
        LinearLayout textes = Ui.colonne(ecran);
        textes.addView(nom(a, 17));
        textes.addView(Ui.texte(ecran, String.join(", ", infos), 15, R.color.second));
        l.addView(textes, Ui.place(ecran, 0, 1, 0));
        if (a.prix() != null) {
            LinearLayout.LayoutParams p = Ui.place(ecran, LayoutParams.WRAP_CONTENT, 0, 0);
            p.setMarginStart(Ui.dp(ecran, 12));
            l.addView(grandPrix(a, 25), p);
        }
        if (Build.VERSION.SDK_INT >= 30) l.setStateDescription(ouverts.contains(a.id()) ? "Détails affichés" : "Détails masqués");
        l.setOnClickListener(v -> {
            if (!ouverts.remove(a.id())) ouverts.add(a.id());
            lignes.notifyDataSetChanged();
        });
        return l;
    }

    /** Le titre d'une page de boutique peut être très long. */
    private TextView nom(Achat a, float taille) {
        TextView t = Ui.gras(ecran, a.nom(), taille, R.color.texte);
        t.setMaxLines(3);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    private TextView grandPrix(Achat a, float taille) {
        TextView t = Ui.titre(ecran, prix(a), taille);
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(false);
        return t;
    }

    private View details(Achat a, boolean reduite) {
        LinearLayout corps = Ui.colonne(ecran);
        int m = Ui.dp(ecran, 16);
        corps.setPadding(m, reduite ? 0 : m, m, m);
        if (!reduite) {
            corps.addView(nom(a, 19));
            corps.addView(grandPrix(a, a.prix() == null ? 28 : 44), Ui.large(ecran, 8));
        }
        if (a.ecart() != 0) {
            corps.addView(Ui.gras(ecran, mouvement(a) + ", contre " + Ui.montant(a.dernierPrix(), a.devise()) + " avant.",
                    16, R.color.texte), Ui.large(ecran, 4));
        }
        if (a.souhaite() != null) {
            String souhait = Ui.montant(a.souhaite(), a.devise());
            corps.addView(a.sousLeSouhait() ? Ui.gras(ecran, "Sous votre prix souhaité de " + souhait + ".", 16, R.color.texte)
                    : Ui.texte(ecran, "Prix souhaité : moins de " + souhait + ".", 16, R.color.second));
        }
        corps.addView(Ui.texte(ecran, stock(a) + ".", 16, R.color.texte));
        corps.addView(Ui.texte(ecran, (a.verifieLe() == 0 ? "Pas encore vérifié." : "Vérifié le " + Ui.moment(a.verifieLe()) + ".")
                + (a.enPause() ? " Suivi en pause sur le Zima." : ""), 16, R.color.second));
        if (!a.erreur().isEmpty()) {
            TextView e = Ui.texte(ecran, "La dernière lecture de la boutique a échoué. Réponse du Zima : " + a.erreur(), 16, R.color.erreur);
            e.setMaxLines(5);
            e.setEllipsize(android.text.TextUtils.TruncateAt.END);
            corps.addView(e, Ui.large(ecran, 8));
        }
        LinearLayout outils = Ui.ligne(ecran);
        if (Zima.lireLien(a.lien()) != null) {
            Button boutique = Ui.bouton(ecran, "Voir la boutique", false, v -> Ui.ouvrir(ecran, Zima.lireLien(a.lien())));
            boutique.setContentDescription("Voir la boutique pour " + a.nom());
            LinearLayout.LayoutParams p = Ui.place(ecran, LayoutParams.WRAP_CONTENT, 0, 0);
            p.setMarginEnd(Ui.dp(ecran, 8));
            outils.addView(boutique, p);
        }
        Button retirer = Ui.bouton(ecran, "Retirer", false, v -> demanderRetrait(a));
        retirer.setContentDescription("Retirer " + a.nom());
        outils.addView(retirer);
        corps.addView(outils, Ui.large(ecran, 12));
        return corps;
    }
}
