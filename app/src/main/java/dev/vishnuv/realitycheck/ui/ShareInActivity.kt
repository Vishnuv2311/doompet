package dev.vishnuv.realitycheck.ui

import dev.vishnuv.realitycheck.R
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.vishnuv.realitycheck.ui.builder.ImageInbox
import javax.inject.Inject
import kotlinx.coroutines.launch

// Pictures and zips shared to DoomPet (from ChatGPT, the gallery, Files) land here. It copies them into the inbox while the
// sender's read grant lasts, then brings the app's own task forward with the builder open, so the
// draft the user was working on is still there.
@AndroidEntryPoint
class ShareInActivity : ComponentActivity() {
    @Inject lateinit var inbox: ImageInbox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris = sharedImages(intent)
        lifecycleScope.launch {
            val added = inbox.add(uris)
            if (added == 0) {
                Toast.makeText(this@ShareInActivity, R.string.toast_image_unusable, Toast.LENGTH_SHORT).show()
            } else {
                startActivity(
                    Intent(this@ShareInActivity, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_OPEN_BUILDER, true)
                        .putExtra(MainActivity.EXTRA_YOUR_AI, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                )
            }
            finish()
        }
    }

    private fun sharedImages(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(stream(intent))
        Intent.ACTION_SEND_MULTIPLE -> streams(intent)
        else -> emptyList()
    }

    // Another app's extras are anyone's: one that isn't a Uri, or a class this app doesn't have, reads as nothing
    // shared rather than throwing in onCreate (which would take the reel service's process down with it)
    private fun stream(intent: Intent): Uri? = try {
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra<Parcelable>(Intent.EXTRA_STREAM) as? Uri
    } catch (e: RuntimeException) {
        null
    }

    private fun streams(intent: Intent): List<Uri> = try {
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty().filterIsInstance<Uri>()
        else @Suppress("DEPRECATION") intent.getParcelableArrayListExtra<Parcelable>(Intent.EXTRA_STREAM).orEmpty().filterIsInstance<Uri>()
    } catch (e: RuntimeException) {
        emptyList()
    }
}
