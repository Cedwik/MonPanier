package be.monpanier.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewGroup.LayoutParams;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Le rayon : chaque produit attendu est une étiquette, jaune quand la promo est là. À côté, l'onglet « Autres achats ». */
public class MainActivity extends Activity {
    private static final long FRAICHEUR = 6 * 3600_000L;
    private static final int MAX_VISIBLES = 4;

    private Depot depot;
    private List<Attente> attentes = new ArrayList<>();
    private final Etiquettes etiquettes = new Etiquettes();
    private ListView liste;
    private TextView etat;
    private TextView source;
    private Button verifier;
    private LinearLayout retire;
    private boolean enCours;
    private enum Glisse { NON, POSSIBLE, FAITE }
    private LinearLayout courses;
    private PageAchats achats;
    private TextView ongletCourses;
    private TextView ongletAchats;
    private boolean surAchats;
    private Glisse glisse = Glisse.NON;
    private float departX;
    private float departY;
    private final Set<String> ouverts = new HashSet<>(); // articles dépliés en taille réduite

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        depot = new Depot(this);

        LinearLayout racine = Ui.colonne(this);
        LinearLayout entete = Ui.ligne(this);
        entete.addView(Ui.titre(this, "MonPanier", 32), Ui.place(this, 0, 1, 0));
        entete.addView(Ui.bouton(this, "Réglages", false,
                v -> startActivity(new Intent(this, ReglagesActivity.class))));
        racine.addView(entete, Ui.large(this, 12));

