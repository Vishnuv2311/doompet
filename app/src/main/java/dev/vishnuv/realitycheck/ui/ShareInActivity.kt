package dev.vishnuv.realitycheck.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.vishnuv.realitycheck.ui.builder.ImageInbox
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Images shared to DoomPet (from ChatGPT, the gallery) land here. It copies them into the inbox while the
// sender's read grant lasts, then brings the app's own task forward with the builder open, so the
// draft the user was working on is still there.
@AndroidEntryPoint
class ShareInActivity : ComponentActivity() {
    @Inject lateinit var inbox: ImageInbox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris = sharedImages(intent)
        lifecycleScope.launch {
            val added = withContext(Dispatchers.IO) { inbox.add(uris) }
            if (added == 0) {
                Toast.makeText(this@ShareInActivity, "DoomPet couldn't use that image", Toast.LENGTH_SHORT).show()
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

    private fun stream(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)

    private fun streams(intent: Intent): List<Uri> =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else @Suppress("DEPRECATION") intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
}
