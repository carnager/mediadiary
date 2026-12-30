package dev.mediadiary.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Data of a page. It outlives the page while another one is on top, and loads
 * again after a change or when it is more than a minute old.
 */
open class Load<T>(private val scope: CoroutineScope, private val fetch: suspend () -> T) {
    var data by mutableStateOf<T?>(null)
        protected set
    var error by mutableStateOf<Throwable?>(null)
        protected set
    var busy by mutableStateOf(false)
        private set
    private var job: Job? = null
    private var version = -1
    private var loadedAt = 0L

    fun update(change: (T) -> T) { data = data?.let(change) }

    fun ensure() {
        if (version != Api.changes || System.currentTimeMillis() - loadedAt > 60_000) refresh()
    }

    fun refresh() {
        version = Api.changes
        run { data = fetch(); loadedAt = System.currentTimeMillis() }
    }

    /** One request at a time. A new one replaces the one before. */
    protected fun run(block: suspend () -> Unit) {
        job?.cancel()
        busy = true
        job = scope.launch {
            try {
                block()
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadedAt = 0
                error = e
                if (e is ApiException && e.code == 401) Api.signedOut()
            }
            busy = false
        }
    }
}

/** A list that loads further pages. `C` tells where the next page starts. */
class Pages<T, C : Any>(scope: CoroutineScope, private val page: suspend (C?) -> Pair<List<T>, C?>) :
    Load<Pair<List<T>, C?>>(scope, { page(null) }) {
    val items get() = data?.first.orEmpty()
    val more get() = data?.second != null

    fun loadMore() {
        val cursor = data?.second ?: return
        if (busy) return
        run {
            val (added, next) = page(cursor)
            data = (items + added) to next
        }
    }
}

class PageData : ViewModel() {
    val all = HashMap<String, Load<*>>()
}

@Suppress("UNCHECKED_CAST")
@Composable
private fun <L : Load<*>> remembered(key: String, create: (CoroutineScope) -> L): L {
    val page = viewModel<PageData>()
    val load = page.all.getOrPut(key) { create(page.viewModelScope) } as L
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(load, Api.changes) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { load.ensure() } }
    return load
}

@Composable
fun <T> load(key: String, fetch: suspend () -> T): Load<T> = remembered(key) { Load(it, fetch) }

@Composable
fun <T, C : Any> pages(key: String, page: suspend (C?) -> Pair<List<T>, C?>): Pages<T, C> = remembered(key) { Pages(it, page) }
