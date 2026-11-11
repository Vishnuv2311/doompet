package dev.vishnuv.realitycheck.ui.settings

import dev.vishnuv.realitycheck.R
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.google.android.gms.oss.licenses.OssLicensesMenuActivity
import dev.vishnuv.realitycheck.ui.components.ProblemPill

// The published policy, on DoomPet's own Firebase Hosting site
const val PRIVACY_POLICY_URL = "https://doompet.web.app/privacy"

/** Opens [url] in another app. With no app for it, [pill] says so; without a pill (outside the app's screens), a toast. */
fun openLink(context: Context, url: String, pill: ProblemPill? = null) {
    if (start(context, url)) return
    val text = context.getString(R.string.link_no_app)
    if (pill != null) pill.show(text) else Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

// A store link, not the in-app review API: Play says not to trigger that from a button, and its quota can
// show nothing. The automatic review ask follows a happy moment (ReviewRule).
fun openStoreListing(context: Context, pill: ProblemPill? = null) {
    val id = context.packageName
    if (start(context, "market://details?id=$id")) return
    openLink(context, "https://play.google.com/store/apps/details?id=$id", pill)
}

/** Android's share sheet with one line and DoomPet's Play link. */
fun shareDoomPet(context: Context) {
    val link = "https://play.google.com/store/apps/details?id=${context.packageName}"
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.about_share_text, link))
    // The sheet is started from a Context that may not be an Activity
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** The libraries DoomPet is built from and their licences (the oss-licenses plugin's list). */
fun openLicences(context: Context) {
    OssLicensesMenuActivity.setActivityTitle(context.getString(R.string.settings_licences))
    context.startActivity(Intent(context, OssLicensesMenuActivity::class.java))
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
