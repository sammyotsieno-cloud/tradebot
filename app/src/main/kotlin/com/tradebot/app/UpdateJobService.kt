package com.tradebot.app

import android.app.job.JobParameters
import android.app.job.JobService
import kotlin.concurrent.thread

/** Runs one paper-trading update in the background when Android decides the time is right. */
class UpdateJobService : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext
        thread {
            val outcome = PaperUpdater.run(app)
            AppSettings(app).recordAutoRun(System.currentTimeMillis(), outcome.message)
            jobFinished(params, false)
        }
        return true
    }

    // If Android stops the job early, the next periodic run simply tries again. The state file is saved
    // atomically, so an interrupted run cannot leave a half-written account.
    override fun onStopJob(params: JobParameters): Boolean = false
}
