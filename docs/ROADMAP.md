# 🗺️ Roadmap de Desarrollo — DAJHO 2.0

Plan de trabajo detallado por fases para la evolución de **DAJHO 2.0**, diferenciando el estado actual de cada capacidad.

---

## 1. Estado de Capacidades del Sistema

### 🟢 Implementado
- **Módulo de Empleados** (Fase 1): Alta con Edge Function, edición de rol/estado, asignación/desasignación de sucursales, límite de descuento por vendedor (`tope_descuento_usd`).
- **Arquitectura Offline-First y Persistencia**: `DajhoDatabase` (SQLite) con cola transaccional `PendingSyncItem`.
- **Sincronización Desacoplada** (Fase 39): Reconciliación de preferencias locales e hiper-aislamiento de recursos bloqueados sin detener ventas.
- **Clasificación Formal Calzado / Ropa** (Fase 42): Detección multicriterio basada en categorías (*Botas*, *Sandalias*, *Mocasines*), tallas numéricas e historial de variantes.
- **Normalización de Tallas**: Deduplicación de etiquetas (`"UNICA"` $\rightarrow$ `"Única"`).
- **Consulta Aumentada por QR**: Escaneo CameraX + ML Kit con seguimiento geométrico de panel informativo por SKU (`QrOverlayGeometry`).
- **Cobro e Idempotencia**: Diálogo de cobro, comprobante visual de venta (`ReceiptImageGenerator`), idempotencia por UUID (`solicitud_operacion`).
- **Control de Acceso por Rol**: Interfaz adaptativa que oculta módulos administrativos a vendedores.

### 🟡 Implementado Localmente / Pendiente de Despliegue Remoto
- **Persistencia Remota, Concurrencia Optimista e Idempotencia Estricta de Tallas (Fases 44 a 44.7.1)**:
  - *Estado*: Cliente Kotlin (`SizeCatalogRepository`, `DajhoDatabase`, `SyncManager`) endurecido con función de validación fina de respuestas RPC (`validateSizeConfigResponse`), identidad de usuario inmutable (`loadSizesForUser`), consolidación restringida a solicitudes no intentadas (`attempts == 0`), fusión sensible a cambios pendientes, contrato de versiones confirmadas (`p_version = 0` creación, `p_version = version` actualización), aislamiento por `(userId, negocioId)`, y desarticulación de bloqueos en `SyncQueuePolicy`. Script SQL `20261203_configuracion_tallas.sql` (tabla `configuracion_talla`, contrato de versiones 0/N, respuestas de conflicto JSON, idempotencia estricta por payload en `solicitud_operacion`, revokes de escritura directa y RLS) corregido y preparado en `supabase/migrations/`.
  - *Pendiente*: Despliegue del script SQL en el servidor remoto de Supabase (requiere autorización previa).
- **Script de Desasignación de Sucursales (`20261202_desasignar_sucursal_empleado.sql`)**:
  - *Estado*: Preparado localmente en `supabase/migrations/`.
  - *Pendiente*: Despliegue en el servidor remoto de Supabase (requiere autorización previa).

### 🔴 Pendiente (Próximas Fases)
- **Fase 3: Correcciones técnicas, seguridad e integridad de datos**:
  - Nueva arquitectura de conciliación multidispositivo de caja.
  - Verificación fina de consistencia de saldos entre múltiples dispositivos.
- **Fase 4: Identidad Visual y Pantalla de Inicio**:
  - Incorporación del logo oficial de DAJHO en la pantalla de inicio de sesión (`LoginActivity`).
- **Fase 5: Validación Integral y Entrega Final**:
  - Pruebas físicas en dispositivos reales con cámara (requiere autorización explícita para generar e instalar APK).
  - Generación de APK Release bajo autorización del propietario.

---

## 2. Plan de Fases Futuras

```
[ Fase 43: Documentación Técnica ] ──(Completado)──►
[ Fase 3: Integridad Técnica y Caja Multidispositivo ] ────►
[ Fase 4: Logo Oficial e Identidad de Login ] ────────────►
[ Fase 5: Pruebas Físicas, Validación e Informe Final ] ───►
[ Generación de APK Release Autorizado ]
```
