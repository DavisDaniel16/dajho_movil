package com.example.dajho

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface BusinessReportsState {
    data object Loading : BusinessReportsState
    data class Ready(val query: ReportQuery, val report: LoadedReport, val status: String = "") : BusinessReportsState
    data object Failure : BusinessReportsState
}
class BusinessReportsViewModel : ViewModel() {
    var hasStarted = false
        private set
    var periodName = "Este mes"
    var query = ReportQuery(ReportPeriod.resolve(periodName))
    private val mutableState = MutableStateFlow<BusinessReportsState>(BusinessReportsState.Loading)
    val state = mutableState.asStateFlow()
    private var job: Job? = null
    fun load(context: Context, business: Long) {
        hasStarted = true
        val request = query
        job?.cancel()
        val previous=mutableState.value as? BusinessReportsState.Ready
        mutableState.value = if(previous?.query==request) previous.copy(status="Actualizando en segundo plano…")
            else BusinessReportsState.Loading
        val repository = BusinessReportRepository(context.applicationContext)
        job = viewModelScope.launch {
            var cached: LoadedReport? = null
            try {
                cached = repository.cached(business,request)
                cached?.let { mutableState.value=BusinessReportsState.Ready(request,it,
                    if(context.hasInternetConnection()) "Actualizando en segundo plano…" else "Sin conexión · Reporte guardado") }
                val result = repository.load(business, request)
                mutableState.value = BusinessReportsState.Ready(request, result)
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) {
                mutableState.value = cached?.let { BusinessReportsState.Ready(request,it,"No se pudo actualizar. Se conserva el reporte guardado.") }
                    ?: BusinessReportsState.Failure
            }
        }
    }
}