        LinearLayout onglets = Ui.ligne(this);
        ongletCourses = onglet("Courses", false);
        ongletAchats = onglet("Autres achats", true);
        onglets.addView(ongletCourses, Ui.place(this, 0, 1, 0));
        onglets.addView(ongletAchats, Ui.place(this, 0, 1, 0));
        racine.addView(onglets, Ui.large(this, 8));
        courses = Ui.colonne(this);
        achats = new PageAchats(this);
        racine.addView(courses, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        racine.addView(achats.vue, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout ligneEtat = Ui.ligne(this);
        etat = Ui.texte(this, "", 15, R.color.second);
        etat.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ligneEtat.addView(etat, Ui.place(this, 0, 1, 0));
        verifier = Ui.bouton(this, "Vérifier", false, v -> verifier(depot.attentes()));
        ligneEtat.addView(verifier);
        courses.addView(ligneEtat, Ui.large(this, 12));

        liste = new ListView(this);
        liste.setDivider(null);
        liste.setVerticalScrollBarEnabled(false);
        liste.setSelector(android.R.color.transparent);
        liste.setAdapter(etiquettes);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        pl.topMargin = Ui.dp(this, 12);
        courses.addView(liste, pl);

        TextView vide = Ui.texte(this,
                "Le rayon est vide. Notez un premier produit et son étiquette viendra se poser ici.", 17, R.color.second);
        vide.setGravity(Gravity.CENTER);
        courses.addView(vide, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        liste.setEmptyView(vide);

        retire = Ui.ligne(this);
        retire.setVisibility(View.GONE);
        courses.addView(retire, Ui.large(this, 8));
        LinearLayout actions = Ui.ligne(this);
        actions.addView(Ui.bouton(this, "Ajouter un produit", true,
                v -> startActivity(new Intent(this, SaisieActivity.class))), Ui.place(this, 0, 1, 0));
        LinearLayout.LayoutParams ps = Ui.place(this, LayoutParams.WRAP_CONTENT, 0, 0);
        ps.setMarginStart(Ui.dp(this, 8));
        actions.addView(Ui.bouton(this, "Scanner", false,
                v -> startActivity(new Intent(this, SaisieActivity.class).putExtra("scanner", true))), ps);
        courses.addView(actions, Ui.large(this, 8));
        source = Ui.mentionSource(this);
        courses.addView(source, Ui.large(this, 0));
        surAchats = b != null && b.getBoolean("surAchats");
        marquerOnglet();
        Ui.montrer(this, racine);
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putBoolean("surAchats", surAchats);
    }

    boolean surAchats() {
        return surAchats;
    }

    private TextView onglet(String nom, boolean pourAchats) {
        TextView t = Ui.gras(this, nom, 17, R.color.texte);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(Ui.dp(this, 48));
        t.setOnClickListener(v -> choisirOnglet(pourAchats));
        return t;
    }

    void choisirOnglet(boolean versAchats) {
        if (surAchats == versAchats) return;
        surAchats = versAchats;
        marquerOnglet();
        if (surAchats) achats.montrer();
        else achats.cacher();
    }

    /** L'onglet choisi repose sur un rail plein ; l'autre, sur un filet. */
    private void marquerOnglet() {
        courses.setVisibility(surAchats ? View.GONE : View.VISIBLE);
        achats.vue.setVisibility(surAchats ? View.VISIBLE : View.GONE);
        for (TextView t : new TextView[] {ongletCourses, ongletAchats}) {
            boolean choisi = (t == ongletAchats) == surAchats;
            t.setSelected(choisi);
            t.setTextColor(getColor(choisi ? R.color.texte : R.color.second));
            GradientDrawable trait = new GradientDrawable();
            trait.setColor(getColor(choisi ? R.color.accent : R.color.rail));
            LayerDrawable fond = new LayerDrawable(new Drawable[] {trait});
            fond.setLayerGravity(0, Gravity.BOTTOM);
            fond.setLayerHeight(0, Ui.dp(this, choisi ? 4 : 1));
            t.setBackground(new RippleDrawable(ColorStateList.valueOf(getColor(R.color.onde)), fond, new ColorDrawable(0xffffffff)));
        }
    }

    /** Glisser à l'horizontale change d'onglet ; le geste ne touche alors plus ce qu'il y a dessous. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                departX = e.getX();
                departY = e.getY();
                glisse = Glisse.POSSIBLE;
            }
            case MotionEvent.ACTION_POINTER_DOWN -> {
                if (glisse == Glisse.POSSIBLE) glisse = Glisse.NON;
            }
            case MotionEvent.ACTION_MOVE -> {
                float dx = e.getX() - departX;
                float dy = Math.abs(e.getY() - departY);
                if (glisse == Glisse.POSSIBLE && dy > Ui.dp(this, 16) && dy > Math.abs(dx)) glisse = Glisse.NON;
                if (glisse == Glisse.POSSIBLE && Math.abs(dx) > Ui.dp(this, 56) && Math.abs(dx) > 2 * dy) {
                    glisse = Glisse.FAITE;
                    MotionEvent annule = MotionEvent.obtain(e);
                    annule.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(annule);
                    annule.recycle();
                    choisirOnglet(dx < 0);
                }
            }
            default -> { }
        }
        return glisse == Glisse.FAITE || super.dispatchTouchEvent(e);
    }

    @Override protected void onPause() {
        super.onPause();
        achats.cacher();
    }

    @Override protected void onResume() {
        super.onResume();
        if (surAchats) achats.montrer();
        source.setText(Ui.sources(this));
        liste.setDividerHeight(Ui.dp(this, depot.tailleReduite() ? 6 : 14));
        dessiner();
        ControleService.programmer(this);
        List<Attente> aLire = new ArrayList<>();
        for (Attente a : attentes) {
            Depot.Resultat r = depot.resultat(a.id());
            if (r == null || r.probleme() || System.currentTimeMillis() - r.quand() > FRAICHEUR) aLire.add(a);
        }
        verifier(aLire);
        // La question n'arrive qu'une fois un produit noté : c'est là que l'alerte a un sens.
        if (Build.VERSION.SDK_INT >= 33 && !attentes.isEmpty()
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !getPreferences(MODE_PRIVATE).getBoolean("question_posee", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("question_posee", true).apply();
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    private void verifier(List<Attente> cibles) {
        if (enCours || cibles.isEmpty()) return;
        enCours = true;
        dessiner();
        Controle.lancer(this, cibles, false, complet -> {
            enCours = false;
            if (isDestroyed()) return;
            dessiner();
            List<Attente> ajoutees = new ArrayList<>();
            for (Attente a : attentes) if (depot.resultat(a.id()) == null) ajoutees.add(a);
            verifier(ajoutees);
        });
    }

    private int rang(Attente a) {
        Depot.Resultat r = depot.resultat(a.id());
        return r == null || r.trouvees().isEmpty() ? 2 : r.trouvees().get(0).niveau().ordinal();
    }

    private void dessiner() {
        attentes = depot.attentes();
        attentes.sort(Comparator.comparingInt(this::rang));
        verifier.setVisibility(attentes.isEmpty() ? View.GONE : View.VISIBLE);
        verifier.setEnabled(!enCours);
        verifier.setAlpha(enCours ? .5f : 1);
        long plusAncien = Long.MAX_VALUE;
        for (Attente a : attentes) {
            Depot.Resultat r = depot.resultat(a.id());
            if (r != null) plusAncien = Math.min(plusAncien, r.quand());
        }
        etat.setText(enCours ? "Lecture des promotions…" : plusAncien == Long.MAX_VALUE ? ""
                : "Vérifié le " + Ui.moment(plusAncien));
        etiquettes.notifyDataSetChanged();
    }

    private void demanderRetrait(Attente a) {
        new AlertDialog.Builder(this)
                .setMessage("Retirer « " + a.produit() + " » de la liste ?")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Retirer", (d, n) -> retirer(a))
                .show();
    }

    private void retirer(Attente a) {
        List<Attente> gardees = depot.attentes();
        int place = 0;
        while (place < gardees.size() && !gardees.get(place).id().equals(a.id())) place++;
        if (place == gardees.size()) return;
        gardees.remove(place);
        depot.enregistrer(gardees);
        ControleService.programmer(this);
        dessiner();

        int ancienne = place;
        retire.removeAllViews();
        TextView t = Ui.texte(this, "« " + a.produit() + " » retiré", 16, R.color.texte);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        retire.addView(t, Ui.place(this, 0, 1, 0));
        retire.addView(Ui.bouton(this, "Annuler", false, v -> {
            List<Attente> actuelle = depot.attentes();
            actuelle.add(Math.min(ancienne, actuelle.size()), a);
            depot.enregistrer(actuelle);
            retire.setVisibility(View.GONE);
            onResume();
        }));
        retire.setVisibility(View.VISIBLE);
        Runnable cacher = () -> retire.setVisibility(View.GONE);
        retire.removeCallbacks((Runnable) retire.getTag());
        retire.setTag(cacher);
        retire.postDelayed(cacher, 8000);
    }

    private class Etiquettes extends BaseAdapter {
        @Override public int getCount() { return attentes.size(); }
        @Override public Attente getItem(int i) { return attentes.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int i) { return false; }
        @Override public View getView(int i, View v, ViewGroup parent) { return etiquette(getItem(i), i % 2 == 1); }
    }

    private View etiquette(Attente a, boolean paire) {
        LinearLayout bloc = Ui.colonne(this);
        bloc.setBackgroundColor(getColor(paire ? R.color.surface_paire : R.color.surface));
        boolean reduite = depot.tailleReduite();
        if (reduite) bloc.addView(resume(a));
        if (!reduite || ouverts.contains(a.id())) bloc.addView(details(a));
        View rail = new View(this);
        rail.setBackgroundColor(getColor(R.color.rail));
        bloc.addView(rail, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(this, reduite ? 4 : 7)));
        return bloc;
    }

    private Promo moinsCher(Attente a, Promo p) {
        Set<String> pays = depot.pays();
        List<Promo> normaux = new ArrayList<>(depot.normaux(a.id()));
        normaux.removeIf(n -> !pays.contains(n.pays()));
        if (p != null && p.prixAvant() != null) {
            normaux.add(p.normale(p.prixAvant(), p.enFrance() ? p.debut() : Source.aujourdhui(), p.niveau()));
        }
        if (a.monPrix() != null) normaux.add(a.monPrix());
        return Coeur.moinsCher(normaux, p);
    }

    /** Ligne unique de la taille réduite ; le détail s'ouvre au toucher. */
    private View resume(Attente a) {
        Depot.Resultat r = depot.resultat(a.id());
        Promo p = r == null || r.trouvees().isEmpty() ? null : r.trouvees().get(0);
        List<String> infos = new ArrayList<>();
        if (p != null) {
            infos.add(Ui.magasin(p));
            if (!p.ville().isEmpty()) infos.add(p.ville());
            if (!p.condition().isEmpty()) infos.add(p.condition());
            if (p.aVenir() && p.debut() != null) infos.add("à partir du " + Ui.date(p.debut()));
            if (p.niveau() == Promo.Niveau.POSSIBLE) infos.add("à vérifier");
        } else if (r != null) {
            infos.add(r.probleme() ? "Vérification impossible" : "Pas de promo pour le moment");
        } else if (!a.marque().isEmpty()) {
            infos.add(a.marque());
        }
        Promo normal = r == null ? null : moinsCher(a, p);
        if (normal != null) infos.add("prix normal " + Ui.euros(normal.prix()));
        LinearLayout l = Ui.ligne(this);
        l.setMinimumHeight(Ui.dp(this, 56));
        l.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 6));
        l.setBackground(new RippleDrawable(ColorStateList.valueOf(getColor(R.color.onde)), null, new ColorDrawable(0xffffffff)));
        LinearLayout textes = Ui.colonne(this);
        textes.addView(Ui.gras(this, a.produit(), 17, R.color.texte));
        if (!infos.isEmpty()) textes.addView(Ui.texte(this, String.join(", ", infos), 15, R.color.second));
        l.addView(textes, Ui.place(this, 0, 1, 0));
        if (p != null) {
            TextView prix = Ui.titre(this, p.prix() == null ? "Promo" : Ui.euros(p.prix()), 25);
            if (Build.VERSION.SDK_INT >= 28) prix.setAccessibilityHeading(false);
            prix.setTextColor(getColor(encre(p)));
            prix.setGravity(Gravity.CENTER);
            prix.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
            prix.setBackground(fondPromo(p, 8));
            LinearLayout.LayoutParams pp = Ui.place(this, LayoutParams.WRAP_CONTENT, 0, 0);
            pp.setMarginStart(Ui.dp(this, 12));
            l.addView(prix, pp);
        }
        if (Build.VERSION.SDK_INT >= 30) l.setStateDescription(ouverts.contains(a.id()) ? "Détails affichés" : "Détails masqués");
        l.setOnClickListener(v -> {
            if (!ouverts.remove(a.id())) ouverts.add(a.id());
            etiquettes.notifyDataSetChanged();
        });
        return l;
    }

