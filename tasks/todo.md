# Seguimiento del cierre de brechas DAJHO

> Mejora visual: [implementación y verificación](mejoras_ui.md). Código y comprobaciones locales completados; revisión en dispositivo pendiente. Este seguimiento no cambia los estados del plan QR ni de las brechas funcionales.

> Trabajo actual: [consulta aumentada de productos por QR](ra_productos_qr.md), tareas QR-01 a QR-10. Las 40 tareas originales permanecen pendientes.


Plan: [plan.md](plan.md). Todas las tareas de implementación comienzan pendientes.
Por tarea registrar: estado, evidencia de verificación, commit(s) y limitaciones. No marcar hecho solo por existir código.

## Consulta aumentada de productos por QR — prioridad actual

Estado: QR-01 completada; QR-02 a QR-10 permanecen pendientes. Detalle: [ra_productos_qr.md](ra_productos_qr.md).
El flujo actual de RA de estanterías no satisface por sí mismo la nueva consulta de productos.

### QR-01. Definir el contrato y los estados de consulta

- [x] Implementado, verificado y registrado en Git.
- Dependencias: Ninguna.
- Archivos probables: `app/src/main/java/com/example/dajho/QrProductState.kt`, `app/src/main/java/com/example/dajho/QrPayload.kt`, `app/src/test/java/com/example/dajho/QrPayloadTest.kt`.
- Commit previsto: `feat: definir la consulta aumentada de productos por SKU`.

Criterios:
- [x] El QR contiene únicamente el SKU de una variante; no incluye precio, stock, datos del negocio ni direcciones ejecutables.
- [x] Estados explícitos: buscando QR, buscando producto, producto visible, desconocido, dato local, seguimiento perdido y error/permiso.
- [x] Validar longitud y formato contra el esquema real sin cambiar arbitrariamente mayúsculas, guiones o identidad del SKU; no abrir enlaces ni ejecutar el contenido.

Verificación: `:app:testDebugUnitTest` — 68 pruebas exitosas, incluyendo vacío, inválido, SKU válido, transiciones y respuestas obsoletas. El contrato no contiene operaciones de ventas ni movimientos.
Resultado/evidencia: completado en el commit de QR-01.

### QR-02. Preparar cámara y lectura QR continua

- [ ] Implementado, verificado y registrado en Git.
- Dependencias: QR-01.
- Archivos probables: `app/src/main/java/com/example/dajho/ProductQrCameraController.kt`, `app/src/main/java/com/example/dajho/ProductQrFragment.kt`, `app/build.gradle.kts`, `AndroidManifest.xml`.
- Commit previsto: `feat: detectar codigos QR con CameraX y ML Kit`.

Criterios:
- [ ] Vista previa continua con CameraX CameraController/PreviewView y MlKitAnalyzer configurado solo para QR, con modelo local incluido para lectura offline desde el primer uso.
- [ ] La cámara se vincula al ciclo de vida de la vista; analiza sin bloquear UI ni acumular frames, libera detector/ejecutor y respeta bloqueo de sesión.
- [ ] Gestionar permiso inicial, denegación permanente, ausencia de cámara, linterna si existe y pausa/reanudación; no iniciar simultáneamente una sesión ARCore.

Verificación: Prueba de cámara en teléfono: QR impreso, permiso denegado, volver de segundo plano y orientación. Acceso experimental hasta superar QR-03.
Resultado/evidencia: pendiente. Hash del commit: pendiente.

Avance QR-02/QR-03: cámara, lectura y overlay implementados en código; falta validación física obligatoria con un teléfono y QR impreso.

### QR-03. Demostrar seguimiento visual del QR antes de ampliar

- [ ] Implementado, verificado y registrado en Git.
- Dependencias: QR-02.
- Archivos probables: `app/src/main/java/com/example/dajho/QrOverlayGeometry.kt`, `app/src/main/java/com/example/dajho/ProductQrOverlayView.kt`, `app/src/test/java/com/example/dajho/QrOverlayGeometryTest.kt`, `app/src/main/java/com/example/dajho/ProductQrFragment.kt`.
- Commit previsto: `feat: vincular la informacion visual a la posicion del QR`.

Criterios:
- [ ] Usar esquinas y centro detectados en coordenadas de PreviewView; comprobar recorte, rotación y cambios de tamaño sin aplicar doble transformación.
- [ ] Un contorno o punto y su línea de conexión siguen el mismo QR al mover el teléfono; si faltan esquinas válidas o se pierde detección, retirar el contenido asociado tras una tolerancia corta documentada.
- [ ] Con varios QR, elegir un objetivo explícito o el más próximo al retículo con identidad estable; no saltar de producto ni dibujar sobre posiciones antiguas.

Verificación: Prueba física obligatoria con acercamiento, desplazamiento lateral, inclinación, salida/reentrada y dos QR. Registrar vídeo/evidencia, latencia y jitter. No avanzar a acabado ni declarar RA validada si solo se decodifica el texto.
Resultado/evidencia: pendiente. Hash del commit: pendiente.

### QR-04. Habilitar descripción del producto en el backend

- [ ] Implementado, verificado y registrado en Git.
- Dependencias: QR-03.
- Archivos probables: `supabase/migrations/ (nueva migración)`, `supabase/tests/ (descripción y permisos)`, `docs/contrato_producto_qr.md`.
- Commit previsto: `feat: incorporar descripcion comercial al producto`.

Criterios:
- [ ] Verificar primero esquema y RPC desplegados; añadir descripción opcional, con longitud acotada y texto plano, mediante migración aditiva.
- [ ] Permitir escritura al propietario y lectura al miembro autorizado del negocio; conservar los datos existentes y soportar clientes previos sin crear sobrecargas RPC ambiguas.
- [ ] El catálogo devuelve nombre, marca y descripción; costes, utilidad y datos privados no se muestran en la consulta aumentada del vendedor.

