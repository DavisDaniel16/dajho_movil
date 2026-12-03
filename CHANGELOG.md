# CHANGELOG — DAJHO POS

Historial completo de cambios, fases de desarrollo e hitos técnicos registrados en el repositorio de **DAJHO**.

---

## [DAJHO 2.0] — Fases de Desarrollo

### [Fase 45.2.4] - Verificación y recuperación de cuentas mediante OTP por correo
- Login con correo/contraseña conservado; registro pendiente abre verificación signup y recuperación utiliza OTP recovery con sesión temporal aislada.
- Pantalla XML/Material reutilizable con correo enmascarado, editor numérico segmentado y pegado, reenvío con espera, carga y restauración sin guardar códigos/contraseñas.
- El formulario de nueva contraseña exige recuperación verificada; controles de identidad/propósito, doble envío y contexto obsoleto. Las sesiones offline y datos comerciales se conservan.
- Callbacks históricos conservados con verificación remota y rechazo de ambigüedades; el fragmento recovery requiere un código nuevo. Logs sanitizados.
- Bloques exactos Token y transición de plantillas preparados para revisión. CLI de lectura confirmó configuración real: OTP de 8 dígitos, 3600 segundos, frecuencia 5s, confirmación obligatoria y Brevo SMTP habilitado. Propuesta 6 dígitos/600 segundos/60 segundos pendiente de autorización. No se modificaron Supabase ni Brevo.
- Validación: 369 pruebas JVM (335 anteriores + 34), 0 fallos/omitidas; lint exitoso con 907 advertencias del proyecto. Sin APK/AAB ni pruebas instrumentadas.
- La entrega local no certifica envío/recepción ni autenticación real en dispositivo; el 404 histórico no se declara resuelto. [Auditoría y límites](docs/FASE_45_2_4_AUTH.md), [plantillas](docs/FASE_45_2_4_PLANTILLAS.md).

### [Fase 45.2.3] - Correcciones de caja, filtros, interfaz y autenticación
- Inicio: las seis tarjetas de gestión comparten superficie neutra y estados de pulsación/foco; se elimina el amarillo permanente de Catálogo sin rediseñar.
- Caja: contrato verificado con RPC remota, consulta previa de caja abierta, validación de importes y respuestas escalares, estado cacheado solo tras confirmación y mensajes específicos. El negocio6 ya tiene la caja42 abierta; no se ejecutaron aperturas/cierres de prueba.
- Filtros XML Material reutilizables de balance/cuentas: aplicar/limpiar, selección visible, fechas Guayaquil, totales coherentes, vacío explícito y conservación del estado. Historial paginado de cuentas por cobrar con RLS, detalle y caché separada, sin sobrescribir efectos offline.
- Auth: callback completo explícito en registro/recuperación, ruta de confirmación unificada, URLs validadas y mensajes 404 por etapa. Destino comunicado https://dajho.com/ (HEAD 200 el 03/12/2026); el 404 histórico sigue pendiente de identificar en la cadena de redirecciones y configuración remota; no se culpa a SMTP.
- Conservadas las correcciones financieras, UUID, Offline-First y tallas remotas desactivadas.
- Validación 03/12/2026: 335 pruebas JVM (305 anteriores + 30 nuevas), 0 fallos/omitidas; lint exitoso con 907 advertencias del proyecto. Sin APK/AAB ni pruebas instrumentadas.
- Evidencia, límites y comprobaciones físicas pendientes en [validación](docs/FASE_45_2_3_VALIDACION.md) e [informe Auth](docs/FASE_45_2_3_AUTH.md).

---

