package dev.vishnuv.realitycheck.notes

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.feedback.Reply
import dev.vishnuv.realitycheck.ui.MainActivity
import dev.vishnuv.realitycheck.util.Txt
import dev.vishnuv.realitycheck.util.text
import dev.vishnuv.realitycheck.util.txt

private const val NOTE_CHARS = 80

/** The note's body: the reply's first 80 characters, or a plain line when a push came but the reading failed. */
fun replyNoteText(reply: Reply?): Txt {
    if (reply == null) return txt(R.string.about_reply_note_plain)
    val shown = if (reply.text.length <= NOTE_CHARS) reply.text else reply.text.take(NOTE_CHARS - 1) + "…"
    return txt(R.string.about_reply_note_text, shown)
}

/** DoomPet answering a message from Talk to DoomPet. Its own channel, outside the "Your pet" group. */
object ReplyNotes {
    const val CHANNEL = "replies"
    private const val ID = 30

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val channel = NotificationChannel(CHANNEL, context.getString(R.string.about_channel), NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = context.getString(R.string.about_channel_about) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Takes the note away once the chat is open, where the reply now shows. */
    fun clear(context: Context) = NotificationManagerCompat.from(context).cancel(ID)

    /** A new reply's note, or the plain one when [reply] is null. The text is never logged. */
    fun post(context: Context, reply: Reply?) {
        if (!PetNotes.allowed(context)) return
        val open = PendingIntent.getActivity(
            context,
            ID,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_TALK, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val body = context.text(replyNoteText(reply))
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_doompet)
            .setContentTitle(context.getString(R.string.about_reply_note_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_doompet)
                    .setContentTitle(context.getString(R.string.about_reply_note_title))
                    .setContentText(context.text(replyNoteText(null)))
                    .build(),
            )
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .build()
        try {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(context).notify(ID, notification)
        } catch (e: SecurityException) {
            // Turned off between the check and the post
        }
    }
}