Verificación: Pruebas SQL de lectura/escritura, roles, negocio ajeno, valores vacíos y compatibilidad de payload antiguo. Probar primero en entorno aislado; no desplegar ni borrar datos como parte de este plan.
Resultado/evidencia: pendiente. Hash del commit: pendiente.

Bloqueo QR-04: la consulta de esquema Supabase de solo lectura fue rechazada por permisos; no se creó migración sin verificar tabla, RPC y políticas desplegadas.

### QR-05. Capturar y conservar descripciones desde Android

- [ ] Implementado, verificado y registrado en Git.
- Dependencias: QR-04.
- Archivos probables: `app/src/main/java/com/example/dajho/VarianteDto.kt`, `app/src/main/java/com/example/dajho/NuevoProductoBottomSheet.kt`, `app/src/main/java/com/example/dajho/ProductForms.kt`, `layout de descripción del producto`, `pruebas de descripción/caché`.
- Commit previsto: `feat: editar la descripcion de productos en DAJHO`.

Criterios:
- [ ] Añadir descripción en creación y edición del producto, compartida por sus variantes, sin exigirla para vender.
- [ ] Mantenerla en DTO, payload offline, idempotencia y caché JSON; al actualizar clientes/esquemas no perderla silenciosamente.
- [ ] Mostrar Sin descripción registrada cuando no existe; nunca inventar materiales, características o descripciones con IA.

Verificación: Crear, editar, recrear formulario y consultar offline; probar datos antiguos sin descripción. Si requiere más de cinco archivos, dividir captura y persistencia en dos commits verificables.
Resultado/evidencia: pendiente. Hash del commit: pendiente.

Avance QR-05: `ProductoSimpleDto` ya acepta `descripcion` opcional y la consulta móvil muestra un texto explícito cuando no está disponible. Falta capturarla y persistirla en los formularios hasta completar QR-04.

### QR-06. Generar la etiqueta QR de una variante

- [ ] Implementado, verificado y registrado en Git.
- Dependencias: QR-01.
- Archivos probables: `app/src/main/java/com/example/dajho/ProductQrLabelGenerator.kt`, `app/src/main/java/com/example/dajho/ProductQrLabelPrinter.kt`, `app/src/main/java/com/example/dajho/InventarioFragment.kt`, `pruebas del generador`.
- Commit previsto: `feat: generar etiquetas QR con el SKU de la variante`.

Criterios:
- [ ] Desde una variante, generar QR que decodifique exactamente a su SKU, con margen blanco y contraste suficientes.
- [ ] Previsualizar e imprimir/exportar una etiqueta PDF con nombre/SKU legibles y tamaño documentado; no imponer el marcador de estantería de 15 cm.
- [ ] Cambiar precio o descripción no cambia el QR; el archivo es una etiqueta de producto y no un comprobante de venta.

Verificación: Decodificar el QR generado y escanear la impresión real. Probar SKU largo dentro del límite admitido y escala de impresión. Grillas adhesivas y Code 128 permanecen en el plan general.
Resultado/evidencia: pendiente. Hash del commit: pendiente.

Avance QR-06: se añadió generación local de QR desde el SKU exacto de la variante y previsualización desde Inventario. La imagen no se duplica en Supabase: `variante.sku` es el payload canónico almacenado por la base de datos. Falta validar impresión/decodificación física.

### QR-07. Resolver el producto exacto y el origen de los datos

- [ ] Implementado, verificado y registrado en Git.
- Dependencias: QR-05, QR-06.
- Archivos probables: `app/src/main/java/com/example/dajho/ProductQrRepository.kt`, `app/src/main/java/com/example/dajho/CatalogRepository.kt`, `app/src/main/java/com/example/dajho/DajhoDatabase.kt`, `app/src/test/java/com/example/dajho/ProductQrRepositoryTest.kt`, `supabase/tests/ (si cambia la consulta)`.
- Commit previsto: `feat: consultar variantes por QR dentro del negocio activo`.

Criterios:
- [ ] Buscar SKU exacto dentro de la membresía activa; no confundir coincidencias parciales de la búsqueda actual y tratar duplicados como inconsistencia.
- [ ] Preferir servidor cuando responde y usar caché del mismo negocio si falla/no hay red; devolver origen y fecha conocidos. Si no hay timestamp, indicarlo sin inventar frescura.
- [ ] Deduplicar consultas mientras se sigue el mismo QR y descartar respuestas de objetivos/cuentas anteriores. Producto desconocido permite búsqueda manual y no muestra una ficha previa.

Verificación: SKUs con prefijo común, otro negocio con mismo SKU, respuesta remota tardía, cambio de cuenta, caída de red, sin caché y precio actualizado. No consultar servidor en cada frame.
Resultado/evidencia: pendiente. Hash del commit: pendiente.

Avance QR-07/QR-08: el flujo QR ya consulta el SKU exacto dentro del negocio activo, descarta coincidencias parciales, informa red/caché y muestra un panel DAJHO compacto sobre la cámara. Falta validar caché real, estados de cuenta y pruebas visuales en dispositivo.

### QR-08. Construir los paneles aumentados con el diseño DAJHO

- [ ] Implementado, verificado y registrado en Git.
- Dependencias: QR-03, QR-07.
- Archivos probables: `fragment_product_qr.xml`, `view_product_qr_overlay.xml`, `app/src/main/java/com/example/dajho/ProductQrFragment.kt`, `app/src/main/java/com/example/dajho/ProductQrOverlayView.kt`, `recursos y prueba de tema`.
- Commit previsto: `feat: mostrar fichas aumentadas de producto con el diseno DAJHO`.

Criterios:
- [ ] Paneles compactos de identidad/descripción, variante y precio/stock, conectados visualmente al QR; el producto real sigue visible en cámara.
- [ ] Reutilizar spatial_styles.xml, colores día/noche, iconos y espaciado de DAJHO. Adaptar posición/tamaño al visor sin copiar el configurador de la imagen ni tapar el QR.
- [ ] Descripción larga se resume con acceso a detalle; indicar stock/precio de caché y usar Sin dato en vez de cero cuando falten. Coste/utilidad no visibles.

