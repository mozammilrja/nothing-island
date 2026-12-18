package dev.island.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Writes content-free diagnostic events, keeping at most [KEEP] rows. */
@Singleton
class DiagnosticsLog @Inject constructor(private val dao: DiagnosticsDao) {
    fun log(scope: CoroutineScope, kind: String, detail: String = "") {
        scope.launch {
            dao.insert(DiagnosticEvent(kind = kind, detail = detail.take(120)))
            dao.keepLatest(KEEP)
        }
    }

    companion object { const val KEEP = 500 }
}
