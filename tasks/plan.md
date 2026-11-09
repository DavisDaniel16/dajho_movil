# Plan de cierre de brechas de DAJHO

> Prioridad actual: consulta aumentada de productos mediante QR, según la última aclaración del usuario. Ver [ra_productos_qr.md](ra_productos_qr.md) y las tareas QR-01 a QR-10 de [todo.md](todo.md). El plan de brechas y el historial de mapas/estanterías se conservan.


Fecha: 2026-11-09. Estado: planificación; implementación pendiente.
Seguimiento: [todo.md](todo.md).

## Objetivo y alcance

Corregir primero la integridad de compras, ventas, caja, abonos y sincronización; después completar los requisitos funcionales. El análisis de partida es estático sobre Kotlin y SQL locales, con pruebas unitarias exitosas. No equivale a verificar el backend desplegado.

Decisiones confirmadas:
- Los descuentos permanecen en dólares, con tope por vendedor y mínimo por ítem; no se pide ni registra motivo de descuento. Esto no elimina motivos de anulación o ajuste.
- El comerciante utiliza su talonario físico de imprenta autorizada. DAJHO registra el número como referencia y muestra un resumen; no genera ni imprime comprobantes de sus ventas.
- La facturación electrónica corresponde exclusivamente a las suscripciones de DAJHO.
- La especificación funcional no impone PWA ni stack tecnológico. Se mantiene la app Android actual.
- El archivo fuente está en E:/Descargas/Especificacion_DAJHO_Negocio_Popular.md. Su copia versionada se preparará en la tarea 01.

## Criterio de ejecución

Una tarea debe entregar un recorrido verificable. Usar cambios de 1–5 archivos cuando sea posible; dividir antes de implementar si el alcance crece. El listado de archivos en todo.md es orientativo, no autorización para sobrescribir contenido existente.

Orden general:
1. P0: contratos, compras, cola, atomicidad, conflictos y precios.
2. P1: talonario, cobro, caja y registro.
3. P2: inventario, fiados, escaneo, etiquetas e importación.
4. P3: reportes, auditoría y administración.
5. P4: suscripciones, facturación, retención y respaldo.
6. P5: validación integral y piloto.

La tarea 11, retirar la emisión de comprobantes, puede adelantarse después de la 01 por ser un incumplimiento explícito. La dependencia numérica no obliga a retrasar tareas independientes.

## Índice de tareas y commits

