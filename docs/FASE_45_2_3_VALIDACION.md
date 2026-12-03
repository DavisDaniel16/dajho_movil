# Fase 45.2.3 — Evidencia y límites

Referencia: 3899942, develop/v2.0. El propietario verificó físicamente en Samsung SM-S908E resumen del 25/11 en cero y 27/11 en145. El agente no ejecutó APK, ADB ni instrumentación. Se conservan esas correcciones.

## Caja: causa comprobada y límite de atribución

La inspección remota encuentra caja42 abierta desde2026-11-24 con monto_inicial40. Las10 y14 están cerradas. El índice único parcial caja_una_abierta_por_negocio impide una segunda apertura.

abrir_caja(p_negocio bigint,p_monto_inicial numeric) retorna bigint; admite importe no negativo con dos decimales y verifica membresía y negocio activo. cerrar_caja(p_negocio bigint,p_monto_declarado numeric) retorna numeric (diferencia, que puede ser negativa). Android ya enviaba los nombres correctos y10 se convierte en10.00: no hay evidencia de que el importe sea el problema ni de un objeto JSON faltante.

Esto prueba un impedimento real para abrir otra caja, pero no prueba qué excepción exacta originó el mensaje genérico del dispositivo: no se accedió a su Logcat ni SQLite. Las operaciones locales pendientes tampoco fueron inspeccionadas en el teléfono. No se inventa su estado.

Corrección: contrato testeable de importe/parámetros/respuestas escalares; consulta previa firmada; rechazo explícito de segunda apertura, cierre inexistente, movimientos pendientes y respuesta incierta. Snapshot malformado se rechaza antes de persistir o enviar. Cuenta/negocio/epoch se capturan al abrir formulario y se revalidan después de esperar mutex. Solo tras respuesta válida se actualiza estado/listado cacheado de caja, conservando histórico. Timeout tras envío exige verificar antes de reintentar; no confirma éxito ni culpa al importe.

No se abrió ni cerró una caja remota para verificar. No se cambió arquitectura de identidad de caja.

## Lecturas remotas ejecutadas

Supabase CLI vinculada itiosytelrpxkmfeormx, db query --linked; exclusivamente SELECT:

- pg_proc/pg_namespace con pg_get_functiondef, argumentos, retorno y has_function_privilege para abrir_caja/cerrar_caja/listar_gestion.
- information_schema.columns de caja; consulta limitada de id/estado/importes/fechas del negocio6 sin datos personales.
- pg_constraint/pg_indexes/pg_trigger/pg_policies y relrowsecurity de caja. Se verificó el cuerpo de registrar_auditoria.
- has_table_privilege authenticated SELECT caja=true. RLS caja habilitado; política caja_ver restringida a membresías/soporte. EXECUTE RPC authenticated=true, anon=false.
- Definición real de deudas_negocio: solo fiados estado abierto, por lo que no sirve como historial pagado.
- Definición real de balance_comercio: movimientos por método, ventas completadas con venta_pago.metodo distinto de fiado, abonos y gastos; agrupación y totales sobre la misma fuente. Se conservan su significado y la reconciliación local UUID.
- Contratos columnas/RLS/SELECT/FK de fiado: lectura authenticated permitida con mis_negocios/soporte, estados abierto/pagado/anulado; relaciones compuestas fiado_cliente_id_negocio_id_fkey y fiado_venta_id_negocio_id_fkey inspeccionadas antes de usar historial.
- SELECT adicional de pg_constraint para las relaciones compuestas detalle_venta→venta/variante y variante→producto; has_table_privilege de authenticated sobre fiado, cliente, venta, detalle_venta, variante y producto=true. El historial usa esas relaciones explícitas para evitar ambigüedad y conservar el detalle.

Sin DDL, DML, backups ni cambios Supabase/Brevo.

## Inicio y filtros

Catálogo era la única tarjeta con Widget.Dajho.Card.QuickAccess; este fijaba amarillo incondicional. No estaba seleccionada por HomeFragment. Las seis tarjetas usan ahora estilo neutro compartido con ripple/pulsación/foco y contraste de teclado. Se conservan iconos planos y diseño.

Filtros de balance/cobrar/pagar comparten FinancialFiltersSheet, BottomSheetDialogFragment XML con superficie DAJHO, selección visible, Aplicar/Limpiar, scroll e insets. Rango validado, fecha comercial Guayaquil, combinación de dimensiones, totales de los mismos movimientos mostrados y estado vacío. Los borradores no aplican hasta confirmar; se conserva estado al recrear y entre pestañas.

