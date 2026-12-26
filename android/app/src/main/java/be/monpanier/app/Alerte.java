package be.monpanier.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import java.util.ArrayList;
import java.util.List;

/** Notifications de promotions. */
final class Alerte {
    private Alerte() {}

    private static final String CANAL = "promos";

    static boolean permise(Context c) {
        return c.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    static void creerCanal(Context c) {
        NotificationChannel canal = new NotificationChannel(CANAL, "Promotions trouvées",
                NotificationManager.IMPORTANCE_DEFAULT);
        canal.setDescription("Un produit de votre liste est en promotion.");
        c.getSystemService(NotificationManager.class).createNotificationChannel(canal);
    }

    static void envoyer(Context c, Attente a, List<Promo> promos) {
        creerCanal(c);
        Promo p = promos.get(0);
        boolean sur = p.niveau() == Promo.Niveau.EXACT;
        String titre = sur ? a.produit() + " en promo chez " + Ui.magasin(p)
                : a.produit() + " : promo à vérifier chez " + Ui.magasin(p);
        List<String> lignes = new ArrayList<>();
        for (Promo x : promos.subList(0, Math.min(4, promos.size()))) {
            lignes.add(Ui.magasin(x) + " : " + x.nom() + ", " + Ui.resume(x));
        }
        lignes.add("Sources : PrijsProfeet, Open Prices");
        Notification n = new Notification.Builder(c, CANAL)
                .setSmallIcon(R.drawable.notif)
                .setColor(c.getColor(R.color.accent))
                .setContentTitle(titre)
                .setContentText(Ui.resume(p))
                .setStyle(new Notification.BigTextStyle().bigText(String.join("\n", lignes)))
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .build();
        c.getSystemService(NotificationManager.class).notify(a.id(), 1, n);
    }
}