| ID | Prioridad | Entrega | Commit previsto |
|---|---|---|---|
| 01 | P0 | Fijar la especificación funcional | `docs: alinear la especificacion funcional de DAJHO` |
| 02 | P0 | Verificar el contrato real del backend | `docs: documentar contratos y evidencia del backend` |
| 03 | P0 | Corregir el envío de compras | `fix: sincronizar compras mediante la RPC idempotente` |
| 04 | P0 | Conservar fallos de sincronización | `fix: conservar operaciones rechazadas para revision` |
| 05 | P0 | Separar pendientes por identidad | `fix: aislar la cola de sincronizacion por usuario` |
| 06 | P0 | Guardar ventas locales de forma atómica | `fix: persistir ventas offline en una transaccion` |
| 07 | P0 | Guardar abonos y gastos de forma atómica | `fix: guardar abonos y gastos offline atomicamente` |
| 08 | P0 | Revisar conflictos desde la app | `feat: permitir revisar conflictos de sincronizacion` |
| 09 | P0 | Reconciliar datos después de sincronizar | `fix: reconciliar datos locales tras la sincronizacion` |
| 10 | P0 | Imponer precios del servidor | `fix: calcular los precios de venta en el servidor` |
| 11 | P1 | Retirar el comprobante de venta generado | `fix: mostrar ventas sin generar comprobantes` |
| 12 | P1 | Eliminar el motivo del descuento | `fix: retirar el motivo obligatorio del descuento` |
| 13 | P1 | Registrar la referencia del talonario | `feat: registrar la referencia de la nota del talonario` |
| 14 | P1 | Advertir ventas superiores a 200 USD | `feat: advertir la identificacion en ventas superiores a 200` |
| 15 | P1 | Completar pagos mixtos | `feat: completar el cobro con pagos mixtos` |
| 16 | P1 | Confirmar estado de caja | `fix: mantener consistente el estado de caja` |
| 17 | P1 | Completar registro de negocio | `feat: completar los datos del registro del negocio` |
| 18 | P2 | Completar edición de variantes y búsqueda | `feat: completar minimos y busqueda del catalogo` |
| 19 | P2 | Desactivar categorías y sugerir temporadas | `feat: completar categorias y temporadas` |
| 20 | P2 | Registrar ajustes guiados | `feat: registrar ajustes guiados de inventario` |
| 21 | P2 | Contar inventario por categoría | `feat: realizar conteos fisicos por categoria` |
| 22 | P2 | Avisar vencimientos de fiados | `feat: mostrar alertas de vencimiento de fiados` |
| 23 | P2 | Registrar fecha de gasto | `feat: conservar la fecha seleccionada del gasto` |
| 24 | P2 | Escanear códigos con cámara | `feat: escanear productos con la camara` |
| 25 | P2 | Generar etiquetas por variante | `feat: generar hojas PDF de etiquetas de variantes` |
| 26 | P2 | Previsualizar importación de productos | `feat: previsualizar la importacion de productos` |
| 27 | P2 | Confirmar importación idempotente | `feat: importar lotes de productos sin duplicados` |
| 28 | P3 | Reportar ventas y productos más vendidos | `feat: consultar reportes Pro de ventas` |
| 29 | P3 | Reportar utilidad y descuentos | `feat: reportar utilidad y descuentos por vendedor` |
| 30 | P3 | Reportar cartera y temporadas | `feat: reportar cartera y ventas por temporada` |
| 31 | P3 | Exportar reportes Pro | `feat: exportar reportes Pro a PDF y Excel` |
| 32 | P3 | Completar auditoría operativa y sesiones | `feat: completar la bitacora de auditoria` |
| 33 | P3 | Completar controles de administración | `feat: completar el acceso y panel administrativo` |
| 34 | P4 | Completar prueba y límites de planes | `feat: automatizar la prueba Pro y los limites de planes` |
| 35 | P4 | Cobrar Pro por tarjeta recurrente | `feat: integrar cobros recurrentes del plan Pro` |
| 36 | P4 | Crear facturas SaaS pendientes | `feat: registrar facturas pendientes por cobros Pro` |
| 37 | P4 | Firmar y transmitir facturas SaaS | `feat: emitir facturas electronicas de suscripciones` |
| 38 | P4 | Reintentar y entregar facturas | `feat: reintentar y entregar facturas de suscripcion` |
| 39 | P4 | Aplicar retención y respaldos | `feat: aplicar conservacion y archivo de datos` |
| 40 | P5 | Cerrar la matriz de cumplimiento | `test: verificar el cumplimiento integral de DAJHO` |

## Política de commits

- Commit de este plan: `docs: planificar el cierre de brechas de DAJHO`.
- Para cada tarea: implementar → validar → revisar diff → commit → registrar hash y evidencia en todo.md.
- Cada commit contiene una sola corrección o capacidad y sus pruebas. Separar refactorizaciones grandes.
- Seleccionar rutas o fragmentos concretos; no usar `git add .`. No incluir secretos, archivos locales ni resultados de compilación.
- No mezclar cambios preexistentes de login, registro, recuperación de contraseña, manifiesto y home con este plan o arreglos no relacionados.
- Si una tarea necesita cambios que el usuario ya tiene sin commit, revisar y separar las modificaciones antes de incorporarlas.
- Usar ramas cortas por bloque al comenzar su implementación; no cambiar de rama con trabajo ajeno sin aislarlo.
- No hacer push, merge, release ni despliegue como parte de la planificación.
- Las migraciones serán nuevas y aditivas cuando corresponda; no reescribir migraciones aplicadas ni borrar datos históricos para ajustarlos al nuevo requisito.
- Mantener compatibilidad del backend con clientes anteriores durante la transición; retirar columnas solo mediante una tarea de migración específica si resulta necesario.