### [Fase 45.2.1] - Corrección de reconciliación financiera y aislamiento de datos
- Resumen por cuenta, negocio y fecha en `retail_cache`; los registros antiguos sin cuenta quedan conservados en `resumen_dia`, sin atribución automática.
- Se elimina la suma de payloads locales sobre totales remotos. Se comprueban UUID con RLS y se conservan los efectos locales cuando la inclusión remota es incierta.
- Política central de recursos, sucursales, entidades, fechas y dependencias; protección entre cuentas para tablas históricas aún compartidas.
- Cancelar una operación restaura únicamente los resúmenes que modificó, incluida la comparación del día siguiente.
- Revisión explícita y auditada de `editar_producto` histórico; coincidencia de estado no equivale a prueba de ejecución. Respuestas `void` no se deserializan.
- Preferencias históricas de tallas conservadas; sincronización remota desactivada.
- Clasificación de errores, diagnóstico sanitizado y descarte de consultas de otra fecha/cuenta/negocio, incluso A→B→A.
- Selector de fechas anteriores desde la etiqueta del resumen, sin rediseñar la pantalla.
- Inspección CLI remota de solo lectura y pruebas JVM documentadas en [validación de la fase](docs/FASE_45_2_1_VALIDACION.md). Sin APK/AAB, ADB ni cambios remotos.

---

### [Fase 45.2] - Corrección de sincronización por recurso y consistencia Offline-First

> Auditoría 45.2.1: las afirmaciones originales de reconciliación financiera segura no estaban respaldadas por su implementación. No filtraba fechas ni leía los contratos reales de ventas/gastos; las cinco pruebas añadidas no ejecutaban el refresco. La reconciliación histórica no se introdujo en este commit. La suite original sí aprobó 239 pruebas al verificarse, sin que esto demostrara aquellos comportamientos.
- **Desbloqueo del Resumen Diario ante Operaciones Administrativas (`HomeFragment.kt`)**:
  - Corrección de `HomeFragment.kt`: se sustituyó la verificación demasiado general `hasLocalPending(negocioId)` por una evaluación filtrada de operaciones financieras pendientes (`registrar_venta`, `gasto`, `abono`).
  - Las operaciones administrativas o de catálogo no financieras (como `editar_producto` o `guardar_talla_config`) ya no bloquean la consulta remota ni el refresco de las métricas diarias del dashboard.
- **Visualización Correcta de Días Sin Ventas**:
  - Fechas sin movimientos comerciales que devuelven `$0.00` desde la RPC `resumen_dia` se muestran correctamente como un total confirmado de `$0.00` sin tratarse como error de conexión o carga.
- **Incorporación de Efectos Financieros Locales no Sincronizados**:
  - `HomeFragment` calcula e incorpora los montos de ventas o gastos locales no sincronizados para la fecha consultada sobre la línea de base devuelta por la RPC remota.
- **Reconciliación Segura de Ediciones de Producto Históricas**:
  - Reconciliación de operaciones administrativas históricas retenidas en `requiere_revision` (como el ítem de producto ID 5).
- **Suite de Pruebas Unitarias Aprobadas**:
  - Adición de `Phase452SyncAndOfflineConsistencyTest.kt` y paso de **239 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 45.1] - Gestión administrativa segura de empleados y validación de membresías
- **Mejora del Formulario de Edición de Empleados (`EmpleadosFragment.kt`)**:
  - Reemplazado el campo de texto libre por selectores desplegables Material Design 3 para el estado (Activo/Inactivo) y la asignación de sucursales reales del negocio más la opción "Sin asignar".
  - Diálogo de confirmación explícito al desactivar un empleado ("¿Estás seguro de desactivar a [Nombre]?").
- **Exigencia de Conexión a Internet para Cambios Administrativos**:
  - Las operaciones de creación, activación, desactivación, asignación de sucursal y modificación de límites de descuento exigen conexión activa a Internet y confirmación directa del servidor, impidiendo encolar cambios de permisos como transacciones offline.
- **Suite de Pruebas Unitarias Aprobadas**:
  - Adición de `Phase451EmployeeSecurityTest.kt` y paso de **234 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 45] - Consolidación de empleados, sucursales y permisos comerciales
- **Consolidación del Módulo de Empleados (`EmpleadosFragment.kt`, `NuevoEmpleadoBottomSheet.kt`)**:
  - Búsqueda y filtrado multicriterio de empleados por nombre, correo, estado (activos/inactivos) y sucursal.
  - Edición de estado (`activo`), límite de descuento comercial en USD (`tope_descuento_usd`) y sucursal asignada.
  - Soporte para desasignación segura de sucursales enviando "Sin asignar", "sin sucursal", "ninguna" o texto vacío a la RPC `editar_empleado_operacion`.
