package be.monpanier.app;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.LinearLayout;
import java.util.List;
import java.util.function.Function;

/** Lignes de la liste déroulante sous un champ de saisie. */
final class ChoixAdapter extends BaseAdapter implements Filterable {
    private final Context c;
    private final Function<Catalogue, List<Catalogue.Ligne>> source;
    private List<Catalogue.Ligne> lignes = List.of();

    ChoixAdapter(Context c, Function<Catalogue, List<Catalogue.Ligne>> source) {
        this.c = c;
        this.source = source;
    }

    @Override public int getCount() { return lignes.size(); }
    @Override public Catalogue.Ligne getItem(int i) { return lignes.get(i); }
    @Override public long getItemId(int i) { return i; }

    @Override public View getView(int i, View v, ViewGroup parent) {
        Catalogue.Ligne l = getItem(i);
        LinearLayout bloc = Ui.colonne(c);
        bloc.setGravity(Gravity.CENTER_VERTICAL);
        bloc.setMinimumHeight(Ui.dp(c, 48));
        bloc.setPadding(Ui.dp(c, 12), Ui.dp(c, 6), Ui.dp(c, 12), Ui.dp(c, 6));
        if (i % 2 == 1) bloc.setBackgroundColor(c.getColor(R.color.surface_paire));
        bloc.addView(Ui.texte(c, l.produit(), 17, R.color.texte));
        if (!l.marque().isEmpty()) bloc.addView(Ui.texte(c, l.marque(), 15, R.color.second));
        return bloc;
    }

    @Override public Filter getFilter() {
        return new Filter() {
            // Appelé par Android hors du fil d'affichage.
            @Override protected FilterResults performFiltering(CharSequence saisie) {
                FilterResults r = new FilterResults();
                List<Catalogue.Ligne> trouvees = saisie == null ? List.of()
                        : Catalogue.suggerer(source.apply(Catalogue.lire(c)), saisie.toString());
                r.values = trouvees;
                r.count = trouvees.size();
                return r;
            }

            @SuppressWarnings("unchecked")
            @Override protected void publishResults(CharSequence saisie, FilterResults r) {
                lignes = r.values == null ? List.of() : (List<Catalogue.Ligne>) r.values;
                if (lignes.isEmpty()) notifyDataSetInvalidated();
                else notifyDataSetChanged();
            }

            @Override public CharSequence convertResultToString(Object ligne) {
                return ((Catalogue.Ligne) ligne).produit();
            }
        };
    }
}
