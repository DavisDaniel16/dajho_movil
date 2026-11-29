# AGENTS.md — PROTOCOLO Y NORMAS PERMANENTES DE DESARROLLO

Este documento establece el protocolo operativo y las instrucciones permanentes para el desarrollo de la aplicación **DAJHO 2.0**.

---

## 1. Información General del Proyecto

- **Nombre del proyecto**: DAJHO (Sistema POS móvil para comercio de ropa y calzado).
- **Repositorio oficial**: `DavisDaniel16/dajho_movil`
- **Rama principal estable**: `master` *(no realizar merge sin autorización)*
- **Rama activa de desarrollo**: `develop/v2.0`
- **Numeración consecutiva de commits**: Estilo histórico obligatorio `Fase XX: Descripción clara de la funcionalidad o corrección`.

---

## 2. Arquitectura y Tecnologías Autorizadas

- **Arquitectura**: Arquitectura por capas, Repository Pattern, Offline-First, modelo cliente-servidor.
- **Tecnologías de la Aplicación Móvil**:
  - Lenguaje: **Kotlin**
  - Interfaz de Usuario: **XML Layouts + Material Design 3**
  - Base de Datos Local: **SQLiteOpenHelper** (`DajhoDatabase`)
  - Concurrencia: **Kotlin Coroutines**
  - Tareas en segundo plano: **Android WorkManager**
  - Cliente HTTP & Serialización: **Ktor Client** + **kotlinx.serialization**
  - Escaneo e Integración Visión: **CameraX** + **Google ML Kit**
- **Servicios de Backend / BaaS**:
  - **Supabase**: PostgreSQL, GoTrue Auth (JWT + RLS), PostgREST, Storage, Edge Functions.
- **Prohibiciones Tecnológicas**:
  - NO migrar a Jetpack Compose.
  - NO migrar a Room Database.
  - NO incorporar Redis.
  - NO incorporar modelos de Inteligencia Artificial dentro de la aplicación móvil.

---

## 3. Modelo de Persistencia por Cuenta y Negocio (No por Dispositivo)

- **Identidad Centrada en el Usuario y Negocio**:
  - Supabase Auth identifica al usuario mediante su UUID.
  - La tabla `negocio_usuario` y las membresías autorizadas determinan los negocios, roles y sucursales a los que puede acceder.
- **Propiedad del Catálogo y Configuraciones**:
  - El catálogo de productos y configuraciones de tallas personalizadas pertenecen al negocio (`negocio_id`).
  - El propietario configura las tallas de su negocio.
  - Los empleados autorizados acceden al mismo catálogo de tallas del negocio.
  - Cada negocio mantiene su configuración independiente.
  - La cuenta del propietario puede administrar varios negocios sin mezclar sus configuraciones.
  - Al iniciar sesión desde otro dispositivo o reinstalar la aplicación, se recuperan las configuraciones sincronizadas correspondientes a la cuenta y al negocio seleccionado.
- **Persistencia Local y Prevención de Fugas**:
  - SQLite (`DajhoDatabase`) actúa como almacenamiento local y soporte Offline-First.
  - La información local debe estar correctamente aislada por UUID del usuario autenticado (`user_id`) y por el identificador del negocio (`negocio_id`).
  - No utilizar identificadores del dispositivo físico como identidad principal de los datos comerciales.
  - Los UUID de las operaciones se utilizan únicamente para idempotencia y prevención de duplicados.
  - No sincronizar operaciones pendientes de una cuenta utilizando las credenciales de otra.

---

## 4. Control de Versiones y Publicación Automática

- Todo el desarrollo de nuevas fases debe realizarse sobre la rama `develop/v2.0`.
- **Publicación Automática**: Queda autorizada la creación de commits y su envío mediante `git push origin develop/v2.0` al completar y validar cada fase.
- **Protocolo Pre-Push**:
  1. Ejecutar análisis estático y pruebas unitarias JVM (`:app:testDebugUnitTest`).
  2. Verificar `git status --short`.
  3. Auditar que no existan secretos, credenciales ni archivos excluidos.
  4. Validar el formato de commit (`Fase XX: ...`).
- **Protocolo Post-Push**:
  1. Verificar sincronización remota mediante `git status -sb`.

---

## 5. Restricciones de Seguridad e Integridad

- **Gestión de Secretos**:
  - Estrictamente prohibido incluir contraseñas, tokens, llaves privadas API, claves `service_role` de Supabase o credenciales de servicios IA.
  - Prohibido incluir en el repositorio archivos `.env`, bases de datos SQLite con información comercial o respaldos SQL con datos reales (como `backup_dajho_con_datos.sql`).
- **Restricciones sobre Supabase Remoto**:
  - NO ejecutar migraciones automáticas (`db push`, `migration repair`, `db reset`).
  - NO desactivar políticas de Row Level Security (RLS).
  - NO alterar o borrar datos comerciales reales en el servidor remoto.
  - Cualquier cambio estructural o de RPCs en Supabase debe presentarse previamente para autorización.

---

## 6. Restricción Permanente sobre Compilación de APK / AAB y ADB

Hasta que el propietario del proyecto lo autorice expresamente:
- **NO** generar APK Debug ni Release (`assembleDebug`, `assembleRelease`).
- **NO** generar Android App Bundle (`bundleDebug`, `bundleRelease`).
- **NO** ejecutar tareas Gradle de empaquetado de aplicación.
- **NO** instalar aplicaciones mediante ADB ni ejecutar pruebas instrumentadas en dispositivos.
- **Pruebas Permitidas**: Pruebas unitarias sobre la JVM del equipo de desarrollo (`:app:testDebugUnitTest`).

---

## 7. Mantenimiento y Conservación de Funcionalidades

- Conservar todas las capacidades existentes: Offline-First, Realidad Aumentada por QR (CameraX + ML Kit), aislamiento por sucursal, seguridad por roles (`propietario` vs `vendedor`).
- NO reincorporar el módulo de estanterías.
- Conservar la interfaz visual y el sistema de diseño DAJHO 2.0.