Verificación: Pruebas claro/oscuro, texto grande, descripción larga o ausente, QR junto a bordes, paisaje/retrato y objetivos pequeños. Validación visual física con fichas ligadas al marcador, sin modal que sustituya la cámara.
Resultado/evidencia: pendiente. Hash del commit: pendiente.

### QR-09. Integrar la consulta por producto en la navegación

- [ ] Implementado, verificado y registrado en Git.
- Dependencias: QR-08.
- Archivos probables: `app/src/main/java/com/example/dajho/GestionNegocioBottomSheet.kt`, `app/src/main/java/com/example/dajho/HomeActivity.kt`, `app/src/main/java/com/example/dajho/InventarioFragment.kt`, `recursos de navegación`, `pruebas de acceso`.
- Commit previsto: `feat: integrar la consulta QR aumentada en inventario`.

Criterios:
- [ ] Acceso claro Consulta de producto con QR desde Gestión/Inventario para propietario y vendedor con membresía activa.
- [ ] Volver conserva el contexto del negocio y libera cámara; salir, bloquear o cambiar cuenta no mantiene datos ni overlays anteriores.
- [ ] El flujo principal de RA pasa a productos; conservar mapas, registros y gestión de estanterías. No borrar la implementación anterior ni sus datos en este cambio; documentar su estado.

Verificación: Navegación desde ambos accesos, roles, proceso recreado, cambio de negocio y bloqueo por inactividad; comprobar que las ventas y mapas siguen accesibles.
Resultado/evidencia: pendiente. Hash del commit: pendiente.

### QR-10. Validar la experiencia completa y documentar la demostración

- [ ] Implementado, verificado y registrado en Git.
- Dependencias: QR-09.
- Archivos probables: `app/src/test/ (contrato/estados)`, `app/src/androidTest/ (temas/cámara/repositorio)`, `tasks/ra_productos_qr.md`, `tasks/todo.md`, `guía de demostración`.
- Commit previsto: `test: validar la consulta aumentada de productos por QR`.

Criterios:
- [ ] Ejecutar unitarias, build debug, APK instrumentado, lint y pruebas de aislamiento; conservar resultados y hashes por tarea.
- [ ] Demostrar QR impreso → variante correcta → descripción real sobre cámara → movimiento → pérdida/reentrada de seguimiento, con y sin internet.
- [ ] Registrar dispositivos, tamaños/distancias de QR, fallos y límites. Validar con la rúbrica de la Ing. Patricia; no presentar consulta 2D como pose/anclaje espacial 3D ni dar por probado hardware sin ensayo.

Verificación: Comandos Gradle del repositorio, pruebas físicas en un equipo principal y otro tamaño/rotación disponible. Una prueba pendiente de dispositivo queda abierta.
Resultado/evidencia: pendiente. Hash del commit: pendiente.

### Checkpoints QR

- [ ] A: QR-01 a QR-03 — lectura y seguimiento físico, sin fichas fijas que simulen RA.
- [ ] B: QR-04 a QR-07 — descripción, etiqueta, consulta exacta y aislamiento.
- [ ] C: QR-08 a QR-10 — diseño DAJHO, navegación y demostración completa.

## Plan original de brechas — se conserva pendiente

## 01. Fijar la especificación funcional

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P0. Requisitos: RF-29/34, RN-06/11.
- Dependencias: Ninguna.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `tasks/plan.md`, `tasks/todo.md`, `docs/especificacion_dajho.md`.
- Commit previsto: `docs: alinear la especificacion funcional de DAJHO`.

Criterios de aceptación:
- [ ] Versionar una copia revisada de la especificación, sin imponer PWA ni stack.
- [ ] Mantener descuentos sin motivo y talonario físico; conservar motivos de anulación y ajustes.
- [ ] Registrar trazabilidad de RF, RN y RNF sin declarar cumplimiento remoto no probado.

Verificación: Revisión documental contra el original y las decisiones del usuario. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 02. Verificar el contrato real del backend

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P0. Requisitos: RF-23/24/60/62–71.
- Dependencias: 01.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/baseline/`, `supabase/tests/`, `docs/matriz_cumplimiento.md`.
- Commit previsto: `docs: documentar contratos y evidencia del backend`.

Criterios de aceptación:
- [ ] Inventariar en modo lectura RPC, tablas, constraints, triggers, RLS y tareas programadas del entorno disponible.
- [ ] Contrastar precios, planes, alta de negocio, auditoría y contrato de compras con el código local.
- [ ] Anotar diferencias y acceso faltante; no alterar ni ejecutar migraciones de limpieza existentes.

Verificación: Consultas de catálogo de solo lectura o entorno local reproducible; registrar qué no se pudo verificar. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 03. Corregir el envío de compras

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P0. Requisitos: RF-23/24.
- Dependencias: 02.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/SyncManager.kt`, `app/src/main/java/com/example/dajho/BusinessOperations.kt`, `app/src/test/java/com/example/dajho/PurchaseSyncTest.kt`.
- Commit previsto: `fix: sincronizar compras mediante la RPC idempotente`.

Criterios de aceptación:
- [ ] Enviar compra a operacion_idempotente con p_tipo=compra y los datos originales.
- [ ] Conservar pendiente ante fallo; eliminarlo solo tras confirmación del servidor.
- [ ] Reintentar la misma solicitud sin duplicar compra ni stock.

