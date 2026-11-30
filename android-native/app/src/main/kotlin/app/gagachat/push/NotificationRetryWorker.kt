package app.gagachat.push

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.gagachat.core.model.NotificationDecision
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

/**
 * Replays a notification that could not be posted the first time.
 *
 * A failed post is almost always transient — the notification channel has not
 * been created yet after a cold start, the app was briefly rate-limited by the
 * OEM, or the process died mid-post. Dropping those silently is exactly what
 * the spec forbids, so they are queued here and retried with exponential
 * backoff.
 */
@HiltWorker
class NotificationRetryWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val specJson = inputData.getString(KEY_SPEC) ?: return Result.success()
        val decisionJson = inputData.getString(KEY_DECISION) ?: return Result.success()

        val spec = runCatching { json.decodeFromString<NotificationSpec>(specJson) }.getOrNull()
            ?: return Result.failure()
        val decision = runCatching { json.decodeFromString<NotificationDecision>(decisionJson) }.getOrNull()
            ?: return Result.failure()

        val posted = NotificationHelper.showEvent(
            context = applicationContext,
            spec = spec,
            decision = decision,
            settings = null,
        )
        return when {
            posted -> Result.success()
            runAttemptCount < MAX_ATTEMPTS -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        const val KEY_SPEC = "spec"
        const val KEY_DECISION = "decision"
        private const val MAX_ATTEMPTS = 5
        private val json = Json { ignoreUnknownKeys = true }
    }
}

/** Queues failed notification posts for exponential-backoff retry. */
object NotificationRetryScheduler {

    private val json = Json { ignoreUnknownKeys = true }

    fun enqueue(context: Context, spec: NotificationSpec, decision: NotificationDecision) {
        runCatching {
            val data = workDataOf(
                NotificationRetryWorker.KEY_SPEC to json.encodeToString(NotificationSpec.serializer(), spec),
                NotificationRetryWorker.KEY_DECISION to
                    json.encodeToString(NotificationDecision.serializer(), decision),
            )
            val request = OneTimeWorkRequestBuilder<NotificationRetryWorker>()
                .setInputData(data)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag(TAG)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "$TAG-${spec.notificationId}",
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    private const val TAG = "gaga-notification-retry"
}
