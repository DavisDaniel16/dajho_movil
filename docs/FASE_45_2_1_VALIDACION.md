# Fase 45.2.1 — Auditoría y validación

Fecha: 2026-11-29. Referencia auditada: `0a33d3cf2933d80c9b2f868b62ba7d8e20b91c53`.
Rama: `develop/v2.0`. La fase fue especificada externamente por el propietario.

## Hallazgos confirmados

1. Los overloads de resumen con userId ignoraban la cuenta y consultaban la misma fila negocio/fecha.
2. El refresco de Home no filtraba fechas, incluía importes libres de cualquier día, ignoraba ventas normales (sin p_total), gastos anidados y tipos comerciales, y excluía reintentos/revisión.
3. No verificaba inclusión UUID: podía sumar una venta libre ya confirmada. Tampoco protegía ayer ni distinguía errores de interpretación de montos cero.
4. Las cinco pruebas de 45.2 no ejercitaban ese refresco. La reconciliación histórica alegada no fue añadida por aquel commit.
5. SyncManager eliminaba preferencias históricas de tallas al intentar sincronizar. Se conserva ahora la fila sin envío.
6. El bloqueo general impedía refrescar recursos independientes. Al acotarlo hubo que proteger cancelaciones de operaciones sin efecto en resumen y tablas aún compartidas entre cuentas.
7. El helper de conexión no comprobaba VALIDATED y el estado de carga ocultaba causas diferentes bajo un mensaje de conexión.

## Implementación y decisiones

- Resúmenes de cuenta/negocio/fecha en la tabla retail_cache existente. Sin migración ni conversión de INTEGER PRIMARY KEY a texto.
- La tabla resumen_dia histórica permanece intacta. Sin dueño verificable no se asigna a la cuenta actual ni a otra cuenta. Las operaciones/efectos históricos se conservan y las cancelaciones financieras sin atribución suficiente requieren revisión.
- DailySummaryRepository usa el mutex de SyncManager y el lector UUID de BalanceRepository con el cliente firmado/RLS. No suma importes locales a los remotos. Si hay inclusión incierta conserva la caché propia; sin caché informa pendientes, sin inventar cero.
- Las operaciones actuales guardan efectos locales y snapshot de cancelación por cuenta, incluyendo comparación del día siguiente. Metadatos, abonos de cliente y cuentas por pagar impagadas no restauran un resumen que no modificaron.
- Política central para recurso, entidad, sucursal, fecha Guayaquil, cuenta/negocio y estados. En deudas/variantes antiguas/caja todavía compartidas, los guards de reemplazo protegen efectos de cualquier cuenta. La arquitectura de identidad de caja permanece pendiente.
- Home mantiene XML/Material y permite abrir un calendario desde la fecha. Se descartan resultados de otra fecha/cuenta/negocio o ciclo A→B→A.
- La revisión de editar_producto consulta membresía activa de propietario y producto; compara normalización SQL y dependencias, reconsulta al confirmar y conserva fila/auditoría como resuelta_estado_satisfecho. No reenvía la solicitud histórica ni acredita su ejecución.
- Los errores distinguen red sin validar, DNS, timeout, HTTP, PostgreSQL, serialización y pendientes. Cancelaciones son control de flujo. Logs: clases, HTTP y SQLSTATE, sin datos privados.
- Se mantienen desactivadas las tallas remotas y se conservan las mejoras de empleados.

## Inspección remota efectivamente ejecutada

CLI instalada: 2.120.0. Se consultó su ayuda antes de usar db query.
Archivo de vinculación comprobado: supabase/.temp/project-ref = itiosytelrpxkmfeormx.
Todos los comandos fueron `supabase db query --linked "<SELECT ...>" --output json`; no se ejecutó DDL, DML, migraciones, backups ni cambios en políticas.

Consultas:

1. Catálogo pg_proc/pg_namespace: pg_get_function_identity_arguments, pg_get_function_result y prosecdef para resumen_dia, registrar_venta, registrar_venta_libre, registrar_gasto_comercio, abonar_cliente, abonar_proveedor, operacion_idempotente, operacion_sucursal y editar_producto.
2. pg_get_functiondef para resumen_dia y editar_producto; information_schema.columns de producto, venta, gasto y solicitud_operacion.
3. generate_series del 24 al 29 y public.resumen_dia(6, fecha), junto a pg_class.relrowsecurity, pg_policies y role_table_grants de las cinco tablas relevantes.
4. pg_get_functiondef de registrar_venta, registrar_venta_libre, registrar_gasto_comercio, abonar_proveedor y operacion_idempotente; has_function_privilege de las nueve RPC para anon/authenticated.

La CLI muestra únicamente el último conjunto de resultados cuando hay varios SELECT: se repitió la consulta de definiciones por separado y se agruparon otras evidencias en jsonb_build_object. No se confundieron conjuntos omitidos con consultas verificadas.

Resultados reales, negocio 6 (hora comercial America/Guayaquil):

| Fecha | Ventas | Ayer | Gastos |
|---|---:|---:|---:|
| 2026-11-24 | 0 | 0 | 0 |
| 2026-11-25 | 0 | 0 | 0 |
| 2026-11-26 | 0 | 0 | 0 |
| 2026-11-27 | 145 | 0 | 0 |
| 2026-11-28 | 0 | 145 | 0 |
| 2026-11-29 | 0 | 0 | 0 |