    private View details(Attente a) {
        LinearLayout corps = Ui.colonne(this);
        int m = Ui.dp(this, 16);
        corps.setPadding(m, m, m, m);
        corps.addView(Ui.gras(this, a.produit(), 19, R.color.texte));

        List<String> details = new ArrayList<>();
        if (!a.marque().isEmpty()) details.add(a.marque());
        if (a.prixMax() != null) details.add(Ui.euros(a.prixMax()) + " maximum");
        details.add(a.enseignes().isEmpty() ? "Toutes enseignes" : String.join(", ", a.enseignes()));
        corps.addView(Ui.texte(this, String.join(", ", details), 16, R.color.second));

        Depot.Resultat r = depot.resultat(a.id());
        if (r != null) {
            List<Promo> visibles = r.trouvees().subList(0, Math.min(MAX_VISIBLES, r.trouvees().size()));
            for (Promo p : visibles) corps.addView(promo(p, a), Ui.large(this, 12));
            int reste = r.trouvees().size() - visibles.size();
            if (reste > 0) {
                Button plus = Ui.bouton(this, reste == 1 ? "Voir 1 autre offre" : "Voir " + reste + " autres offres",
                        false, null);
                plus.setOnClickListener(v -> {
                    int place = corps.indexOfChild(plus);
                    corps.removeView(plus);
                    for (Promo p : r.trouvees().subList(MAX_VISIBLES, r.trouvees().size())) {
                        corps.addView(promo(p, a), place++, Ui.large(this, 12));
                    }
                });
                corps.addView(plus, Ui.large(this, 12));
            }
            if (r.probleme()) {
                corps.addView(Ui.texte(this, "Une source de promotions n'a pas répondu. Vérifiez votre connexion, puis touchez « Vérifier ».",
                        16, R.color.erreur), Ui.large(this, 8));
            } else if (r.trouvees().isEmpty()) {
                corps.addView(Ui.texte(this, "Pas de promo pour le moment.", 16, R.color.second));
            }
            // Aucune promo comparable à un prix normal : on montre au moins celui du produit.
            Promo normal = r.trouvees().stream().allMatch(p -> moinsCher(a, p) == null) ? moinsCher(a, null) : null;
            if (normal != null) {
                corps.addView(Ui.texte(this, "Prix normal le moins cher : " + Ui.ouNormal(normal, null)
                        + (normal.quantite().isEmpty() ? "." : " (" + normal.quantite() + ")."), 16, R.color.texte));
            }
            boolean inconnu = r.trouvees().isEmpty() ? normal == null
                    : r.trouvees().stream().anyMatch(p -> moinsCher(a, p) == null);
            if (inconnu && a.prixNormal() == null) {
                corps.addView(Ui.bouton(this, "Indiquer le prix normal", false, v -> startActivity(
                        new Intent(this, SaisieActivity.class).putExtra("id", a.id()).putExtra("prixNormal", true))), Ui.large(this, 12));
            }
        }

        if (depot.pays().contains("FR")) {
            corps.addView(Ui.texte(this, "Catalogues français", 16, R.color.second), Ui.large(this, 12));
            LinearLayout liens = Ui.ligne(this);
            for (String enseigne : new String[] {"Auchan", "E.Leclerc", ""}) {
                TextView lien = Ui.lien(this, enseigne.isEmpty() ? "Tous" : enseigne, Coeur.lienCatalogues(a, enseigne));
                lien.setPadding(0, 0, Ui.dp(this, 24), 0);
                liens.addView(lien);
            }
            corps.addView(liens);
        }
        LinearLayout outils = Ui.ligne(this);
        Button modifier = Ui.bouton(this, "Modifier", false, v ->
                startActivity(new Intent(this, SaisieActivity.class).putExtra("id", a.id())));
        modifier.setContentDescription("Modifier " + a.produit());
        Button retirer = Ui.bouton(this, "Retirer", false, v -> demanderRetrait(a));
        retirer.setContentDescription("Retirer " + a.produit());
        outils.addView(modifier);
        LinearLayout.LayoutParams ecart = Ui.place(this, LayoutParams.WRAP_CONTENT, 0, 0);
        ecart.setMarginStart(Ui.dp(this, 8));
        outils.addView(retirer, ecart);
        corps.addView(outils, Ui.large(this, 8));
        return corps;
    }

