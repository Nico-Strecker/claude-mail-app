package de.nico.mail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/** Ein ViewModel-Speicher je Seite im Stapel; so lebt ein Zustand genau so lange wie seine Seite. */
class ScreenStores : ViewModel() {
    private val stores = mutableMapOf<Int, ViewModelStore>()

    fun owner(id: Int): ViewModelStoreOwner = object : ViewModelStoreOwner {
        override val viewModelStore = stores.getOrPut(id) { ViewModelStore() }
    }

    fun keep(ids: Set<Int>) = stores.keys.filter { it !in ids }.forEach { stores.remove(it)?.clear() }

    override fun onCleared() = keep(emptySet())
}