La lectura paginada de fiado conserva las cuentas pagadas/anuladas y sus detalles con el cliente autenticado y RLS existentes. El historial completo tiene caché separada por cuenta/negocio; los saldos locales prevalecen durante operaciones pendientes. Se informa cuando el historial es incompleto; una actualización de la RPC de abiertas no borra la caché pagada.

La reconciliación UUID y la interpretación de fiado permanecen en BalanceRepository/LocalBalance. No se añade fiado como cobro efectivo.

## Autenticación

Ver [informe Auth](FASE_45_2_3_AUTH.md). El usuario confirmó 404 en navegador y destino final https://dajho.com/. La consulta HEAD al destino limpio el 03/12/2026 devolvió HTTP 200. Se corrigió una incompatibilidad local demostrada entre callback por defecto del SDK y Manifest, pero **el 404 histórico del navegador no está resuelto ni atribuido definitivamente**. Falta verificar la cadena de redirecciones y Site URL/allowlist/plantilla o seguimiento de clics. El informe identifica las secciones exactas Dashboard a revisar y las fuentes oficiales.

No se crearon cuentas, enviaron correos ni cerró la sesión del propietario. No se leyeron ni expusieron contraseñas SMTP, claves o JWT.

## Validación automatizada y física

Resultado final del 03/12/2026: `:app:testDebugUnitTest :app:lintDebug` terminó con BUILD SUCCESSFUL. El informe JVM registra **335 pruebas, 0 fallos, 0 omitidas**: se conservan las 305 anteriores y se añaden 30. Lint terminó sin errores bloqueantes y reporta **907 advertencias** en el proyecto; no se presenta como análisis sin advertencias. Las inspecciones IDE de los componentes nuevos no encontraron errores; mantienen avisos de estilo, traducción y API Parcelable obsoleta. Las reproducciones RED de Home y mensaje404 fallaron antes de corregir. Las pruebas nuevas ejercen lógica de caja/filtros, XML Material real y SDK Auth con transporte MockEngine; no son mutaciones en backend ni validación física integral.

Pendiente física: aspecto/contraste/foco de tarjetas, sheet con teclado y pantallas pequeñas, aplicación/limpieza de filtros, reconexión y estado caja42, registro/confirmación/recovery y enlace que genera404. Sin autorización de cuentas/correos ni APK no se realizan esas acciones.

Los archivos de fuente financieros de resumen, la cola histórica y ENABLE_REMOTE_SIZE_SYNC no se reescriben. PDF y hs_err_pid23764.log se mantienen excluidos.

La lectura del historial se verificó contra metadatos remotos y en pruebas del cliente PostgREST con transporte sustituido. Su ejecución HTTP con la sesión real del propietario y su visualización en Samsung siguen pendientes; no se usaron los tokens compartidos para probarla.

## Archivos de esta entrega

Rutas relativas al repositorio; 39 archivos:

- Kotlin (20), bajo app/src/main/java/com/example/dajho/: AppErrors.kt, AuthRedirect.kt, AuthRequests.kt, BalanceFragment.kt, CashOperationContract.kt, CashRegisterRepository.kt, DebtHistoryRepository.kt, DeudaDetalleAdapter.kt, DeudasFragment.kt, DeudasOverviewFragment.kt, FinancialFiltersSheet.kt, ForgotPasswordActivity.kt, FormDialogs.kt, LoginActivity.kt, ManagementFragment.kt, OperationalFilters.kt, PayablesFragment.kt, RegisterActivity.kt, ResetPasswordActivity.kt, SupabaseClient.kt.
- Recursos (6), bajo app/src/main/res/: layout/fragment_home.xml, layout/sheet_financial_filters.xml, values/home_styles.xml, values/filter_strings.xml, color/home_access_background.xml, color/home_access_outline.xml.
- Pruebas (8), bajo app/src/test/java/com/example/dajho/: Auth404RegressionTest.kt, AuthRedirectContractTest.kt, AuthRequestsTest.kt, CashOperationContractTest.kt, DebtHistoryContractTest.kt, FinancialFiltersSheetTest.kt, FinancialFiltersTest.kt, HomeAccessCardTest.kt.
- Documentación (5): CHANGELOG.md, docs/ROADMAP.md, docs/TESTING.md, docs/FASE_45_2_3_AUTH.md y este informe.

El código validado puede publicarse, pero la fase no se presenta como cerrada mientras quede sin identificar el 404 histórico y sin validar físicamente los flujos intervenidos.
