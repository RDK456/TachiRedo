package app.tachiredo.explore

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.workManager
import tachiyomi.core.common.Constants
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.kmk.KMR
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/** Once a day, tells of one title picked from the library's taste. */
class SuggestionJob(private val context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val manga = try {
            Suggestions.load().randomOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return Result.success()
        val open = Intent(context, MainActivity::class.java)
            .setAction(Constants.SHORTCUT_MANGA)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(Constants.MANGA_EXTRA, manga.id)
        context.notify(ID, Notifications.CHANNEL_COMMON) {
            setSmallIcon(R.drawable.ic_done_24dp)
            setContentTitle(context.stringResource(KMR.strings.tachiredo_suggestion_today))
            setContentText(manga.title)
            setContentIntent(
                PendingIntent.getActivity(
                    context,
                    ID,
                    open,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            setAutoCancel(true)
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "Suggestion"
        private const val ID = -903

        fun schedule(context: Context, on: Boolean) {
            if (!on) {
                context.workManager.cancelUniqueWork(TAG)
                return
            }
            val request = PeriodicWorkRequestBuilder<SuggestionJob>(1, TimeUnit.DAYS)
                .addTag(TAG)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            context.workManager.enqueueUniquePeriodicWork(TAG, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