- **Aislamiento Estricto por Cuenta en Caché de Empleados y Sucursales**:
  - `EmpleadosFragment` y `NuevoEmpleadoBottomSheet` actualizados para consultar y guardar la caché de empleados y sucursales en SQLite bajo la clave aislada `${userId}_${negocioId}_$modulo`.
- **Control de Acceso y Límites de Descuento por Rol**:
  - Acceso administrativo a `EmpleadosFragment` y gestión de sucursales restringido exclusivamente al rol `propietario`.
  - Validación del límite de descuento (`tope_descuento_usd`) en la interfaz de cobro (`CobroBottomSheet`) y en la RPC `registrar_venta` de PostgreSQL.
- **Suite de Pruebas Unitarias Aprobadas**:
  - Adición de pruebas de aislamiento y filtrado en `EmployeeModuleTest` y paso de **228 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 44.7.2] - Estabilización local y suspensión preventiva de sincronización remota de tallas
- **Interruptor Centralizado de Sincronización Remota (`SizeCatalogRepository.kt`)**:
  - Incorporado `ENABLE_REMOTE_SIZE_SYNC = false` desactivado por defecto.
  - La gestión de tallas personalizadas opera 100% en almacenamiento local SQLite aislado por `(userId, negocioId)`.
  - Se suspenden solicitudes a las RPCs remotas (`guardar_talla_config`, `obtener_tallas_config`) hasta la previa autorización y despliegue del script de migración SQL.
- **Sincronización Independiente de Ventas (`SyncQueuePolicy.kt`)**:
  - `SyncQueuePolicy.next` omite solicitudes de tallas cuando la bandera remota está inactiva, permitiendo que ventas (`registrar_venta`), gastos, abonos y compras continúen sincronizándose sin interrupción.
- **Suite de Pruebas Unitarias Aprobadas**:
  - Adición de prueba para la bandera de sincronización y paso de **224 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 44.7.1] - Cierre de bloqueos de confirmación e integridad de tallas
- **Función de Validación Fina `validateSizeConfigResponse` (`SyncManager.kt`)**:
  - Implementación de `validateSizeConfigResponse` en `SyncManager`: valida `conflicto == false`, UUID devuelto válido, negocio coincidente, tipo y nombre normalizados, estado activo coincidente y versión servida coherente (`p_version + 1` o `1`).
  - Si la validación falla o la talla no existe localmente, no se llama a `completePending` y se conserva la operación pendiente para revisión.
- **Identidad Inmutable e Integridad por Usuario (`SizeCatalogRepository.kt`)**:
  - Implementado `loadSizesForUser`: acepta `userId` explícito y evita invocar `BusinessSession.localUserId` desde la sesión global durante operaciones asíncronas en segundo plano.
  - Protección en `refreshRemote`: descarte del resultado remoto si cambia el usuario activo durante llamadas suspendidas de red.
- **Suite de Pruebas Unitarias Aprobadas**:
  - Adición de pruebas de validación fina de respuestas RPC y paso de **223 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 44.7] - Validación segura de operaciones pendientes y confirmaciones remotas de tallas
- **Consolidación Restringida a Solicitudes No Enviadas (`SizeCatalogRepository.kt`, `DajhoDatabase.kt`)**:
  - `updatePendingPayload` exige que la solicitud pendiente tenga `attempts == 0` y `state == 'pendiente'`. Si la operación ya fue intentada, conserva el payload y encola una nueva solicitud dependiente.
- **Validación Estricta de Respuestas Remotas (`SyncManager.kt`)**:
  - `SyncManager` valida que la respuesta de `guardar_talla_config` contenga `conflicto == false`, ID válido, versión servida mayor a 0 y corresponda al negocio antes de llamar a `completePending`. Respuestas incompletas conservan la solicitud para revisión.
- **Contrato SQL e Idempotencia Estricta (`20261203_configuracion_tallas.sql`)**:
  - `guardar_talla_config`: exige `p_version = 0` para creaciones e igualdad exacta `p_version = v_rec.version` para actualizaciones. Idempotencia estricta mediante `IS DISTINCT FROM` comparando el payload original guardado en `solicitud_operacion`.
- **Suite de Pruebas Unitarias Aprobadas**:
  - Paso de **222 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 44.6] - Confirmación transaccional e idempotencia de sincronización de tallas