    private static int encre(Promo p) {
        return p.niveau() == Promo.Niveau.POSSIBLE ? R.color.texte : p.enFrance() ? R.color.sur_france : R.color.sur_promo;
    }

    /** Promo sûre : jaune en Belgique, bleu en France. À vérifier : pointillés. */
    private GradientDrawable fondPromo(Promo p, int rayon) {
        GradientDrawable fond = new GradientDrawable();
        float r = Ui.dp(this, rayon);
        fond.setCornerRadii(new float[] {0, 0, 0, 0, r, r, 0, 0});
        if (p.niveau() == Promo.Niveau.EXACT) fond.setColor(getColor(p.enFrance() ? R.color.france : R.color.promo));
        else fond.setStroke(Ui.dp(this, 2), getColor(p.enFrance() ? R.color.trait_france : R.color.filet), Ui.dp(this, 6), Ui.dp(this, 4));
        return fond;
    }

    private View promo(Promo p, Attente a) {
        boolean sur = p.niveau() == Promo.Niveau.EXACT;
        int encre = encre(p);
        LinearLayout l = Ui.colonne(this);
        int m = Ui.dp(this, 14);
        l.setPadding(m, m, m, m);
        l.setBackground(fondPromo(p, 14));

        TextView prix = Ui.titre(this, p.prix() == null ? "Promo" : Ui.euros(p.prix()), sur ? 52 : 36);
        if (Build.VERSION.SDK_INT >= 28) prix.setAccessibilityHeading(false);
        prix.setTextColor(getColor(encre));
        l.addView(prix);
        l.addView(Ui.gras(this, Ui.magasin(p), 18, encre), Ui.large(this, 4));
        l.addView(Ui.texte(this, p.quantite().isEmpty() ? p.nom() : p.nom() + ", " + p.quantite().replace(' ', '\u00a0'), 16, encre));
        if (!p.condition().isEmpty()) l.addView(Ui.gras(this, "Prix " + p.condition(), 16, encre));
        String avant = Ui.avant(p);
        if (!avant.isEmpty()) l.addView(Ui.texte(this, avant, 15, encre));
        Promo normal = moinsCher(a, p);
        l.addView(Ui.texte(this, normal == null ? "Prix normal inconnu pour ce format."
                : "Prix normal le moins cher : " + Ui.ouNormal(normal, p) + ".", 16, encre), Ui.large(this, 6));
        if (normal != null && p.prix() != null) l.addView(Ui.gras(this, Ui.ecart(normal, p), 16, encre));
        String periode = Ui.periode(p);
        if (!periode.isEmpty()) {
            l.addView(Ui.texte(this, periode.substring(0, 1).toUpperCase(Ui.BELGE) + periode.substring(1), 16, encre));
        }
        if (!sur) l.addView(Ui.gras(this, "Votre produit n'est pas cité mot pour mot : à vérifier.", 16, encre));
        if (p.lien() != null) {
            TextView lien = Ui.gras(this, "Voir l'offre", 16, encre);
            lien.setPaintFlags(lien.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            lien.setMinHeight(Ui.dp(this, 48));
            lien.setGravity(Gravity.CENTER_VERTICAL);
            lien.setOnClickListener(v -> Ui.ouvrir(this, p.lien()));
            l.addView(lien);
        }
        return l;
    }
}
