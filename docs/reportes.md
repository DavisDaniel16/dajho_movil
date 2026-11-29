# Reportes de DAJHO

El módulo Reportes y Rentabilidad usa una consulta propia, `reporte_negocio`, para separar las ventas de los cobros. `balance_negocio` conserva su contrato anterior.

## Criterios

- Ventas: total después de descuentos de los tickets completados, incluidos los fiados. Las anulaciones se excluyen.
- Fecha de venta: `venta.registrada`, en America/Guayaquil. No se usa el reloj del dispositivo para contabilizar ventas pendientes de sincronización.
- Costo vendido: cantidad por costo_unitario guardado en detalle_venta, sin consultar el costo actual del catálogo.
- Utilidad bruta: ventas menos costo vendido. El descuento de cabecera se distribuye proporcionalmente entre productos.
- Resultado operativo: utilidad bruta menos gastos registrados; no representa un cálculo fiscal de utilidad neta.
- Cobros: pagos de ventas del período distintos de fiado. Los abonos se suman por su propia fecha y no aumentan ventas ni tickets.
- Balance de entradas y salidas: cobros más abonos menos compras y gastos. No equivale a utilidad ni a efectivo exclusivo de caja.
- Los filtros de vendedor, producto y método seleccionan tickets completos. En pagos mixtos se muestran todos los pagos del ticket una sola vez. Los abonos filtrados corresponden a las ventas que cumplen los filtros, aunque la venta sea anterior al período.
- Gastos y compras solo se muestran sin filtros: no existe una atribución fiable de estos importes a un producto, vendedor o método.
- Productos con nombres iguales se mantienen separados por ID. El ranking alterna producto y variante.

## Períodos

Las fechas usan un inicio inclusivo y un fin exclusivo. Hoy, ayer, semana, mes y año en curso comparan igual número de días inmediatamente anteriores. Mes anterior compara con el mes calendario precedente. El rango personalizado compara con un rango anterior de igual duración. Todo el historial no inventa un período anterior. La interfaz muestra las fechas exactas de comparación.

## Android y exportaciones

BusinessReportRepository obtiene ambos períodos y guarda una instantánea por cuenta, negocio y filtros. El ViewModel cancela consultas anteriores al cambiar filtros y conserva la carga durante una rotación. Sin conexión se requiere una copia de esos mismos filtros; no se presenta el balance histórico como un reporte nuevo.

BusinessReportDocument comparte los cálculos y filas entre pantalla, Excel, PDF y resumen. La pantalla limita la gráfica a los últimos 31 días con ventas y el ranking a 10 filas. Los archivos incluyen todos los días y productos del resultado. El PDF pagina y ajusta líneas largas. La generación de archivos se realiza fuera del hilo principal.

## Verificación y despliegue

La migración es `supabase/migrations/20261123194042_reportes_periodos_rentabilidad.sql`. Añade una función SECURITY INVOKER con comprobación de membresía y negocio activo, conserva RLS y concede ejecución solo a authenticated.

Pruebas:
- `gradlew.bat :app:testDebugUnitTest :app:assembleDebug`
- `gradlew.bat :app:lintDebug`
- `gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.dajho.BusinessReportExportTest"`
- `supabase/tests/reportes_rollback.sql`: datos aislados, descuentos, fiado, abonos, anulaciones, fechas, filtros y acceso ajeno; termina en ROLLBACK.
- `supabase/tests/reportes_validacion_temporal.sql`: incluye la definición de la función para validarla antes del despliegue; también revierte la definición y todos los datos.

Para otro entorno, aplicar la migración mediante el flujo habitual de despliegue del proyecto antes de instalar la app. La consulta no modifica los movimientos del negocio.