## Verificación común

- Cambios Android: ejecutar pruebas enfocadas y `.\\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`.
- Cambios de UI: prueba instrumentada o comprobación manual en dispositivo de los criterios afectados, con recreación de pantalla cuando aplique.
- Cambios SQL: pruebas transaccionales en entorno aislado con roles reales, reintentos, concurrencia y aislamiento entre negocios.
- Las pruebas de red simulada deben verificar el contrato real: endpoint, parámetros y tratamiento de respuesta/error.
- Antes de emitir un commit, comprobar diff y que el cambio no añade datos sensibles. Documentación pura requiere revisión documental, no una compilación innecesaria.
- Registrar resultado real, entorno y limitaciones. No marcar pruebas o requisitos como cumplidos si no se ejecutaron.
- Para Supabase, cargar las guías correspondientes y verificar herramientas/documentación antes de implementar SQL, auth o funciones. Generar migraciones con el flujo del proyecto y revisar advisors.
- Evitar pruebas que solo copien la implementación; cubrir fallos que podrían perder dinero, stock o registros.

## Checkpoints

- A: tareas 03–09. Compra enviada al endpoint correcto; rechazo preservado; transacciones locales todo o nada; cuentas aisladas; reconciliación sin doble aplicación.
- B: tareas 10–17. Precios del servidor, cobro mixto, referencia de talonario, caja y resumen histórico coherentes; sin comprobantes generados.
- C: tareas 18–27. Inventario y catálogo completos; lectura de etiquetas impresas; importación reintentable.
- D: tareas 28–34. Reportes correctos y protegidos, auditoría completa, MFA y planes verificados.
- E: tareas 35–40. Cobro de suscripción y factura de extremo a extremo en pruebas; conservación y restauración verificadas; matriz final revisable.

## Riesgos y dependencias externas

| Riesgo o dato faltante | Tratamiento |
|---|---|
| SQL local distinto del backend desplegado | Tarea 02: verificar antes de cambiar contratos; marcar lo que requiera acceso. |
| Cola antigua sin estado o usuario | Migración conservadora y revisión; nunca eliminar operaciones ambiguas. |
| Refresco remoto pisa efectos offline | Reconciliar base remota y pendientes con transacciones y pruebas de fallo. |
| Precio cambió mientras el equipo estaba offline | Solicitar revisión del cobro; no alterar silenciosamente el importe pagado. |
| Archivos grandes como ManagementFragment y CobroBottomSheet | Extraer componentes enfocados solo cuando la tarea lo necesite; refactor y comportamiento en commits separados. |
| Proveedor de tarjeta sin elegir | Tarea 35 depende de contrato, sandbox y credenciales del servidor. |
| Firma y emisión SRI | Tareas 37–38 dependen de identidad del emisor, certificado y ambiente de pruebas; validar documentación vigente. |
| Plazos tributarios y eliminación | Tarea 39 requiere política confirmada antes de activar borrado; mantener modo de simulación. |
| Respaldos, disponibilidad, costos y SUS | Requieren evidencia de infraestructura o piloto; no inferir desde el repositorio. |

## Estado de partida de Git

Rama observada: master. Existen cambios previos en AndroidManifest.xml, LoginActivity.kt, RegisterActivity.kt, fragment_home.xml y archivos nuevos de recuperación de contraseña y recursos. El commit de planificación incluirá exclusivamente tasks/plan.md y tasks/todo.md.

## Definición de terminado

Una tarea termina cuando cumple sus criterios, tiene validación registrada y commit identificado. El cierre del plan exige evidencia por requisito, no un porcentaje estimado. El trabajo pendiente de acceso, proveedor o validación externa permanece abierto.
