package dev.vishnuv.realitycheck.ui.onboarding

import android.app.Activity
import android.util.Log
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import dev.vishnuv.realitycheck.BuildConfig

// Google decides whether the dialog actually shows (quota, sideloaded builds); either way the user carries on
suspend fun requestReview(activity: Activity) {
    runCatching {
        val manager = ReviewManagerFactory.create(activity)
        manager.launchReview(activity, manager.requestReview())
    }.onFailure { if (BuildConfig.DEBUG) Log.d("RealityCheck", "Review flow unavailable", it) }
}
