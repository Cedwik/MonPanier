package be.monpanier.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.view.WindowInsets;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Constructeurs de vues : tailles, polices et formes communes à tous les écrans. */
final class Ui {
    private Ui() {}

    static final Locale BELGE = Locale.forLanguageTag("fr-BE");
    static final int MARGE = 20;
    private static final int RAYON = 6;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static LinearLayout colonne(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout ligne(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams place(Context c, int largeur, float poids, int haut) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(largeur, LayoutParams.WRAP_CONTENT, poids);
        p.topMargin = dp(c, haut);
        return p;
    }

    static LinearLayout.LayoutParams large(Context c, int haut) {
        return place(c, LayoutParams.MATCH_PARENT, 0, haut);
    }

    static TextView texte(Context c, CharSequence s, float sp, int couleur) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(c.getColor(couleur));
        t.setTypeface(c.getResources().getFont(R.font.texte));
        return t;
    }

    static TextView gras(Context c, CharSequence s, float sp, int couleur) {
        TextView t = texte(c, s, sp, couleur);
        t.setTypeface(c.getResources().getFont(R.font.texte_gras));
        return t;
    }

    static TextView titre(Context c, CharSequence s, float sp) {
        TextView t = texte(c, s, sp, R.color.texte);
        t.setTypeface(c.getResources().getFont(R.font.titres));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1);
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return t;
    }

    static Button bouton(Context c, String s, boolean principal, View.OnClickListener action) {
        Button b = new Button(c, null, 0);
        b.setText(s);
        b.setTextSize(16);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setMinHeight(dp(c, 48));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        b.setClickable(true);
        b.setFocusable(true);
        Typeface police = c.getResources().getFont(R.font.texte_gras);
        b.setTypeface(police);
        b.setTextColor(c.getColor(principal ? R.color.sur_accent : R.color.texte));
        GradientDrawable forme = new GradientDrawable();
        forme.setCornerRadius(dp(c, RAYON));
        if (principal) forme.setColor(c.getColor(R.color.accent));
        else forme.setStroke(dp(c, 1), c.getColor(R.color.filet));
        GradientDrawable masque = new GradientDrawable();
        masque.setCornerRadius(dp(c, RAYON));
        masque.setColor(0xffffffff);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.onde)), forme, masque));
        b.setOnClickListener(action);
        return b;
    }

    /** Champ avec libellé au-dessus, ajouté à la colonne. */
    static EditText champ(LinearLayout colonne, String libelle, int type) {
        return champ(colonne, libelle, type, new EditText(colonne.getContext()));
    }

    /** Champ qui propose une liste déroulante pendant la saisie ; le texte libre reste accepté. */
    static AutoCompleteTextView champAvecChoix(LinearLayout colonne, String libelle, ChoixAdapter choix) {
        Context c = colonne.getContext();
        AutoCompleteTextView e = champ(colonne, libelle, TEXTE_COURT, new AutoCompleteTextView(c));
        e.setSingleLine(true);
        e.setMinHeight(dp(c, 48)); // setSingleLine efface la hauteur minimale
        e.setThreshold(2);
        e.setAdapter(choix);
        GradientDrawable fond = new GradientDrawable();
        fond.setColor(c.getColor(R.color.surface));
        fond.setStroke(dp(c, 1), c.getColor(R.color.filet));
        e.setDropDownBackgroundDrawable(fond);
        e.setDropDownVerticalOffset(dp(c, 4));
        return e;
    }

    private static <T extends EditText> T champ(LinearLayout colonne, String libelle, int type, T e) {
        Context c = colonne.getContext();
        TextView t = gras(c, libelle, 16, R.color.texte);
        e.setId(View.generateViewId());
        t.setLabelFor(e.getId());
        e.setTextSize(17);
        e.setTextColor(c.getColor(R.color.texte));
        e.setTypeface(c.getResources().getFont(R.font.texte));
        e.setInputType(type);
        e.setMinHeight(dp(c, 48));
        e.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        GradientDrawable fond = new GradientDrawable();
        fond.setCornerRadius(dp(c, RAYON));
        fond.setColor(c.getColor(R.color.surface));
        fond.setStroke(dp(c, 1), c.getColor(R.color.filet));
        e.setBackground(fond);
        colonne.addView(t, large(c, 16));
        colonne.addView(e, large(c, 4));
        return e;
    }

    static EditText champPrix(LinearLayout champs, String libelle) {
        EditText e = champ(champs, libelle, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setKeyListener(DigitsKeyListener.getInstance("0123456789,."));
        return e;
    }

    /** null si le champ est vide, NaN si ce n'est pas un prix. */
    static Double lirePrix(EditText champ) {
        String t = champ.getText().toString().trim().replace(',', '.');
        if (t.isEmpty()) return null;
        try {
            double v = Double.parseDouble(t);
            return v > 0 ? v : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    static boolean estFaux(Double prix) {
        return prix != null && prix.isNaN();
    }

    static final int TEXTE_COURT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;

    static TextView erreur(LinearLayout colonne) {
        TextView t = gras(colonne.getContext(), "", 15, R.color.erreur);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        t.setVisibility(View.GONE);
        colonne.addView(t, large(colonne.getContext(), 4));
        return t;
    }

    static void afficher(TextView erreur, String message) {
        erreur.setText(message);
        erreur.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }

    /** Les conditions de PrijsProfeet demandent la source, avec un lien, sur chaque écran qui montre ses données. */
    static TextView mentionSource(Activity a) {
        TextView t = texte(a, sources(a), 14, R.color.second);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(a, 48));
        t.setPaintFlags(t.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        t.setOnClickListener(v -> ouvrir(a, new Depot(a).pays().contains("BE") ? "https://www.prijsprofeet.be/"
                : "https://prices.openfoodfacts.org/"));
        return t;
    }

    /** « 1,85 € chez Delhaize », avec la date quand le prix n'est pas du jour. */
    static String ouNormal(Promo n, Promo promo) {
        if (n.estMonPrix()) return euros(n.prix()) + ", votre prix";
        List<String> r = new ArrayList<>();
        boolean ici = promo != null && n.memeMagasin(promo);
        r.add(euros(n.prix()) + (ici ? " dans ce magasin" : " chez " + n.enseigne()));
        if (!ici && n.enFrance() && !n.ville().isEmpty()) r.add(n.ville());
        if (!ici && n.enFrance()) r.add("France");
        if (!n.debut().equals(Source.aujourdhui())) r.add("vu le " + date(n.debut()));
        return String.join(", ", r);
    }

    /** Ce que la promo fait gagner face au prix normal le moins cher. */
    static String ecart(Promo n, Promo promo) {
        long centimes = Math.round((n.prix() - promo.prix()) * 100);
        return centimes == 0 ? "La promo est au même prix."
                : "La promo est " + euros(Math.abs(centimes) / 100.0) + (centimes > 0 ? " moins chère." : " plus chère.");
    }

    static String sources(Context c) {
        Set<String> pays = new Depot(c).pays();
        List<String> r = new ArrayList<>();
        if (pays.contains("BE")) r.add("PrijsProfeet (Belgique)");
        if (pays.contains("FR")) r.add("Open Prices (France)");
        return "Promotions : " + String.join(", ", r);
    }

    static TextView lien(Activity a, String nom, String adresse) {
        TextView t = texte(a, nom, 16, R.color.texte);
        t.setPaintFlags(t.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        t.setMinHeight(dp(a, 48));
        t.setMinWidth(dp(a, 48));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setOnClickListener(v -> ouvrir(a, adresse));
        return t;
    }

    static void ouvrir(Activity a, String lien) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(lien)));
        } catch (ActivityNotFoundException e) {
            android.widget.Toast.makeText(a, "Aucun navigateur installé.", android.widget.Toast.LENGTH_LONG).show();
        }
    }

    /** Écarte le contenu des barres du système et du clavier. */
    static void montrer(Activity a, View racine) {
        int m = dp(a, MARGE);
        racine.setOnApplyWindowInsetsListener((v, i) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets s = i.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(m + s.left, s.top, m + s.right, s.bottom);
            } else {
                v.setPadding(m, i.getSystemWindowInsetTop(), m, i.getSystemWindowInsetBottom());
            }
            return i;
        });
        racine.setPadding(m, 0, m, 0);
        a.setContentView(racine);
    }

    /** Le pays est toujours écrit : la couleur seule ne suffit pas à tout le monde. */
    static String magasin(Promo p) {
        return p.enFrance() ? p.enseigne() + ", France" : p.enseigne();
    }

    static String euros(double v) {
        return NumberFormat.getCurrencyInstance(BELGE).format(v);
    }

    /** Prix dans la devise de la boutique ; sans devise connue, le nombre seul. */
    static String montant(double v, String devise) {
        String code = devise.equals("€") ? "EUR" : devise.toUpperCase(Locale.ROOT);
        NumberFormat f = NumberFormat.getCurrencyInstance(BELGE);
        try {
            f.setCurrency(Currency.getInstance(code));
            return f.format(v);
        } catch (IllegalArgumentException e) {
            NumberFormat nombre = NumberFormat.getNumberInstance(BELGE);
            nombre.setMinimumFractionDigits(2);
            nombre.setMaximumFractionDigits(2);
            return devise.isEmpty() ? nombre.format(v) : nombre.format(v) + "\u00a0" + devise;
        }
    }

    /** « 28 décembre à 20:05 » */
    static String moment(long quand) {
        return Instant.ofEpochMilli(quand).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM 'à' HH:mm", BELGE));
    }

    static String date(String iso) {
        return LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMMM", BELGE));
    }

    static String periode(Promo p) {
        if (p.enFrance()) return "vu le " + date(p.debut()) + (p.ville().isEmpty() ? "" : " à " + p.ville());
        List<String> r = new ArrayList<>();
        if (p.aVenir() && p.debut() != null) r.add("à partir du " + date(p.debut()));
        if (p.fin() != null) r.add("jusqu'au " + date(p.fin()));
        return String.join(", ", r);
    }

    static String avant(Promo p) {
        List<String> r = new ArrayList<>();
        if (p.prixAvant() != null) r.add("au lieu de " + euros(p.prixAvant()));
        if (p.reduction() != null) r.add("−" + p.reduction() + " %");
        return String.join(", ", r);
    }

    static String resume(Promo p) {
        List<String> r = new ArrayList<>();
        if (p.prix() != null) r.add(p.condition().isEmpty() ? euros(p.prix()) : euros(p.prix()) + " " + p.condition());
        if (!avant(p).isEmpty()) r.add(avant(p));
        if (!periode(p).isEmpty()) r.add(periode(p));
        return r.isEmpty() ? "promotion annoncée" : String.join(", ", r);
    }
}
