package dev.vishnuv.realitycheck.util

import android.content.Context
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources

/**
 * A line of copy as a string resource and its arguments, so pure Kotlin (the copy files, JVM-tested) can say
 * what to show without a Context, and the words live in strings.xml for translation. An argument that is itself a
 * [Txt] is resolved first. Tests read the English back with the test helper `english()`.
 */
sealed interface Txt {
    data class Str(@StringRes val id: Int, val args: List<Any> = emptyList()) : Txt
    data class Plural(@PluralsRes val id: Int, val count: Int, val args: List<Any> = emptyList()) : Txt

    fun resolve(res: Resources): String = when (this) {
        is Str -> if (args.isEmpty()) res.getString(id) else res.getString(id, *resolved(res))
        is Plural -> res.getQuantityString(id, count, *resolved(res))
    }

    private fun resolved(res: Resources): Array<Any> = when (this) {
        is Str -> args
        is Plural -> args
    }.map { if (it is Txt) it.resolve(res) else it }.toTypedArray()
}

fun txt(@StringRes id: Int, vararg args: Any): Txt = Txt.Str(id, args.toList())

// count is also the first argument (%1$d), as most plurals say the number
fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): Txt = Txt.Plural(id, count, listOf<Any>(count) + args)

fun Context.text(t: Txt): String = t.resolve(resources)

@Composable
fun text(t: Txt): String = t.resolve(LocalResources.current)

/** Where [str] reads strings: the app's resources, or strings.xml itself in JVM tests (a ServiceLoader entry there). */
interface StringSource {
    fun get(@StringRes id: Int, args: Array<out Any>): String
    fun resolve(t: Txt): String
}

object Strings {
    @Volatile private var source: StringSource? = null

    fun install(context: Context) {
        val app = context.applicationContext ?: context
        source = object : StringSource {
            override fun get(id: Int, args: Array<out Any>): String =
                if (args.isEmpty()) app.getString(id) else app.getString(id, *args)

            override fun resolve(t: Txt): String = t.resolve(app.resources)
        }
    }

    private fun source(): StringSource =
        source ?: java.util.ServiceLoader.load(StringSource::class.java).first().also { source = it }

    internal fun get(@StringRes id: Int, args: Array<out Any>): String = source().get(id, args)

    internal fun resolve(t: Txt): String = source().resolve(t)
}

/**
 * A string resource from code with no Context and no composition (copy functions, view models, click handlers). In
 * a composable's own body use stringResource, which follows configuration changes.
 */
fun str(@StringRes id: Int, vararg args: Any): String = Strings.get(id, args)

/** A [Txt], plurals included, the same way as [str]: from code with no Context and no composition. */
fun str(t: Txt): String = Strings.resolve(t)
