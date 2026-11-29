package com.tradebot.app

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context

/** Turns the periodic background update on or off to match the settings. Framework only, no extra libraries. */
object BackgroundScheduler {

    private const val JOB_ID = 4201

    /** Returns null on success, or a short message the user can read. */
    fun apply(context: Context, settings: AppSettings): String? {
        return try {
            val scheduler = context.getSystemService(JobScheduler::class.java)
                ?: return "This phone has no job scheduler."
            if (!settings.backgroundUpdates) {
                scheduler.cancel(JOB_ID)
                return null
            }
            val periodMs = if (settings.interval == "1d") 6L * 3_600_000L else 3_600_000L
            val existing = scheduler.getPendingJob(JOB_ID)
            // Keep the running schedule when nothing changed, so opening the app does not restart the timer.
            if (existing != null && existing.isPeriodic && existing.intervalMillis == periodMs) return null
            val info = JobInfo.Builder(JOB_ID, ComponentName(context, UpdateJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(periodMs)
                .setPersisted(true)
                .build()
            if (scheduler.schedule(info) == JobScheduler.RESULT_SUCCESS) null
            else "Android refused to schedule the background update."
        } catch (e: Exception) {
            "Could not schedule the background update: ${e.message}"
        }
    }
}
