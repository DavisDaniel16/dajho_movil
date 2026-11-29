# Guía de Contribución — DAJHO 2.0

¡Gracias por contribuir al desarrollo de **DAJHO**! Esta guía detalla las normas de desarrollo, flujo de trabajo con Git, estándares de código y seguridad para colaborar en el proyecto.

---

## 1. Flujo de Trabajo y Ramas en Git

- **Repositorio**: `DavisDaniel16/dajho_movil`
- **Rama activa de trabajo**: `develop/v2.0`
- **Rama estable principal**: `master`

### Reglas para Ramas y Commits:
1. Todo el trabajo actual se realiza sobre `develop/v2.0`.
2. **Formato de Commit Obligatorio**:
   ```text
   Fase XX: Descripción clara de la funcionalidad o corrección
   ```
   - Utilizar numeración consecutiva estricta (e.g. `Fase 43`, `Fase 44`).
   - Redacción en español.
   - Sin utilizar Conventional Commits (`feat:`, `fix:`, etc.).
3. **No realizar Merge con `master`** sin la autorización expresa del propietario.

---

## 2. Estándares de Código y Arquitectura

- **Lenguaje**: Kotlin idiomático y limpio.
- **Interfaz de Usuario**: XML Layouts + Material Design 3.
- **Arquitectura**:
  - Arquitectura por capas con Repository Pattern.
  - Estrategia **Offline-First**: escrituras locales inmediatas en `DajhoDatabase` (SQLite) y encolado transaccional en `PendingSyncItem`.
  - Operaciones reactivas con Coroutines y Flow.
- **Prohibiciones**:
  - NO utilizar Jetpack Compose ni Room Database.
  - NO incorporar Redis ni modelos de IA dentro de la app móvil.
  - NO reincorporar el módulo de estanterías.

---

## 3. Seguridad y Manejo de Credenciales

Antes de realizar cualquier commit o push:
1. **Auditoría de Secretos**:
   - Comprueba que **NO** existan tokens de acceso, contraseñas, claves privadas API, ni llaves `service_role` de Supabase en el código.
   - Las configuraciones del entorno deben ir exclusivamente en `local.properties` (no rastreado por Git).
2. **Archivos Excluidos**:
   - Revisa `.gitignore`. Nunca agregues respaldos SQL con datos comerciales reales (e.g. `backup_dajho_con_datos.sql`), bases de datos SQLite locales, ni logs de error.
3. **Restricción sobre Supabase Remoto**:
   - No ejecutes migraciones automáticas ni alteres la base de datos remota sin autorización previa.

---

## 4. Restricción sobre Compilado de APK / AAB y ADB

Hasta que el propietario lo autorice expresamente:
- **NO** generar APK Debug o Release (`assembleDebug`, `assembleRelease`).
- **NO** generar Android App Bundle (`bundleDebug`, `bundleRelease`).
- **NO** instalar aplicaciones mediante ADB ni ejecutar pruebas instrumentadas en dispositivos.
- **Validación Permitida**: Ejecutar la suite de pruebas unitarias sobre JVM:
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```

---

## 5. Proceso de Entrega de una Fase

Al finalizar una fase de desarrollo:
1. Asegura que todas las pruebas unitarias pasen en verde (`:app:testDebugUnitTest`).
2. Verifica `git status` y ejecuta `git diff --check`.
3. Registra el commit correspondiente con el formato `Fase XX: ...`.
4. Envía los cambios a la rama de desarrollo:
   ```bash
   git push origin develop/v2.0
   ```
5. Confirma el estado de sincronización con `git status -sb`.
