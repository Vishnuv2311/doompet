package dev.vishnuv.realitycheck.service

import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner

// Custom LifecycleOwner for ComposeView in Service
class MyLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry: LifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    fun handleLifecycleEvent(event: Lifecycle.Event) {
        lifecycleRegistry.handleLifecycleEvent(event)
    }

    fun performRestore(savedState: android.os.Bundle?) {
        savedStateRegistryController.performRestore(savedState)
    }
}

// A ComposeView added from a Service has no owner of its own; without this Compose crashes
fun View.attachServiceLifecycle(): MyLifecycleOwner {
    val owner = MyLifecycleOwner()
    owner.performRestore(null)
    owner.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    owner.handleLifecycleEvent(Lifecycle.Event.ON_START)
    owner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    setViewTreeLifecycleOwner(owner)
    // Manual tag setting for SavedStateRegistryOwner using R.id directly
    setTag(androidx.savedstate.R.id.view_tree_saved_state_registry_owner, owner)
    return owner
}
