package com.example.dajho

/** A status line accompanies cached content; it never replaces it. */
internal fun LoadSnapshot<*>.statusText(): String = when {
    error != null && value != null -> "No se pudo actualizar. Se conservan los datos guardados."
    error != null -> "No se pudo cargar. Reintenta cuando tengas conexión."
    offline && value != null -> "Sin conexión · Datos guardados en este dispositivo"
    offline -> "Sin conexión · Conéctate una vez para cargar estos datos."
    refreshing && value != null -> "Actualizando en segundo plano…"
    else -> ""
}
