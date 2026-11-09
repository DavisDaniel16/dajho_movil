# Plan de implementación: consulta aumentada de productos por QR

Fecha: 2026-11-09. Estado: plan preparado; código de esta propuesta aún no implementado.
Prioridad actual del usuario. Seguimiento de ejecución: [todo.md](todo.md), tareas QR-01 a QR-10.

## Resultado esperado

El comerciante abre la cámara, enfoca el QR de una prenda o calzado y ve su información en paneles vinculados a la ubicación del QR. El fondo sigue siendo la imagen real de la cámara. Los paneles se mueven con el marcador y se ocultan al perderlo.

La referencia visual aportada sirve como inspiración de composición: producto central y pequeñas fichas conectadas. La UI conservará los componentes y colores de DAJHO. No se copiará el configurador de trajes.

## Decisiones de producto

- QR por variante, con solo el SKU. Talla y color identifican la variante; la descripción pertenece al producto.
- Fichas: nombre, descripción, marca, talla, color, precio de venta y stock. Campos no disponibles se identifican como ausentes.
- La descripción será texto escrito por el propietario. No se deducen materiales, calidad o características desde la cámara.
- La cámara identifica el QR: no reconoce automáticamente la forma de la prenda y no cuenta unidades físicas.
- Experiencia de RA informativa con registro visual 2D al marcador. El primer alcance no incluye modelos 3D, oclusión, probador virtual ni anclas persistentes en el espacio.
- Cada consulta pertenece al negocio activo. Un SKU no concede acceso a otro negocio.
- Ninguna lectura modifica precio, stock, carrito o ventas.
- Preservar el mapa de proveedores y los datos de estanterías; el caso de uso prioritario pasa de estanterías a productos.
- Las 40 tareas originales de brechas siguen pendientes; no se consideran resueltas por este cambio.

## Base revisada y brechas para esta función

| Base actual | Cambio requerido |
|---|---|
| ShelfArFragment/Renderer reconocen una imagen de estantería registrada en ARCore. | Entrada por QR de producto y seguimiento continuo de sus coordenadas. |
| VarianteDto incluye SKU, talla, color, precios y stock. ProductoSimpleDto no incluye descripción. | Verificar esquema real, añadir descripción opcional y devolverla en catálogo. |
| CatalogRepository.load usa búsqueda general y caché local. | Resolver coincidencia exacta y exponer origen/fecha del dato; evitar consultas por frame. |
| Ya existen spatial_styles.xml y colores adaptativos DAJHO. | Reutilizarlos en las fichas; no introducir una UI genérica nueva. |
| Etiquetas actuales de estantería contienen una imagen distinta de un QR. | Generar una etiqueta de variante cuyo contenido sea el SKU. |

## Estrategia técnica propuesta

1. CameraX con CameraController y PreviewView para la cámara.
2. ML Kit Barcode Scanning, modelo incluido y formato QR, integrado mediante MlKitAnalyzer.
3. Obtener esquinas/centro en coordenadas de PreviewView (COORDINATE_SYSTEM_VIEW_REFERENCED). Usar las transformaciones oficiales y comprobar los resultados en dispositivo.
4. Dibujar indicador y conexión al QR con un overlay propio; colocar fichas legibles alrededor, con suavizado acotado y retirada ante pérdida de seguimiento.
5. Mantener separados controlador de cámara, estado de detección, repositorio del producto y presentación.

No se reutilizará AugmentedImageDatabase para reconocer QR como si fuera una fotografía: la guía de ARCore desaconseja códigos QR como imágenes de referencia por su comportamiento de detección/seguimiento. CameraX y ARCore no abrirán la cámara a la vez.

La elección se valida primero con una prueba física de seguimiento (QR-02/03). Si la rúbrica académica exige pose tridimensional, contenido 3D o persistencia espacial fuera del encuadre, habrá que ampliar este plan con estimación de pose/anclaje; una caja de detección en pantalla no demuestra esas capacidades.

## Flujo de pantalla

1. Entrada: Consulta de producto con QR.
2. Solicitud de cámara solo al activarla; explicación y recuperación si se deniega.
3. Retículo y mensaje Enfoca el QR del producto.
4. Detección estable: seleccionar objetivo y resolver el SKU una vez.
5. Cámara abierta con fichas compactas conectadas a ese QR:
   - Identidad: nombre, marca y descripción.
   - Variante: talla y color.
   - Comercio: precio de venta y stock, con aviso si procede de caché.
6. Al perder el marcador, retirar fichas y volver a buscar; no conservar información sobre una posición falsa.
7. QR desconocido: aviso y búsqueda manual; QR de otro tipo: contenido no compatible. No abrir URLs automáticamente.
8. Volver libera la cámara y conserva navegación/negocio.

Los tiempos de estabilización, tolerancia a pérdida y suavizado serán explícitos y medidos en QR-03. No se congelará una ficha fija fingiendo seguimiento.

## Orden de implementación y commits

