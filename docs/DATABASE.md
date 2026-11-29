# 🗄️ Diseño de Base de Datos — DAJHO 2.0

Documentación técnica del modelo relacional en la nube (**Supabase PostgreSQL**) y la estructura de almacenamiento local offline (**SQLite**).

---

## 1. Modelo Remoto PostgreSQL (Supabase BaaS)

### Tablas Principales

| Tabla | Descripción | Clave Primaria | Control de Acceso (RLS) |
| :--- | :--- | :--- | :--- |
| `negocio` | Registro comercial del negocio/tienda. | `id (bigint)` | Habilitado (`mis_negocios()`) |
| `negocio_usuario` | Membresías de usuarios, roles (`propietario`, `vendedor`), tope de descuento y sucursal asignada. | `(negocio_id, usuario_id)` | Habilitado (`mi_rol()`) |
| `perfil` | Datos del perfil de usuario (nombre, teléfono, fecha). | `id (uuid)` | Habilitado (perfil propio / negocio) |
| `sucursal` | Puntos de venta y matriz del negocio. | `id (bigint)` | Habilitado (`dajho_sucursal_permitida()`) |
| `producto` | Cabecera del producto (nombre, marca, categoría, temporada, visibilidad). | `id (bigint)` | Habilitado por negocio |
| `variante` | Unidades SKU por combinación de talla, color, precios y código de barras. | `id (bigint)` | Habilitado por negocio |
| `stock_sucursal` | Cantidades físicas de cada variante en una sucursal específica. | `(negocio_id, sucursal_id, variante_id)` | Habilitado (`dajho_sucursal_permitida()`) |
| `movimiento_stock_sucursal` | Historial de auditoría de entradas, salidas y ajustes de stock. | `id (bigint)` | Habilitado por sucursal |
| `venta` | Registro de ventas comerciales con cliente, fecha y total. | `id (bigint)` | Habilitado por negocio/sucursal |
| `venta_pago` | Métodos de pago registrados por venta (efectivo, transferencia, fiado). | `id (bigint)` | Habilitado por negocio |
| `detalle_venta` | Líneas de ítems vendidos con precio histórico y cantidad. | `id (bigint)` | Habilitado por negocio |
| `fiado` | Registro de ventas a crédito por cliente. | `id (bigint)` | Habilitado por negocio |
| `abono` | Abonos parciales o totales realizados a cuentas fiadas. | `id (bigint)` | Habilitado por negocio |
| `caja` | Aperturas y cierres diarios de caja con saldo inicial y declarado. | `id (bigint)` | Habilitado por negocio |
| `gasto` | Salidas operativas y gastos registrados. | `id (bigint)` | Habilitado por negocio (Propietario) |
| `compra` / `detalle_compra` | Registro de adquisiciones e insumos de proveedores. | `id (bigint)` | Habilitado por negocio (Propietario) |
| `cuenta_pagar` / `pago_proveedor` | Cuentas por pagar e historial de pagos a proveedores. | `id (bigint)` | Habilitado por negocio (Propietario) |
| `solicitud_operacion` | Registro idempotente de solicitudes procesadas. | `solicitud (uuid)` | Habilitado por usuario/negocio |
| `alta_empleado` | Reserva e historial de alta de empleados con Edge Function. | `solicitud (uuid)` | Restringido a `service_role` |
| `configuracion_talla` *(Preparado SQL local `20261203_configuracion_tallas.sql`)* | Preferencias de tallas activas/personalizadas por negocio (`ropa` / `calzado`) con control de concurrencia optimista. | `id (uuid)` | Lectura SELECT a miembros del negocio. Escrituras directas revocadas; modificaciones exclusivas vía RPC `guardar_talla_config` |

---

### Funciones Almacenadas (RPCs Clave)

- `operacion_sucursal(p_negocio, p_sucursal, p_solicitud, p_tipo, p_datos)`: Enrutador transaccional e idempotente para operaciones de ventas, inventario y variantes por sucursal.
- `registrar_venta(p_negocio, p_uuid_dispositivo, p_fecha_dispositivo, p_items, ...)`: Procesa transaccionalmente el cobro, descuenta inventario, genera fiado si aplica y valida topes de descuento de vendedor.
- `editar_empleado_operacion(p_negocio, p_solicitud, p_datos)`: Asigna o desasigna sucursales y actualiza el estado y límite de descuento de un empleado.
- `contexto_sucursales(p_negocio)`: Retorna la sucursal predeterminada y el listado de sucursales permitidas para la sesión activa.
- `catalogo_sucursal(p_negocio, p_sucursal, p_busqueda, ...)`: Consulta optimizada del catálogo de productos y existencias filtradas por sucursal.
- `guardar_talla_config(p_negocio, p_solicitud, p_tipo, p_nombre, p_activo, p_orden, p_version)` *(Preparado SQL local `20261203_configuracion_tallas.sql`)*: Registro idempotente por payload de la configuración de tallas del negocio con validación exacta de versión (`p_version = v_rec.version`) y respuesta estructurada `{"conflicto": true}`.
- `obtener_tallas_config(p_negocio)` *(Preparado SQL local)*: Recuperación remota del catálogo de tallas configuradas por el negocio.

---

## 2. Modelo Local SQLite (`DajhoDatabase`)

En la aplicación móvil, `DajhoDatabase` extiende `SQLiteOpenHelper` y administra el almacenamiento offline local:

### Tablas SQLiteLocales

1. **`gestion`**:
   - Campos: `id TEXT PRIMARY KEY`, `negocio_id INTEGER`, `modulo TEXT`, `data_json TEXT`.
   - Propósito: Mantiene la caché en JSON de módulos generales (`categoria`, `temporada`, `cliente`, `proveedor`, `empleado`, `sucursal`, `configuracion_tallas`, `caja`).
2. **`pending_sync`**:
   - Campos: `id INTEGER PRIMARY KEY AUTOINCREMENT`, `negocio_id INTEGER`, `tipo TEXT`, `payload_json TEXT`, `request_id TEXT`, `owner_id TEXT`, `status TEXT`, `attempts INTEGER`, `next_retry INTEGER`, `last_error TEXT`, `no_effects INTEGER`, `created_at INTEGER`.
   - Propósito: Cola transaccional de operaciones registradas offline pendientes de sincronizar con Supabase.
3. **`session`**:
   - Campos: `user_id TEXT PRIMARY KEY`, `selected_negocio_id INTEGER`, `memberships_json TEXT`, `updated_at INTEGER`.
   - Propósito: Persistencia de la sesión de usuario y membresías entre reinicios de la aplicación.
4. **`caja_estado`**:
   - Campos: `negocio_id INTEGER PRIMARY KEY`, `abierta INTEGER`, `updated_at INTEGER`.
   - Propósito: Estado rápido de apertura de caja local.
5. **`branch_variants` & `branch_cache`**:
   - Campos: `owner_id TEXT`, `negocio_id INTEGER`, `sucursal_id INTEGER`, `variant_id INTEGER`, `raw_json TEXT`.
   - Propósito: Almacenamiento optimizado del catálogo y existencias por sucursal para la estrategia Cache-First.
