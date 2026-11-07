package dev.vishnuv.realitycheck.ui.about

import androidx.annotation.StringRes
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.feedback.Delivery
import dev.vishnuv.realitycheck.feedback.FeedbackChat
import dev.vishnuv.realitycheck.feedback.FeedbackProblem

/** The id of the first reply not yet seen, or null. */
fun dotsFor(chat: FeedbackChat): String? = chat.messages.firstOrNull { !it.mine && !it.seen }?.id

/** The newest message is mine and delivered. */
fun showGotIt(chat: FeedbackChat): Boolean = chat.messages.lastOrNull()?.let { it.mine && it.delivery == Delivery.SENT } == true

/** "Write a message…" until a reply exists, then "Write back…". */
@StringRes
fun boxHint(chat: FeedbackChat): Int =
    if (chat.messages.any { !it.mine }) R.string.about_box_hint_back else R.string.about_box_hint

/** After the daily limit, trying again can't work until tomorrow; the limit line says why. */
fun offerTryAgain(problem: FeedbackProblem?): Boolean = problem != FeedbackProblem.LIMIT

/** Android 13+, notifications off, not asked before, and a message has gone through. */
fun shouldAskNotifications(chat: FeedbackChat, sdk: Int, allowed: Boolean): Boolean =
    sdk >= 33 && !allowed && !chat.askedNotifications && chat.messages.any { it.mine && it.delivery == Delivery.SENT }