Verificación: Prueba del despacho con cliente simulado; compra real en entorno de prueba y reintento con el mismo UUID. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 04. Conservar fallos de sincronización

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P0. Requisitos: RF-61.
- Dependencias: 03.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/SyncManager.kt`, `app/src/main/java/com/example/dajho/DajhoDatabase.kt`, `app/src/test/java/com/example/dajho/SyncFailureTest.kt`.
- Commit previsto: `fix: conservar operaciones rechazadas para revision`.

Criterios de aceptación:
- [ ] Eliminar la captura silenciosa de errores de la rama genérica.
- [ ] Persistir estado, causa y último intento; distinguir conflicto revisable de error temporal usando códigos verificados.
- [ ] Una operación fallida no figura como sincronizada y no impide procesar indefinidamente otras independientes.

Verificación: Simular fallo de red, 400/409/422 y error SQL real del negocio; comprobar permanencia y estados. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 05. Separar pendientes por identidad

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P0. Requisitos: RNF-03, RF-59.
- Dependencias: 04.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/DajhoDatabase.kt`, `app/src/main/java/com/example/dajho/SyncManager.kt`, `app/src/main/java/com/example/dajho/SessionAccess.kt`.
- Commit previsto: `fix: aislar la cola de sincronizacion por usuario`.

Criterios de aceptación:
- [ ] Asociar operaciones nuevas a la identidad que las originó.
- [ ] No enviar pendientes de otra cuenta al iniciar sesión o cambiar de negocio.
- [ ] Definir migración conservadora para pendientes antiguos sin propietario identificable; no borrarlos.

Verificación: Prueba de cuentas A/B, cierre de sesión durante sincronización y cambio de negocio. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 06. Guardar ventas locales de forma atómica

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P0. Requisitos: RF-58/59, RNF-05.
- Dependencias: 05.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/DajhoDatabase.kt`, `app/src/main/java/com/example/dajho/CobroBottomSheet.kt`, `app/src/androidTest/java/com/example/dajho/LocalSaleTransactionTest.kt`.
- Commit previsto: `fix: persistir ventas offline en una transaccion`.

Criterios de aceptación:
- [ ] Guardar venta pendiente y efectos de stock, resumen y deuda en una transacción SQLite.
- [ ] Mantener UUID estable al reintentar una venta ya guardada.
- [ ] Si falla la persistencia, no descontar stock ni limpiar el carrito.

Verificación: Inyectar fallo entre escrituras y recreación del proceso; verificar todo o nada y reenvío único. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 07. Guardar abonos y gastos de forma atómica

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P0. Requisitos: RF-41/49/58/59.
- Dependencias: 06.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/DajhoDatabase.kt`, `app/src/main/java/com/example/dajho/DeudasDetalleBottomSheet.kt`, `app/src/main/java/com/example/dajho/BusinessOperations.kt`, `app/src/androidTest/java/com/example/dajho/LocalPaymentTransactionTest.kt`.
- Commit previsto: `fix: guardar abonos y gastos offline atomicamente`.

Criterios de aceptación:
- [ ] Agrupar cada abono o gasto con sus efectos locales y su pendiente.
- [ ] Comprobar resultado de inserción y conservar UUID por operación.
- [ ] No mostrar guardado si la transacción local falla.

Verificación: Fallos de escritura, reapertura y reintento de abono/gasto sin duplicación. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 08. Revisar conflictos desde la app

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P0. Requisitos: RF-61.
- Dependencias: 07.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/SyncManager.kt`, `app/src/main/java/com/example/dajho/DajhoDatabase.kt`, `app/src/main/java/com/example/dajho/SyncConflictsFragment.kt`, `app/src/main/java/com/example/dajho/GestionNegocioBottomSheet.kt`.
- Commit previsto: `feat: permitir revisar conflictos de sincronizacion`.

Criterios de aceptación:
- [ ] El propietario ve operación, motivo y efectos pendientes; el vendedor recibe estado comprensible.
- [ ] Ofrecer reintento y resolución explícita; una solicitud cambiada usa una identidad nueva y conserva relación con la original.
- [ ] Resolver efectos locales mediante reversión transaccional o recarga más reaplicación de pendientes; nunca compensar dos veces.

Verificación: Stock insuficiente y tope excedido con varias operaciones pendientes; probar resolución repetida. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 09. Reconciliar datos después de sincronizar

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P0. Requisitos: RF-59/60.
- Dependencias: 08.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/SyncManager.kt`, `app/src/main/java/com/example/dajho/CatalogRepository.kt`, `app/src/main/java/com/example/dajho/CustomerRepository.kt`, `app/src/main/java/com/example/dajho/HomeActivity.kt`.
- Commit previsto: `fix: reconciliar datos locales tras la sincronizacion`.

Criterios de aceptación:
- [ ] Actualizar stock, saldos y resumen tras confirmación remota.
- [ ] Una recarga no borra los efectos de otras operaciones todavía pendientes.
- [ ] Revisar reintentos persistentes y recuperación al reiniciar; no prometer sincronización con proceso cerrado sin mecanismo que la soporte.

Verificación: Venta y abono concurrentes con refresco de pantalla, reconexión y reinicio. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 10. Imponer precios del servidor

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P0. Requisitos: RF-26/28/30/31.
- Dependencias: 02, 09.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/migrations/`, `supabase/tests/`, `app/src/main/java/com/example/dajho/CobroBottomSheet.kt`.
- Commit previsto: `fix: calcular los precios de venta en el servidor`.

Criterios de aceptación:
- [ ] Tomar el precio de lista de la variante bloqueada; no aceptar un precio distinto enviado por el formulario.
- [ ] Si el catálogo cambia, pedir revisión del cobro con el nuevo total; no cobrar silenciosamente una cifra distinta.
- [ ] Mantener validaciones de pagos, descuento proporcional, mínimo por ítem, stock e idempotencia.

Verificación: Precio manipulado, precio cambiado offline, descuento al límite y dos ventas de la última unidad. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 11. Retirar el comprobante de venta generado

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P1. Requisitos: RF-34, RN-11.
- Dependencias: 01.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/DetalleVentaBottomSheet.kt`, `app/src/main/java/com/example/dajho/ReceiptFormatter.kt`, `app/src/main/java/com/example/dajho/ReceiptPrinter.kt`.
- Commit previsto: `fix: mostrar ventas sin generar comprobantes`.