- **Consolidación de Modificaciones Offline Consecutivas (`SizeCatalogRepository.kt`, `DajhoDatabase.kt`)**:
  - Implementado `updatePendingPayload`: al realizar múltiples modificaciones locales offline sobre una misma talla antes de conectar a la red, se actualiza el payload del ítem pendiente no enviado reutilizando su `requestId` original.
  - Preservación de la última intención del usuario sin encolar solicitudes duplicadas o generar conflictos innecesarios.
- **Fusión Sensible a Cambios Pendientes (`mergeSizes`)**:
  - `mergeSizes` comprueba la presencia de ítems de sincronización pendientes en `pending_sync`. Si existen cambios locales sin confirmar para una talla, se respeta el estado local deseado (`activo`/`orden`) actualizando únicamente la versión servida.
- **Contrato e Idempotencia en PostgreSQL (`20261203_configuracion_tallas.sql`)**:
  - `guardar_talla_config`: exige `p_version = 0` para creaciones e igualdad exacta `p_version = v_rec.version` para actualizaciones.
  - Registro de idempotencia estricto en `solicitud_operacion`: almacena el payload y la respuesta JSON original (`v_res`), revalidando que reintentos por `p_solicitud` coincidan exactamente con la solicitud guardada.
- **Suite de Pruebas Unitarias Aprobadas**:
  - Adición de prueba para modificaciones offline consecutivas y paso de **222 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 44.5] - Control de concurrencia y versiones confirmadas de tallas
- **Modelo de Versiones Confirmadas e Intactas (`TallaConfigItem`, `SizeCatalogRepository.kt`)**:
  - Contrato explícito: `p_version = 0` para creación de una talla nueva no confirmada; `p_version = version` para actualización de una talla confirmada existente.
  - Se eliminó el incremento prematuro de versión en Android antes de recibir respuesta del servidor.
  - Confirmación e incremento de versión exclusivamente ejecutados por PostgreSQL en el servidor remoto al recibir una actualización válida.
- **Manejo de Sesión Inmutable en `refreshRemote`**:
  - Descarte completo del resultado si se detecta cambio de usuario/sesión activa durante la ejecución asíncrona de `refreshRemote`.
- **Actualización de Versión Servidor en `SyncManager.kt`**:
  - Tras la respuesta remota exitosa `{"conflicto": false, "version": N}`, `SyncManager` actualiza la versión confirmada `version = N` en SQLite local.
- **Suite de Pruebas Unitarias Aprobadas**:
  - Paso de **221 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 44.4] - Aislamiento estricto de persistencia local por cuenta y negocio
- **Eliminación Total de Fallbacks de Consulta Aislada (`DajhoDatabase.kt`)**:
  - Eliminada cualquier consulta alternativa o fallback un-isolated (`negocio_id = ? AND modulo = ?`) en `DajhoDatabase.getGestionItems`. Si no existe copia aislada para la cuenta activa, se retorna `null` evitando fugas de datos entre cuentas en dispositivos compartidos.
- **Eliminación de la Identidad Genérica `"local"` (`SizeCatalogRepository.kt`)**:
  - Eliminado todo uso de `"local"` como identidad de usuario. Exigencia estricta de una cuenta autenticada válida (`BusinessSession.localUserId`) antes de leer o guardar configuraciones.
- **Captura Inmutable de Identidad en Operaciones Asíncronas (`refreshRemote`)**:
  - Captura previa de `capturedUserId` en `refreshRemote` antes de llamadas suspendidas a la red. Si la sesión activa cambia durante la llamada asíncrona, se aborta la entrega para prevenir fugas cross-account.
- **Pruebas Unitarias de Aislamiento Real**:
  - Pruebas reales en Robolectric SQLite verificando aislamiento estricto entre cuentas y **221 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 44.3] - Integridad transaccional, aislamiento de cuentas e idempotencia de tallas
- **Concurrencia Optimista Exacta e Idempotencia por Payload en RPC (`20261203_configuracion_tallas.sql`)**:
  - En la RPC `guardar_talla_config`, la versión cliente esperada debe coincidir exactamente con la versión almacenada (`p_version = v_rec.version`). Si difiere, se retorna respuesta estructurada de conflicto `{"conflicto": true}`.
  - Verificación de idempotencia estricta en `solicitud_operacion` comprobando que la solicitud reutilizada conserve el mismo payload original (`v_op.datos = v_payload`).
