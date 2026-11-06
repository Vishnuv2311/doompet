package dev.vishnuv.realitycheck.notes

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.WorkerThread
import dev.vishnuv.realitycheck.overlay.SceneChoice
import dev.vishnuv.realitycheck.overlay.SceneStill
import dev.vishnuv.realitycheck.pack.PackStore
import dev.vishnuv.realitycheck.scene.SceneRef

// The picked scene's name and its picture at a count, for what's drawn outside the app's screens (notes and the
// home screen widget). Same names as Home (ui/home/sceneName), same stills as The record (SceneStill).
object PetLook {
    @WorkerThread
    fun name(ref: SceneRef, packs: PackStore): String = when (ref) {
        is SceneRef.BuiltIn -> SceneChoice.from(ref).label
        // A pack that is gone plays the cat
        is SceneRef.Installed -> packs.get(ref.localId)?.manifest?.name ?: SceneChoice.CAT.label
        is SceneRef.Lab -> str(R.string.pet_look_test_scene)
    }

    // A square still of the scene at that count; null if nothing could be drawn. Decodes every stage once, so
    // callers cache it and ask again only when the stage changes.
    @WorkerThread
    fun still(context: Context, ref: SceneRef, packs: PackStore, framesShown: Int?, count: Int, limit: Int, sizePx: Int): Bitmap? =
        try {
            SceneStill.render(context, ref, packs, sizePx, framesShown = framesShown).at(count, limit)
        } catch (e: Exception) {
            null
        }
}