Criterios de aceptación:
- [ ] Retirar el flujo que genera o imprime COMPROBANTE DE VENTA del comerciante.
- [ ] Conservar resumen en pantalla y exportaciones de reportes autorizadas, separadas del talonario.
- [ ] Mostrar subtotal, descuento y total histórico guardado; no reconstruir el total cobrado solo con los detalles.

Verificación: Venta con descuento: historial coincide con servidor y no ofrece emitir nota o comprobante. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 12. Eliminar el motivo del descuento

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P1. Requisitos: RF-29, RN-06 actualizado.
- Dependencias: 01, 02.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/CobroBottomSheet.kt`, `supabase/migrations/`, `supabase/tests/`.
- Commit previsto: `fix: retirar el motivo obligatorio del descuento`.

Criterios de aceptación:
- [ ] Dejar de enviar Regateo o solicitar motivo; conservar monto y autor del descuento.
- [ ] Mantener topes, mínimo por ítem y auditoría.
- [ ] Mantener compatibilidad con clientes anteriores y datos históricos; no borrar columnas o motivos históricos por defecto.

Verificación: Venta con y sin descuento, tope superado y payload de cliente anterior. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 13. Registrar la referencia del talonario

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P1. Requisitos: RF-35, RN-12.
- Dependencias: 10, 11.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/CobroBottomSheet.kt`, `app/src/main/res/layout/bottom_sheet_cobro.xml`, `supabase/migrations/`, `supabase/tests/`.
- Commit previsto: `feat: registrar la referencia de la nota del talonario`.

Criterios de aceptación:
- [ ] Campo referencial de establecimiento, punto y secuencial, conservado al recrear y operar offline.
- [ ] Validar formato y unicidad dentro del negocio en servidor cuando se informa.
- [ ] No generar numeración, documentos legales ni talonarios.

Verificación: Referencia válida, vacía, repetida en mismo negocio y reutilizada en otro. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 14. Advertir ventas superiores a 200 USD

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P1. Requisitos: RF-37, RN-26.
- Dependencias: 13.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/CobroBottomSheet.kt`, `app/src/main/res/layout/bottom_sheet_cobro.xml`, `app/src/androidTest/java/com/example/dajho/BuyerIdentificationTest.kt`.
- Commit previsto: `feat: advertir la identificacion en ventas superiores a 200`.

Criterios de aceptación:
- [ ] Actualizar la advertencia con el total final después del descuento cuando supera 200.
- [ ] Permitir registrar identificación como indica el modelo y recordar anotarla en la nota física.
- [ ] No añadir bloqueo obligatorio no definido; por debajo del umbral guardar consumidor final sin identificación.

Verificación: Casos 199.99, 200.00 y 200.01; descuento cruza el umbral y recreación de pantalla. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 15. Completar pagos mixtos

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P1. Requisitos: RF-32/33, RN-07/13/14.
- Dependencias: 10, 12, 14.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/CobroBottomSheet.kt`, `app/src/main/java/com/example/dajho/SalePaymentEditor.kt`, `app/src/main/res/layout/bottom_sheet_cobro.xml`, `supabase/tests/`.
- Commit previsto: `feat: completar el cobro con pagos mixtos`.

Criterios de aceptación:
- [ ] Permitir varios pagos con monto individual y referencia por transferencia/QR.
- [ ] La suma exacta coincide con total; fiado exige cliente y modalidad coherente.
- [ ] Mostrar tope del vendedor y recalcular cobro sin perder los datos al recrear pantalla.

Verificación: Efectivo+transferencia, QR+fiado, faltante/exceso, referencia vacía y descuento fuera de tope. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 16. Confirmar estado de caja

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P1. Requisitos: RF-44–48.
- Dependencias: 09.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/ManagementFragment.kt`, `app/src/main/java/com/example/dajho/DajhoDatabase.kt`, `supabase/tests/`.
- Commit previsto: `fix: mantener consistente el estado de caja`.

Criterios de aceptación:
- [ ] No marcar apertura/cierre como confirmado antes de la respuesta remota; mostrar pendiente si se admite offline.
- [ ] Mostrar saldo esperado, contado y diferencia.
- [ ] Definir y probar orden entre ventas pendientes y cierre; no crear movimientos en caja cerrada.

Verificación: Apertura rechazada, cierre con diferencia y venta offline seguida de cierre. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 17. Completar registro de negocio

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P1. Requisitos: RF-01/04.
- Dependencias: 02.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/RegisterActivity.kt`, `app/src/main/res/layout/activity_register.xml`, `supabase/migrations/`, `supabase/tests/`.
- Commit previsto: `feat: completar los datos del registro del negocio`.

Criterios de aceptación:
- [ ] Solicitar y guardar dirección sin romper confirmación de correo.
- [ ] Verificar el alta real desde Auth y evitar negocios duplicados por reintento.
- [ ] Los cambios de registro existentes del usuario se revisan e integran sin sobrescribirlos.

Verificación: Registro completo, confirmación y reintento de alta. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 18. Completar edición de variantes y búsqueda

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P2. Requisitos: RF-08/09/31.
- Dependencias: 10.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/EditarProductoBottomSheet.kt`, `app/src/main/java/com/example/dajho/InventarioFragment.kt`, `app/src/main/java/com/example/dajho/DajhoDatabase.kt`, `supabase/migrations/`.
- Commit previsto: `feat: completar minimos y busqueda del catalogo`.

Criterios de aceptación:
- [ ] Editar precio mínimo y stock mínimo después de crear la variante.
- [ ] Buscar por marca en servidor y caché local, además de nombre/SKU/código.
- [ ] Conservar control de concurrencia y permisos de propietario.

Verificación: Editar mínimos y buscar marca con y sin conexión. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 19. Desactivar categorías y sugerir temporadas

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P2. Requisitos: RF-11/12.
- Dependencias: 02.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/ManagementFragment.kt`, `supabase/migrations/`, `supabase/tests/`.
- Commit previsto: `feat: completar categorias y temporadas`.