- **UUIDs Aleatorios Independientes y Escritura Atómica Local (`SizeCatalogRepository.kt`)**:
  - Generación de UUIDs aleatorios únicos (`UUID.randomUUID()`) para cada nueva modificación de talla.
  - Guardado local en SQLite e inserción del ítem pendiente ejecutados en una misma transacción atómica (`db.atomic { ... }`).
- **Manejo de Respuestas de Conflicto en `SyncManager.kt`**:
  - Detección explícita de `{"conflicto": true}` en respuestas de sincronización de tallas, marcando la operación con motivo de versión sin llamar a `completePending`.
- **Aislamiento de Recursos en `SyncQueuePolicy.kt`**:
  - Asignación del recurso `size-config:tipo:nombre` para garantizar que un bloqueo en la configuración de una talla jamás detenga ventas o transacciones independientes.
- **Suite de Pruebas Unitarias Aprobadas**:
  - Paso de **219 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 44.2] - Corrección de hallazgos de auditoría en persistencia, seguridad y sincronización de tallas
- **Optimización de Encolamiento de Tallas (`SizeCatalogRepository.kt`)**:
  - Corrección del encolamiento masivo en `saveSizes`. Ahora únicamente se encolan en `SyncManager` las tallas modificadas o agregadas explícitamente (`syncItems`), evitando la saturación con ítems no alterados.
- **Respuesta Estructurada de Concurrencia Optimista en RPC SQL (`20261203_configuracion_tallas.sql`)**:
  - En lugar de abortar con `RAISE EXCEPTION`, la RPC `guardar_talla_config` devuelve un objeto JSON estructurado `{"conflicto": true, "version_servidor": ...}` al detectar versiones clientes obsoletas, resolviendo conflictos limpiamente.
- **Idempotencia Estricta con Resultado Consistente**:
  - `guardar_talla_config` guarda la respuesta JSON del registro en `solicitud_operacion.datos` y la retorna idéntica en reintentos por `p_solicitud`.
- **Inclusión del Script SQL en Control de Versiones**:
  - Ajustado `.gitignore` (`!supabase/migrations/*.sql`) para rastrear el script de migración SQL en Git sin exponer respaldos privados.
- **Suite de Pruebas Unitarias Aprobadas**:
  - Paso de **217 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 44.1] - Corrección de seguridad, aislamiento de cuentas y control de versiones de tallas
- **Control de Concurrencia Optimista en PostgreSQL**:
  - Corrección de la RPC `guardar_talla_config` (`20261203_configuracion_tallas.sql`) para comparar `p_version` con la versión almacenada, rechazando actualizaciones obsoletas antes de incrementar.
- **Endurecimiento de Seguridad PostgreSQL**:
  - Revocación de permisos directos `INSERT`, `UPDATE` y `DELETE` sobre `configuracion_talla` para `authenticated`, `anon` y `PUBLIC`. Modificaciones canalizadas exclusivamente vía RPC `SECURITY DEFINER`.
- **Aislamiento de Cuentas en SQLite (`DajhoDatabase.kt`)**:
  - Eliminado todo fallback sin identidad de cuenta o cadena genérica `"local"`. Consultas y escrituras locales aisladas por `(userId, negocioId)`.
- **Reglas de Normalización**:
  - Restricción explícita que impide agregar o activar `"Única"` o `"Sin talla"` en el catálogo de calzado (`calzado`).
- **Suite de Pruebas Unitarias Aprobadas**:
  - Paso de **217 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 44] - Persistencia remota y sincronización de tallas personalizadas por negocio
- **Persistencia Remota y Aislamiento por Cuenta/Negocio**:
  - Implementación de arquitectura de sincronización de tallas personalizadas (`TallaConfigItem`) aisladas por UUID de usuario y `negocio_id` en SQLite (`DajhoDatabase`).
  - `SizeCatalogRepository.refreshRemote(...)`: Consulta remota `obtener_tallas_config` con fusión local/remota basada en versión (`version`) y estado activo.
  - Encolamiento idempotente de modificaciones (`guardar_talla_config`) sin bloquear ventas u operaciones financieras independientes.
  - Preparación del script SQL `20261203_configuracion_tallas.sql` (tabla `configuracion_talla`, índices, RLS y RPCs `guardar_talla_config` / `obtener_tallas_config`) pendiente de despliegue remoto.
