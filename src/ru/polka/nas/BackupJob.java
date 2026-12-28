// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.job.*;

/** Two jobs: one comes when a new picture appears, the other every quarter of an hour in case the first one was missed. */
public class BackupJob extends JobService {
    @Override public boolean onStartJob(final JobParameters p) {
        final boolean fresh = p.getJobId() == Backup.FRESH; Backup.schedule(this); Watcher.keep(this);
        new Thread() { public void run() {
            boolean ok = Backup.work(BackupJob.this, false, p);
            // Android's rule for watching without gaps: the same job is set again instead of reporting that this one is over
            if (fresh && Backup.fresh(BackupJob.this)) return;
            jobFinished(p, !fresh && !ok && !Backup.byUser);
        } }.start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { if (Backup.owner == p) Backup.stop = true; return true; }
}