Criterios de aceptación:
- [ ] Desactivar categoría sin borrar productos ni referencias históricas.
- [ ] Ofrecer plantillas editables de temporadas y fechas válidas.
- [ ] Conservar la libertad del propietario para crear temporadas propias.

Verificación: Desactivación con productos asociados y creación desde plantilla. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 20. Registrar ajustes guiados

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P2. Requisitos: RF-19/20.
- Dependencias: 08, 18.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/AjusteInventarioBottomSheet.kt`, `app/src/main/java/com/example/dajho/InventarioFragment.kt`, `supabase/migrations/`, `supabase/tests/`.
- Commit previsto: `feat: registrar ajustes guiados de inventario`.

Criterios de aceptación:
- [ ] Propietario registra daño, robo o conteo con motivo y cantidad.
- [ ] Servidor registra stock anterior/nuevo, autor y fecha sin permitir negativos.
- [ ] Un stock cambiado por otro dispositivo produce conflicto revisable.

Verificación: Ajustes válidos, stock insuficiente, vendedor sin permiso y concurrencia. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 21. Contar inventario por categoría

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P2. Requisitos: RF-21.
- Dependencias: 20.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/ConteoInventarioFragment.kt`, `app/src/main/java/com/example/dajho/DajhoDatabase.kt`, `supabase/migrations/`, `supabase/tests/`.
- Commit previsto: `feat: realizar conteos fisicos por categoria`.

Criterios de aceptación:
- [ ] Guardar borrador de conteo por categoría y mostrar diferencias antes de confirmar.
- [ ] Aplicar diferencias con control de versión de stock y trazabilidad.
- [ ] Reabrir borrador sin perder avance ni aplicar dos veces.

Verificación: Conteo parcial, recreación, confirmación duplicada y venta concurrente. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 22. Avisar vencimientos de fiados

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P2. Requisitos: RF-43.
- Dependencias: 09.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/DeudaDetalleAdapter.kt`, `app/src/main/java/com/example/dajho/DeudasFragment.kt`, `app/src/main/java/com/example/dajho/HomeFragment.kt`.
- Commit previsto: `feat: mostrar alertas de vencimiento de fiados`.

Criterios de aceptación:
- [ ] Mostrar vencidos y próximos a vencer usando fecha de Guayaquil.
- [ ] Diferenciar sin fecha límite de fecha fija.
- [ ] Documentar ventana de proximidad como decisión configurable, sin inventar cuotas.

Verificación: Ayer, hoy, fecha futura, sin fecha y modo offline. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 23. Registrar fecha de gasto

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P2. Requisitos: RF-49.
- Dependencias: 07.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/GastoBottomSheet.kt`, `app/src/main/java/com/example/dajho/BusinessOperations.kt`, `supabase/migrations/`, `supabase/tests/`.
- Commit previsto: `feat: conservar la fecha seleccionada del gasto`.

Criterios de aceptación:
- [ ] Permitir seleccionar fecha y conservarla en la cola.
- [ ] Separar fecha del gasto y momento del registro para no alterar caja histórica cerrada.
- [ ] Revisar coherencia entre resumen del día, balance y movimientos.

Verificación: Gasto de hoy y fecha anterior, reconexión y caja cerrada. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 24. Escanear códigos con cámara

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P2. Requisitos: RF-15/16, RNF-15.
- Dependencias: 18.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/BarcodeScannerActivity.kt`, `app/src/main/java/com/example/dajho/VentaFragment.kt`, `app/src/main/java/com/example/dajho/InventarioFragment.kt`, `app/src/main/AndroidManifest.xml`, `app/build.gradle.kts`.
- Commit previsto: `feat: escanear productos con la camara`.

Criterios de aceptación:
- [ ] Leer SKU con permiso de cámara y ciclo de vida correcto; no duplicar lectura.
- [ ] Mostrar variante y precio vigente o advertir dato local offline.
- [ ] Código desconocido muestra aviso y acceso a búsqueda manual.

Verificación: Dispositivo real: permitir/denegar cámara, rotar, escanear conocido/desconocido y offline. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 25. Generar etiquetas por variante

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P2. Requisitos: RF-13/14.
- Dependencias: 24.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/VariantLabelGenerator.kt`, `app/src/main/java/com/example/dajho/LabelPdfExporter.kt`, `app/src/main/java/com/example/dajho/InventarioFragment.kt`.
- Commit previsto: `feat: generar hojas PDF de etiquetas de variantes`.

Criterios de aceptación:
- [ ] Generar Code 128 o QR cuyo contenido sea únicamente el SKU.
- [ ] Seleccionar variantes/cantidades y formato adhesivo; generar PDF multipágina a escala definida.
- [ ] No confundir etiquetas de inventario con comprobantes o notas.

Verificación: Imprimir al 100 % y leer etiquetas con escáner; validar márgenes y varias páginas. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 26. Previsualizar importación de productos

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P2. Requisitos: RF-10.
- Dependencias: 18, 19.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/ProductImportParser.kt`, `app/src/main/java/com/example/dajho/ProductImportPreviewFragment.kt`, `app/src/main/java/com/example/dajho/InventarioFragment.kt`, `app/src/test/java/com/example/dajho/ProductImportParserTest.kt`.
- Commit previsto: `feat: previsualizar la importacion de productos`.

Criterios de aceptación:
- [ ] Leer hoja .xlsx mediante selector del sistema; CSV puede añadirse como formato complementario.
- [ ] Mostrar filas válidas/errores sin escribir inventario antes de confirmar.
- [ ] Validar SKU, variantes, importes y referencias, con límites de archivo explícitos.

Verificación: Archivos válidos, corruptos, duplicados, decimales inválidos y archivo grande acotado. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 27. Confirmar importación idempotente

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P2. Requisitos: RF-10, RN-18.
- Dependencias: 26, 09.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/ProductImportPreviewFragment.kt`, `supabase/migrations/`, `supabase/tests/`.
- Commit previsto: `feat: importar lotes de productos sin duplicados`.