- **Aclaración y Protocolo en `AGENTS.md`**:
  - Incorporada la regla obligatoria de persistencia centrada en la identidad del usuario (`user_id`) y membresía de negocio (`negocio_id`), no en el dispositivo físico.
- **Suite de Pruebas Unitarias Aprobadas**:
  - Adición de `Phase44RemoteSizePersistenceTest` y paso de **216 pruebas unitarias JVM** en verde (`:app:testDebugUnitTest`).

---

### [Fase 43] - Documentación técnica y estandarización del desarrollo
- **Creación de documentación técnica oficial**:
  - `AGENTS.md`: Protocolo permanente de agentes de desarrollo, tecnologías y restricciones.
  - `README.md`: Descripción general del proyecto POS, funcionalidades y arquitectura.
  - `CHANGELOG.md`: Historial de fases y versiones.
  - `CONTRIBUTING.md`: Guía de contribución y flujo de Git.
  - `docs/ARCHITECTURE.md`: Diagramas Mermaid de arquitectura, flujos de venta y sincronización offline.
  - `docs/DATABASE.md`: Documentación del esquema PostgreSQL (Supabase) y SQLite local (`DajhoDatabase`).
  - `docs/SECURITY.md`: Políticas RLS, tokens JWT, límites de descuento y desinfectador de entradas.
  - `docs/TESTING.md`: Estrategia de pruebas unitarias JVM y análisis estático.
  - `docs/ROADMAP.md`: Estado de capacidades (implementado, parcial, pendiente).
  - `docs/DESIGN_SYSTEM.md`: Sistema de diseño, paleta de colores, componentes Material 3 y Skeleton Loading.
- **Ajuste de `.gitignore`**:
  - Habilitada la inclusión selectiva de archivos de documentación pública mientras se mantiene la exclusión estricta de respaldos SQL, bases de datos comerciales, credenciales y archivos temporales.

---

### [Fase 42] - Clasificación formal de calzado/ropa, normalización de tallas y pruebas de regresión
- **Clasificación Multicriterio Calzado/Ropa**:
  - Implementación de `ClothingFootwearHelper.isFootwear(...)` evaluando nombre de categoría (botas, sandalias, mocasines, tacones, pantuflas, etc.), tallas numéricas en variantes (15.0 a 50.0) y nombre de producto.
- **Normalización de Tallas**:
  - Unificación de etiquetas duplicadas (`"UNICA"`, `"ÚNICA"`, `"unica"` $\rightarrow$ `"Única"`).
- **Suite de Pruebas Unitarias Aprobada**:
  - Cobertura completa de regresión con 208 pruebas unitarias JVM en verde (`:app:testDebugUnitTest`).

---

### [Fase 41] - Integración del módulo de empleados, permisos por rol y desasignación de sucursales
- **Módulo de Empleados**:
  - Control de acceso por rol (`propietario` vs `vendedor`) en la interfaz de usuario.
  - Restricción de módulos administrativos para vendedores.
  - Edición e inactivación de empleados, límites de descuento por vendedor y asignación a sucursales.
  - Preparación del script SQL `20261202_desasignar_sucursal_empleado.sql` para desvinculación transparente de sucursal.

---

### [Fase 40] - Ajustes en consulta aumentada de productos QR, geometría y aislamiento por sucursal
- **Realidad Aumentada y Consulta QR**:
  - Ajuste de motor de geometría `QrOverlayGeometry` y rastreador `QrOverlayTracker`.
  - Aislamiento de catálogo y existencias por sucursal (`StockBranchRepository`).
  - Navegación espacial y recuperación en caché local de productos por SKU.

---

### [Fase 39] - Políticas de sincronización offline y cola de operaciones desacoplada
- **Cola de Sincronización Transaccional**:
  - Introducción de `SyncQueuePolicy` para evaluar dependencias de recursos (`FINANCIAL`, `product-metadata:$id`, `variant:$id`).
  - Las operaciones de configuración de tallas locales se completan automáticamente en la cola sin bloquear transacciones independientes.
  - Reintentos continuos de ventas, abonos y compras sin interrupciones por ítems en revisión.

