package com.example.dajho

import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate

/**
 * Actividad exclusiva de depuración (Debug) para visualizar y probar de forma interactiva
 * todos los componentes, tokens de color, tipografía y estados del sistema de diseño DAJHO 2.0.
 *
 * Utiliza datos 100% ficticios y no realiza llamadas a Supabase, SQLite ni servicios de producción.
 */
class DesignSystemPreviewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_design_system_preview)

        val btnToggleTheme = findViewById<Button>(R.id.btnToggleTheme)
        btnToggleTheme?.setOnClickListener {
            val currentMode = AppCompatDelegate.getDefaultNightMode()
            if (currentMode == AppCompatDelegate.MODE_NIGHT_YES) {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            } else {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            }
        }
    }
}
