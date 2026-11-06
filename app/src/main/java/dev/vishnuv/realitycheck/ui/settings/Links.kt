package dev.vishnuv.realitycheck.ui.settings

import dev.vishnuv.realitycheck.R
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

// The published policy, on DoomPet's own Firebase Hosting site
const val PRIVACY_POLICY_URL = "https://doompet.web.app/privacy"

fun openLink(context: Context, url: String) {
    if (!start(context, url)) Toast.makeText(context, R.string.toast_no_app_for_link, Toast.LENGTH_SHORT).show()
}

// A store link, not the in-app review API: Play says not to trigger that from a button, and its quota can
// show nothing. The automatic review prompt belongs to onboarding.
fun openStoreListing(context: Context) {
    val id = context.packageName
    if (start(context, "market://details?id=$id")) return
    openLink(context, "https://play.google.com/store/apps/details?id=$id")
}

private fun start(context: Context, url: String): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