Criterios de aceptación:
- [ ] Crear lotes confirmados respetando rol y límites de plan.
- [ ] Conservar identidad de lote/filas para reintentar sin duplicados.
- [ ] Devolver resultado por fila y permitir resolver conflictos; no anunciar éxito total si hubo rechazos.

Verificación: Reintento de lote, límite Gratis y fallo parcial con recuperación. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 28. Reportar ventas y productos más vendidos

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P3. Requisitos: RF-51/52.
- Dependencias: 10, 02.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/migrations/`, `supabase/tests/`, `app/src/main/java/com/example/dajho/SalesReportsFragment.kt`.
- Commit previsto: `feat: consultar reportes Pro de ventas`.

Criterios de aceptación:
- [ ] Filtrar fechas inclusivas de Guayaquil, método y vendedor.
- [ ] Mostrar ranking por cantidad e ingreso con anulaciones excluidas.
- [ ] Aplicar acceso de propietario y Pro en servidor, conservando resumen diario Gratis.

Verificación: Fixtures con pagos mixtos, devoluciones/anulaciones, bordes de fecha y acceso Gratis/vendedor. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 29. Reportar utilidad y descuentos

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P3. Requisitos: RF-53/55.
- Dependencias: 28.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/migrations/`, `supabase/tests/`, `app/src/main/java/com/example/dajho/ProfitReportsFragment.kt`.
- Commit previsto: `feat: reportar utilidad y descuentos por vendedor`.

Criterios de aceptación:
- [ ] Usar costo y precio históricos por detalle.
- [ ] Descontar la rebaja una sola vez; mostrar desglose por vendedor.
- [ ] Proteger utilidad y datos de costo según rol y plan en servidor.

Verificación: Venta con descuento y cambio posterior de costo; vendedor y Gratis denegados. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 30. Reportar cartera y temporadas

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P3. Requisitos: RF-54/56.
- Dependencias: 22, 28.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/migrations/`, `supabase/tests/`, `app/src/main/java/com/example/dajho/PortfolioReportsFragment.kt`.
- Commit previsto: `feat: reportar cartera y ventas por temporada`.

Criterios de aceptación:
- [ ] Cartera con saldo, modalidad y vencimiento por fecha de corte definida.
- [ ] Ventas agrupadas por temporada con criterio histórico documentado.
- [ ] Proteger reportes Pro sin bloquear cobro operativo de fiados en Gratis.

Verificación: Fiado parcial/pagado/anulado y producto que cambia de temporada. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 31. Exportar reportes Pro

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P3. Requisitos: RF-57.
- Dependencias: 29, 30.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/ExcelReportExporter.kt`, `app/src/main/java/com/example/dajho/ReportPdfExporter.kt`, `app/src/main/java/com/example/dajho/SalesReportsFragment.kt`.
- Commit previsto: `feat: exportar reportes Pro a PDF y Excel`.

Criterios de aceptación:
- [ ] Exportar cada reporte Pro a PDF y .xlsx con filtros y totales coincidentes.
- [ ] Controlar permisos y plan, sin emitir comprobantes del comerciante.
- [ ] Soportar varias páginas y compartir por URI segura.

Verificación: Comparar pantalla, PDF y Excel con el mismo conjunto de datos; acceso Gratis denegado. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 32. Completar auditoría operativa y sesiones

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P3. Requisitos: RF-04/62–64/87.
- Dependencias: 02, 12.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/migrations/`, `supabase/tests/`, `app/src/main/java/com/example/dajho/AuditLogFragment.kt`, `app/src/main/java/com/example/dajho/SessionAccess.kt`.
- Commit previsto: `feat: completar la bitacora de auditoria`.

Criterios de aceptación:
- [ ] Verificar/cubrir triggers de precios, mínimos, stock, saldos, topes, descuentos y acciones administrativas.
- [ ] Guardar autor, fecha y valores anterior/nuevo; impedir UPDATE/DELETE de bitácora para usuarios.
- [ ] Registrar entradas/salidas de sesión con semántica explícita para cierre offline, sin duplicar eventos.

Verificación: Pruebas por tabla y acceso de otro negocio; intento de modificar bitácora y cierre offline. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 33. Completar controles de administración

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P3. Requisitos: RF-78/79/83/84.
- Dependencias: 02, 32.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `app/src/main/java/com/example/dajho/AdminFragment.kt`, `app/src/main/java/com/example/dajho/HomeActivity.kt`, `app/src/main/java/com/example/dajho/AdminLoginActivity.kt`, `supabase/migrations/`, `supabase/tests/`.
- Commit previsto: `feat: completar el acceso y panel administrativo`.

Criterios de aceptación:
- [ ] Acceso administrativo separado con MFA impuesto por servidor.
- [ ] Configurar planes y mostrar negocio/plan/registro más métricas de pagos recibidos y facturas, no solo pendientes.
- [ ] Mantener aislamiento y doble autorización de soporte; auditar cambios y conservar precios históricos.

Verificación: AAL1/AAL2, propietario/vendedor, soporte sin/con autorizaciones y cambio de precio. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 34. Completar prueba y límites de planes

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P4. Requisitos: RF-65–67/70/71, RN-18/22.
- Dependencias: 17, 32, 33.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/migrations/`, `supabase/tests/`, `app/src/main/java/com/example/dajho/ManagementFragment.kt`, `app/src/main/java/com/example/dajho/HomeFragment.kt`.
- Commit previsto: `feat: automatizar la prueba Pro y los limites de planes`.

Criterios de aceptación:
- [ ] Pro de prueba durante 15 días y transición automática a Gratis sin pago, con tiempo controlable en pruebas.
- [ ] Aplicar límites Gratis 1/50/50 y Pro 3/ilimitado/ilimitado en servidor sin borrar excedentes existentes.
- [ ] Verificar precio especificado y avisos de prueba/vencimiento; separar precio configurado e histórico cobrado.