resumen_dia retorna jsonb con ventas/ayer/gastos numéricos y coalesce a cero. Suma ventas completadas por fecha_dispositivo en Guayaquil y gastos por fecha. Coincide con ResumenDiaDto.

registrar_venta no recibe p_total: calcula precio/subtotal/descuento y exige pagos iguales al total, incluido fiado. registrar_venta_libre recibe p_monto. Los gastos idempotentes leen p_datos.monto/fecha; gasto_comercio impagado genera cuenta por pagar, no gasto; abonar_proveedor registra gasto y recibo. Las RPC financieras retornan bigint, operacion_sucursal jsonb y editar_producto void.

editar_producto verifica propietario/negocio activo, trim nombre, nullif(trim marca,'') y categorías/temporadas. producto no tiene updated_at ni versión de metadatos, por lo que no permite probar modificaciones posteriores o atribución histórica.

RLS está habilitado en venta, gasto, producto, negocio_usuario y solicitud_operacion. authenticated dispone SELECT; los recibos de solicitud_operacion exigen usuario propio/membresía. Las nueve RPC conceden EXECUTE a authenticated y lo deniegan a anon. La inspección CLI es privilegiada: verifica contratos y políticas desplegadas, no sustituye una prueba de JWT/RLS desde un usuario real.

No se encontró un defecto remoto que exigiera proponer SQL correctivo para esta fase.

## Verificación

- Línea base: testDebugUnitTest + lintDebug aprobados; 239 pruebas JVM.
- Reproducciones RED de aislamiento y mensajes/cancelación ejecutadas antes de corregir esos bloques.
- Suite de fase: 305 pruebas JVM, sin fallos ni omitidas; lintDebug aprobado.
- Pruebas usan lógica real de repositorios/políticas/persistencia; se reemplazan los límites de red para simular fallos/confirmaciones. Son distintas de las lecturas remotas reales descritas arriba.
- La auditoría detectó y corrigió fixtures con rutas SQLite demasiado largas para Windows, sin modificar datos de la aplicación.
- No hubo generación APK/AAB, tareas de empaquetado de app, instalación, instrumentación, manipulación del celular ni cierre de sesión del propietario.
- Se preservaron el PDF y el registro de fallo no versionados que ya existían al inicio.

## Archivos de la fase

En app/src/main/java/com/example/dajho:

- Resumen/persistencia: DailySummaryRepository.kt, DailySummaryStorage.kt, DajhoDatabase.kt, LocalOperations.kt, RetailOperations.kt, RetailStorage.kt, BalanceRepository.kt, HomeFragment.kt.
- Cola/revisión: PendingResourcePolicy.kt, SyncQueuePolicy.kt, SyncContract.kt, SyncManager.kt, HistoricalProductResolution.kt, SyncConflictsFragment.kt.
- Consumidores: CashRegisterRepository.kt, CobroBottomSheet.kt, CommercialDocuments.kt, CustomerRepository.kt, DeudasDetalleBottomSheet.kt, EditarProductoBottomSheet.kt, GastoBottomSheet.kt, InventoryOperationsFragment.kt, ManagementFragment.kt, PayablesFragment.kt, StockTransfersFragment.kt.
- Sesión/errores: AppErrors.kt, TechnicalFailures.kt, BusinessSession.kt, SessionAccess.kt, Connectivity.kt, CacheFirstLoad.kt, LoadingStatus.kt, HomeActivity.kt.

En app/src/test/java/com/example/dajho:

- Nuevos: BusinessScopePublicationTest.kt, DailySummaryIsolationTest.kt, DailySummaryRefreshTest.kt, ErrorAndLoadRegressionTest.kt, HistoricalProductResolutionTest.kt, MembershipSnapshotStorageTest.kt, PendingResourcePolicyTest.kt, PendingResourceStorageTest.kt, ScopedLoadAndConnectionTest.kt, SummaryCancellationTest.kt, SyncResponseContractTest.kt.
- Ajustados: OfflineLoadingRegressionTest.kt, Phase452SyncAndOfflineConsistencyTest.kt, RetailDatabaseTest.kt, SaleIdempotencyTest.kt.

Documentación: CHANGELOG.md, docs/ROADMAP.md, docs/ARCHITECTURE.md, docs/TESTING.md y este informe.

## Límites y verificación física pendiente

- La operación ID 5 del celular no fue eliminada, reenviada ni marcada resuelta. La nueva UI permite su revisión explícita cuando se autorice desplegar la app.
- Confirmar en dispositivo la navegación de fechas rápida, calendario/restauración, Wi-Fi validado, caché inmediata, regreso de segundo plano y etiquetas de estado.
- Confirmar con usuarios de prueba el cambio de cuenta/negocio, roles y el diálogo histórico; probar pérdida de ACK con backend/dispositivo de prueba.
- Los datos históricos sin propietario permanecen archivados; no se adjudican automáticamente. La validación JVM desde versiones anteriores no acredita una actualización instalada en el celular.
- La caja conserva su modelo actual; no se certifica conciliación multidispositivo integral ni aislamiento completo de todas las tablas antiguas.
- No se afirma ejecución histórica del producto por coincidencia de sus campos.
