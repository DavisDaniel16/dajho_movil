# 🗺️ Roadmap de Desarrollo — DAJHO 2.0

Plan de trabajo detallado por fases para la evolución de **DAJHO 2.0**, diferenciando el estado actual de cada capacidad.

---

## 1. Estado de Capacidades del Sistema

### 🟢 Implementado
- **Correcciones funcionales y filtros** (45.2.3): tarjetas neutras en Inicio, preflight/contrato de caja y filtros Material compartidos con totales coherentes. [Evidencia](FASE_45_2_3_VALIDACION.md). La validación visual física sigue pendiente.
- **Reconciliación y protección financiera** (Fase 45.2.1): política central por recurso; resumen aislado por cuenta/negocio/fecha; confirmación por UUID y conservación explícita de datos locales si falta evidencia, sin sumar importes inciertos. Revisión histórica auditada de productos y selector de fechas anteriores. Ver [evidencia y límites](FASE_45_2_1_VALIDACION.md); la validación física sigue pendiente.
- **Módulo de Empleados y Permisos Comerciales** (Fases 1, 45 y 45.1): Alta con Edge Function `crear-empleado`, edición administrativa con selectores desplegables Material Design 3 (Activo/Inactivo, sucursales reales del negocio + Sin asignar), diálogo de confirmación de desactivación, exigencia de conexión a Internet para cambios administrativos, límite de descuento por vendedor (`tope_descuento_usd`), búsqueda/filtrado multicriterio y aislamiento estricto por cuenta en caché local SQLite.
- **Arquitectura Offline-First y Persistencia**: `DajhoDatabase` (SQLite) con cola transaccional `PendingSyncItem`.
- **Sincronización Desacoplada** (Fase 39): Reconciliación de preferencias locales e hiper-aislamiento de recursos bloqueados sin detener ventas.
- **Clasificación Formal Calzado / Ropa** (Fase 42): Detección multicriterio basada en categorías (*Botas*, *Sandalias*, *Mocasines*), tallas numéricas e historial de variantes.
- **Normalización de Tallas**: Deduplicación de etiquetas (`"UNICA"` $\rightarrow$ `"Única"`).
- **Consulta Aumentada por QR**: Escaneo CameraX + ML Kit con seguimiento geométrico de panel informativo por SKU (`QrOverlayGeometry`).
- **Cobro e Idempotencia**: Diálogo de cobro, comprobante visual de venta (`ReceiptImageGenerator`), idempotencia por UUID (`solicitud_operacion`).
- **Control de Acceso por Rol**: Interfaz adaptativa que oculta módulos administrativos a vendedores.

### 🟡 Implementado Localmente / Pendiente de Despliegue Remoto
- **OTP por correo (45.2.4)**: signup/recovery implementados y protegidos en Kotlin/XML, cliente temporal aislado, login con contraseña conservado. Configuración real leída: 8 dígitos/3600s/5s, confirmación obligatoria y SMTP Brevo. Pendientes aprobación de propuesta 6/600s/60s, plantillas y comprobación Supabase/Brevo/Samsung; no se declara autenticación OTP terminada. [Auditoría](FASE_45_2_4_AUTH.md), [cambios exactos de plantillas](FASE_45_2_4_PLANTILLAS.md).
- **Autenticación 45.2.3**: callback Android corregido; 404 del navegador aún sin atribución definitiva. Destino comunicado: https://dajho.com/ (HEAD 200 el 03/12/2026). Falta comprobar la cadena de redirecciones, Site URL, Redirect URLs y plantilla; no se modificó configuración remota. [Checklist exacto](FASE_45_2_3_AUTH.md).
- **Persistencia Remota e Integración de Tallas (Fases 44 a 44.7.2)**:
  - *Estado*: Implementación parcial conservada; integración remota suspendida mediante bandera `ENABLE_REMOTE_SIZE_SYNC = false`. La gestión local de tallas en SQLite funciona con aislamiento estricto por `(userId, negocioId)`. Script SQL `20261203_configuracion_tallas.sql` (tabla `configuracion_talla`, RPCs `guardar_talla_config` / `obtener_tallas_config`, contrato de versiones 0/N e idempotencia estricta por payload) corregido y preparado en `supabase/migrations/`.
  - *Pendiente*: Despliegue del script SQL en Supabase remoto, validación completa de UUID/orden, encadenamiento de solicitudes, confirmación remota de operaciones, conciliación histórica y validación cruzada entre cuentas.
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
