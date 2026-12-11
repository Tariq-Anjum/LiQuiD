package local.foyer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/**
 * Android's answer to an update: it wants the user to confirm, or reports a failure.
 * Right after LiQuiD is replaced, Amazon's home screen is already in front, so the helper sees no change: open ours.
 */
public final class UpdateDone extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            c.startActivity(new Intent().setClassName(c, "local.foyer.Home").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status != PackageInstaller.STATUS_SUCCESS && status != PackageInstaller.STATUS_FAILURE_ABORTED) { // Aborted: the user chose Cancel.
            Foyer.problem(c, "The app was not installed (" + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) + ").");
        }
    }
}