Verificación: Reloj simulado antes/en/después del fin de prueba, pago vigente, degradación y límites concurrentes. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 35. Cobrar Pro por tarjeta recurrente

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P4. Requisitos: RF-68/69, RN-19.
- Dependencias: 34.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/functions/`, `supabase/migrations/`, `supabase/tests/`, `app/src/main/java/com/example/dajho/SubscriptionPaymentFragment.kt`.
- Commit previsto: `feat: integrar cobros recurrentes del plan Pro`.

Criterios de aceptación:
- [ ] Seleccionar proveedor y confirmar contrato antes de implementar; credenciales solo del servidor.
- [ ] Confirmar activación por webhook autenticado e idempotente, nunca por retorno de pantalla.
- [ ] Mantener transferencia/QR pendientes hasta validación; manejar renovación fallida y cancelación.

Verificación: Sandbox del proveedor: pago confirmado, duplicado, rechazado y webhook fuera de orden. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 36. Crear facturas SaaS pendientes

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P4. Requisitos: RF-72/74/76/77.
- Dependencias: 34, 35.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/migrations/`, `supabase/functions/`, `supabase/tests/`.
- Commit previsto: `feat: registrar facturas pendientes por cobros Pro`.

Criterios de aceptación:
- [ ] Cada cobro confirmado crea una obligación de facturar idempotente; la prueba gratuita no crea factura.
- [ ] Guardar identidad fiscal e importes históricos con IVA desglosado.
- [ ] Un fallo de facturación no borra el cobro ni permite generar dos facturas.

Verificación: Cobro repetido, identidad ausente, impuesto redondeado y periodo gratuito. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 37. Firmar y transmitir facturas SaaS

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P4. Requisitos: RF-73, RNF-17.
- Dependencias: 36.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/functions/`, `supabase/migrations/`, `supabase/tests/`.
- Commit previsto: `feat: emitir facturas electronicas de suscripciones`.

Criterios de aceptación:
- [ ] Implementar XML, firma y transmisión conforme a documentación oficial verificada del SRI.
- [ ] Usar certificado/secretos solo en servidor; guardar clave, número, estado y artefactos.
- [ ] Validar en ambiente de pruebas antes de habilitar emisión real; nunca facturar ventas del comerciante.

Verificación: Fixtures XML/firma y respuestas del ambiente de pruebas; duplicación y rechazo. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 38. Reintentar y entregar facturas

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P4. Requisitos: RF-74/75.
- Dependencias: 37.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/functions/`, `supabase/migrations/`, `supabase/tests/`, `app/src/main/java/com/example/dajho/AdminFragment.kt`.
- Commit previsto: `feat: reintentar y entregar facturas de suscripcion`.

Criterios de aceptación:
- [ ] Reintentos persistentes distinguen error temporal, rechazo y autorización pendiente.
- [ ] Notificar al administrador y permitir revisar sin perder el cobro.
- [ ] Enviar PDF/XML autorizados por correo y registrar entrega/reintento sin duplicar factura.

Verificación: SRI no disponible, rechazo, autorización tardía y correo fallido. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 39. Aplicar retención y respaldos

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P4. Requisitos: RF-88/89, RNF-11/12.
- Dependencias: 32, 38.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `supabase/migrations/`, `supabase/tests/`, `docs/retencion_y_respaldos.md`.
- Commit previsto: `feat: aplicar conservacion y archivo de datos`.

Criterios de aceptación:
- [ ] Inventariar datos operativos/tributarios y confirmar plazos legales antes de habilitar eliminación.
- [ ] Probar archivo bloqueado y eliminación de datos operativos tras 12 meses en entorno aislado, con modo de simulación.
- [ ] Configurar/verificar respaldo diario, restauración y tratamiento de copias según política confirmada.

Verificación: Fechas controladas, restauración real de prueba y comprobación de que ningún registro protegido se elimina. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## 40. Cerrar la matriz de cumplimiento

- [ ] Implementado, verificado y registrado en Git.
- Prioridad: P5. Requisitos: RF-01–89, RN-01–26, RNF-01–17.
- Dependencias: 16, 19, 21, 23, 25, 27, 31, 33, 38, 39.
- Alcance: medio; dividir si supera 5 archivos o una sola capacidad.
- Archivos probables: `docs/matriz_cumplimiento.md`, `tasks/todo.md`, `app/src/androidTest/`, `supabase/tests/`.
- Commit previsto: `test: verificar el cumplimiento integral de DAJHO`.

Criterios de aceptación:
- [ ] Vincular cada requisito con implementación, prueba y evidencia; dejar pendientes explícitos.
- [ ] Ejecutar pruebas de aislamiento, soporte, suspensión, concurrencia e idempotencia entre app y backend.
- [ ] Medir rendimiento, accesibilidad/usabilidad, SUS, costo y disponibilidad; no certificar RNF solo con unitarias.

Verificación: Suite final, dispositivo real, backend de prueba y evidencia del piloto; actualizar estados y hashes de commits. Aplicar además los controles comunes de plan.md que correspondan.
Resultado: pendiente. Commit real: pendiente.

## Checkpoints

- [ ] A — Compras y sincronización: tareas 03–09; probar fallo real del servidor, reinicio, cuenta distinta y stock/saldo reconciliados.
- [ ] B — Venta y caja: tareas 10–17; comprobar pagos, talonario, descuento, precio servidor y caja.
- [ ] C — Inventario: tareas 18–27; comprobar conteo concurrente, escaneo, impresión y lote reintentado.
- [ ] D — Reportes y control: tareas 28–34; verificar sumas, restricciones por rol/plan, MFA y auditoría.
- [ ] E — Suscripciones y cierre: tareas 35–40; verificar cobro/factura, reintento, restauración y evidencia por requisito.

## Registro de ejecución

- Plan creado; aún no se han implementado estas tareas.
- Las pruebas unitarias pasaron durante el análisis previo. No prueban las brechas de extremo a extremo.
- Completar aquí fecha, tarea, comandos/pruebas, resultado, revisión y hash de cada commit al ejecutar.