| Tarea | Entrega | Depende de | Commit |
|---|---|---|---|
| QR-01 | Definir el contrato y los estados de consulta | Ninguna | `feat: definir la consulta aumentada de productos por SKU` |
| QR-02 | Preparar cámara y lectura QR continua | QR-01 | `feat: detectar codigos QR con CameraX y ML Kit` |
| QR-03 | Demostrar seguimiento visual del QR antes de ampliar | QR-02 | `feat: vincular la informacion visual a la posicion del QR` |
| QR-04 | Habilitar descripción del producto en el backend | QR-03 | `feat: incorporar descripcion comercial al producto` |
| QR-05 | Capturar y conservar descripciones desde Android | QR-04 | `feat: editar la descripcion de productos en DAJHO` |
| QR-06 | Generar la etiqueta QR de una variante | QR-01 | `feat: generar etiquetas QR con el SKU de la variante` |
| QR-07 | Resolver el producto exacto y el origen de los datos | QR-05, QR-06 | `feat: consultar variantes por QR dentro del negocio activo` |
| QR-08 | Construir los paneles aumentados con el diseño DAJHO | QR-03, QR-07 | `feat: mostrar fichas aumentadas de producto con el diseno DAJHO` |
| QR-09 | Integrar la consulta por producto en la navegación | QR-08 | `feat: integrar la consulta QR aumentada en inventario` |
| QR-10 | Validar la experiencia completa y documentar la demostración | QR-09 | `test: validar la consulta aumentada de productos por QR` |

QR-06 puede realizarse después de QR-01, independientemente del trabajo de descripción. El resto sigue sus dependencias.

## Checkpoints

- A: QR-01 a QR-03. Lectura y seguimiento reales en teléfono. Primero resolver coordenadas, pérdidas y múltiples QR.
- B: QR-04 a QR-07. Descripción, etiqueta y resolución exacta por negocio, con compatibilidad y caché.
- C: QR-08 a QR-10. Diseño, navegación y demostración completa con evidencia.

No completar un checkpoint con pruebas simuladas si su criterio exige impresión/cámara real.

## Persistencia y compatibilidad

- Antes de escribir SQL, inspeccionar esquema, firmas RPC, políticas y migraciones desplegadas con acceso de solo lectura.
- Usar nueva migración aditiva y flujo Supabase del proyecto; no editar migraciones aplicadas ni ejecutar las de limpieza históricas.
- Descripción opcional para no romper productos existentes. Revisar alta, edición, carga de catálogo y payloads offline, no solo el DTO.
- Mantener escritura del propietario y lectura del miembro autorizado. El QR nunca determina el negocio.
- No borrar datos, historial, marcadores ni funciones de estanterías durante la implementación. Su retirada, si se decide, será una tarea separada.
- Los precios se consultan en el catálogo/servidor, nunca se aceptan del QR. Este flujo no sustituye el arreglo pendiente de precios en ventas.

## Pruebas y evidencia

| Área | Casos mínimos |
|---|---|
| QR | Contenido vacío/ajeno, SKU válido, SKU largo admitido, impresión legible y cambios de precio sin reimprimir. |
| Negocio | Mismo SKU en dos negocios, acceso ajeno denegado, usuario desactivado y cambio de cuenta. |
| Cámara | Permiso denegado/permanente, pausa/reanudación, bloqueo de sesión, sin cámara y linterna no disponible. |
| Registro visual | Movimiento lateral, inclinación, rotaciones, bordes, dos QR, marcador tapado y reaparición. |
| Datos | Descripción ausente/larga, caché, sin red, sin caché, respuesta tardía y datos actualizados. |
| Diseño | Claro/oscuro, texto grande, fichas legibles, controles de al menos 48 dp y retorno accesible. |
| Efectos | Ningún cambio de stock, precio, deuda ni venta al escanear. |

Verificación Android: `.\\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug`.
Pruebas instrumentadas enfocadas con dispositivo conectado y desbloqueado para revisión visual. Validaciones SQL en entorno de pruebas y transacciones con rollback. No ejecutar pruebas destructivas en producción.

## Disciplina de Git

- Commit de planificación: `docs: planificar la consulta aumentada de productos por QR`.
- Cada tarea termina con pruebas, revisión de diff y un commit enfocado; registrar hash y limitaciones en todo.md.
- Si una tarea crece más de una capacidad o unos cinco archivos, dividirla en subpasos con commits propios.
- No mezclar los cambios previos de autenticación/recuperación de contraseña con esta función. No usar git add . ni hacer push/merge/despliegue como parte de la planificación.
- Mantener reversibles la navegación y las adiciones de esquema; no borrar históricos para deshacer una función.

## Riesgos y condiciones pendientes

| Riesgo | Tratamiento |
|---|---|
| QR leído, pero panel desalineado o fijo | Prueba técnica de registro antes de backend y acabado. Validar transformaciones, no solo el texto detectado. |
| QR pequeño, reflejos o movimiento | Medir impresión, distancias y luz; feedback de enfoque y linterna cuando proceda. |
| Consulta asíncrona muestra otro producto | Estado por negocio/SKU/objetivo; cancelar o ignorar respuesta antigua. |
| Datos locales presentados como actuales | Resultado con origen y fecha reales; aviso de caché o fecha desconocida. |
| Descripción no existe en servidor | Verificar primero; añadir campo opcional y contratos de lectura/escritura completos. |
| No hay acceso al backend o al dispositivo | Mantener esa verificación pendiente; no inventar resultados ni cerrar la tarea. |
| Rúbrica exige RA espacial 3D | Confirmar el criterio antes de dar por cerrada la entrega; ampliación explícita si se exige pose/3D. |

## Fuentes verificadas

- [ML Kit Analyzer: integración y transformación a PreviewView](https://developer.android.com/media/camera/camerax/mlkitanalyzer).
- [CameraX: transformación de coordenadas](https://developer.android.com/media/camera/camerax/transform-output).
- [ML Kit: lectura QR en Android y modelo incluido](https://developers.google.com/ml-kit/vision/barcode-scanning/android).
- [ARCore: selección de imágenes de referencia y limitaciones de QR](https://developers.google.com/ar/develop/augmented-images?authuser=01).

Las versiones exactas de nuevas dependencias se verificarán y fijarán al implementar. Este turno solo cambia documentación.
