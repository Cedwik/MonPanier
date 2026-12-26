package be.monpanier.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Contrôle automatique, environ deux fois par jour, même application fermée. */
public class ControleService extends JobService {
    private static final int TACHE = 1;

    static void programmer(Context c) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (new Depot(c).attentes().isEmpty()) {
            s.cancel(TACHE);
        } else if (s.getPendingJob(TACHE) == null) {
            s.schedule(new JobInfo.Builder(TACHE, new ComponentName(c, ControleService.class))
                    .setPeriodic(TimeUnit.HOURS.toMillis(12))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build());
        }
    }

    @Override public boolean onStartJob(JobParameters p) {
        List<Attente> attentes = new Depot(this).attentes();
        Controle.lancer(this, attentes, true, complet -> jobFinished(p, !complet));
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) {
        return true;
    }
}