---

### [Fase 38] - Configuración de tallas personalizadas, ordenamiento y catálogo de vestimenta
- **Catálogo de Tallas por Negocio**:
  - Implementación de `SizeCatalogRepository` y `ConfiguracionTallasFragment`.
  - Ordenamiento natural de prendas de vestir (`XS`..`4XL`) y numérico para calzado (`34`..`45`).
  - Persistencia local de preferencias en SQLite por `negocio_id`.

---

### [Fase 37] - Administración de prendas, calzado y matriz de variantes por talla y color
- **Matriz de Variantes Talla/Color**:
  - `TallaColorMatrixView` para la generación ágil de combinaciones de prendas y calzado.
  - Validación de precios (costo, venta, mínimo) e inventario inicial en `NuevoProductoBottomSheet` y `EditarProductoBottomSheet`.

---

### [Fase 36] - Gestión de balance de caja, cierres y resumen financiero local
- **Balance y Caja**:
  - Implementación de `BalanceRepository` y `LocalBalance`.
  - Presentación de ingresos, egresos, ventas a crédito y abonos del día en `BalanceFragment`.

---

### [Fase 35] - Rediseño del detalle de venta, historial de transacciones y exportación de comprobantes
- **Detalle de Venta y Documentos Comerciales**:
  - `DetalleVentaBottomSheet` y `SaleDetailRepository`.
  - Desglose de ítems, vendedor atribuyente, cliente, método de pago y fecha.
  - Exportación de documentos comerciales y comprobantes.

---

### [Fase 34] - Flujo renovado de cobranza, resumen de pago y comprobante de venta
- **Cobro e Idempotencia**:
  - Rediseño de `CobroBottomSheet` y `VentaExitosaBottomSheet`.
  - Generador visual de recibos en imagen `ReceiptImageGenerator`.
  - Validación de límites de descuento por vendedor al momento de confirmar el cobro.

---

### [Fase 33] - Arquitectura Cache-First, estados de carga y Skeleton Loading en la UI
- **Carga Rápida y UI Adaptativa**:
  - Implementación de `CacheFirstLoad`, `LoadingStatus` y `SkeletonLoadingView` para transiciones fluidas de pantalla.

---

## [DAJHO 1.0] — Fases Históricas Previas (1 a 32)

- **Fase 32**: Carrito de ventas renovado con catálogo, cantidades y resumen de cobro.
- **Fase 31**: Avisos visuales de DAJHO con estados, temas y continuidad entre pantallas.
- **Fase 30**: Avisos claros de errores y guardado local pendiente de sincronización.
- **Fase 29**: Cambio de contraseña desde Configuración y perfil.
- **Fase 28**: Bloqueo por inactividad opcional desde Configuración y perfil.
- **Fase 27**: Sesión persistente offline, cierre seguro y pruebas de acceso.
- **Fase 26**: Bloqueo global con biometría y credenciales del dispositivo.
- **Fase 25**: Control de inactividad y desbloqueo vinculado a la cuenta.
- **Fase 24**: Suite de pruebas instrumentalizadas de UI, inflación de temas y restauración de estado.
- **Fase 23**: Soporte integral de Modo Oscuro (Dark Theme) y componentes de UI adaptativos.
- **Fase 22**: Exportador de reportes a Excel y formateo avanzado de comprobantes de caja.
- **Fase 21**: Módulo de Administración centralizada para superusuarios y soporte.
- **Fase 20**: Arquitectura de persistencia local unificada con `DajhoDatabase` y `DajhoApplication`.
- **Fase 19**: Cola de sincronización transaccional offline (`PendingSyncItem`).
- **Fase 18**: Generador automático de SKU e incorporación de categoría, temporada y límites de producto.
- **Fase 17**: Integración completa de gestión del negocio y corrección del módulo de caja.
- **Fase 16**: Implementación de seguridad por roles en la UI (ocultar acciones administrativas a vendedores).
- **Fase 15**: Implementación de validaciones estrictas y transacciones RPC en creación de productos.
