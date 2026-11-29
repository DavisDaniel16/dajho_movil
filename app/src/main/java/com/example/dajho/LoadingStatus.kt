package com.example.dajho

/** A status line accompanies cached content and explains the cause; it never replaces that content. */
internal fun LoadSnapshot<*>.statusText(): String = when {
    error != null -> error.userMessage("cargar los datos") +
        if (value != null) " Se conservan los datos guardados." else ""
    connection == ConnectionState.UNVALIDATED ->
        "La red no tiene internet validado. " +
            if (value != null) "Se conservan los datos guardados." else "Comprueba el acceso de la red."
    connection == ConnectionState.UNKNOWN ->
        "No se pudo comprobar el estado de la red." +
            if (value != null) " Se conservan los datos guardados." else ""
    offline && value != null -> "Sin conexión · Datos guardados en este dispositivo"
    offline -> "Sin conexión · Conéctate una vez para cargar estos datos."
    refreshing && value != null -> "Actualizando en segundo plano…"
    else -> ""
}
