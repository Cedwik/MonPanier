package be.monpanier.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Interroge la source, une vérification à la fois. */
final class Controle {
    private Controle() {}

    private static final ExecutorService FILE = Executors.newSingleThreadExecutor();
    private static final ExecutorService CODES = Executors.newSingleThreadExecutor();
    private static final Handler ECRAN = new Handler(Looper.getMainLooper());

    interface SuiteCode { void fini(Coeur.Fiche fiche, boolean reponse); }

    /** Cherche le nom d'un code scanné ; fiche nulle si personne ne le connaît ou si rien n'a répondu. */
    static void chercherCode(String ean, SuiteCode suite) {
        CODES.execute(() -> {
            Coeur.Fiche fiche = null;
            boolean reponse = true;
            try {
                fiche = new Source().ficheDuCode(ean);
            } catch (IOException e) {
                reponse = false;
            }
            Coeur.Fiche f = fiche;
            boolean ok = reponse;
            ECRAN.post(() -> suite.fini(f, ok));
        });
    }

    interface Suite { void fini(boolean complet); }

    /**
     * @param avertir vrai pour le contrôle quotidien ; écran ouvert, les promos sont vues et seulement mémorisées
     */
    static void lancer(Context contexte, List<Attente> cibles, boolean avertir, Suite suite) {
        Context c = contexte.getApplicationContext();
        FILE.execute(() -> {
            Depot depot = new Depot(c);
            Source source = new Source();
            Set<String> pays = depot.pays();
            boolean complet = true;
            for (Attente a : cibles) {
                Depot.Resultat ancien = depot.resultat(a.id());
                Source.Lecture lecture = source.promosPour(a, pays, ancien == null ? List.of() : ancien.trouvees(),
                        depot.normaux(a.id()));
                complet &= lecture.complet();
                long quand = lecture.complet() || ancien == null ? System.currentTimeMillis() : ancien.quand();
                // Pays changés pendant la lecture : ce résultat ne correspond plus au choix.
                if (!pays.equals(depot.pays())) break;
                depot.noterNormaux(a.id(), lecture.normaux());
                depot.noter(a.id(), new Depot.Resultat(quand, lecture.trouvees(), !lecture.complet()));
                // Sans autorisation, rien n'est marqué comme signalé : l'alerte reste due.
                if (!avertir) depot.nouvelles(a, lecture.trouvees());
                else if (Alerte.permise(c)) {
                    List<Promo> nouvelles = depot.nouvelles(a, lecture.trouvees());
                    if (!nouvelles.isEmpty()) Alerte.envoyer(c, a, nouvelles);
                }
            }
            depot.nettoyer();
            boolean resultat = complet;
            ECRAN.post(() -> suite.fini(resultat));
        });
    }
}
