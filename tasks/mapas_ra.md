# Mapas y realidad aumentada de DAJHO

> Aclaración posterior del usuario: la prioridad de RA es detectar el QR de un producto y mostrar su descripción e información vinculada al marcador. El nuevo trabajo se planifica en [ra_productos_qr.md](ra_productos_qr.md). Este documento conserva el historial de mapas y estanterías; no implica que ese flujo ya resuelva la nueva petición.

Prioridad aprobada por el usuario. Las 40 tareas de cierre de brechas anteriores permanecen pendientes.

## Entregas y commits
- [x] Código del mapa nativo de proveedores: seleccionar proveedor registrado, indicar ubicación, guardar dirección/coordenadas y abrir ruta externa.
  Commit: 1d200fe — feat: ubicar proveedores en el mapa.
- [x] Código de estanterías: crear ubicación interna, asignar variantes y preparar marcador imprimible.
  Commit: 4aca3e8 — feat: organizar variantes por estanteria.
- [x] Código de realidad aumentada: seguimiento de imagen ARCore, ancla y proyección sobre cámara; permiso y compatibilidad.
  Commit: 2aa54dd — feat: consultar estanterias con realidad aumentada.
- [x] Cámara y RA opcionales, sin restringir toda la app a equipos compatibles.
  Commit: b434a1b — chore: habilitar camara y realidad aumentada opcional.
- [x] Compilación de la app, APK instrumentado, pruebas unitarias y lint.
- [x] Ejecutar pruebas instrumentadas de temas y almacenamiento: 4 casos correctos en SM-S908E (Android 16).
- [ ] Completar validación visual interactiva en el teléfono desbloqueado.
- [ ] Validar reconocimiento y estabilidad del marcador impreso con cámara real antes de la demostración.

Las casillas de código indican implementación compilada, no certifican funcionamiento físico de RA. El dispositivo no estaba conectado durante la implementación.

## Alcance de la primera versión
Mapa nativo con MapLibre 13.7.1 y cartografía de OpenFreeMap/OpenStreetMap; requiere internet para cargar el mapa, sin clave de API propia ni permiso de ubicación del teléfono. La ruta se abre en una aplicación externa.

ARCore 1.57.0 reconoce la imagen de una estantería, crea un ancla asociada a su pose y proyecta allí un panel de inventario. El panel se oculta al perder seguimiento; no simula reconocimiento con un QR ni muestra una tarjeta fija tras escanear. AR es opcional: el resto de DAJHO y la consulta de estanterías siguen disponibles sin hardware compatible.

Ubicaciones de proveedores y asignaciones se guardan en almacenamiento privado de este dispositivo, separadas por negocio. No se sincronizan entre teléfonos y se pierden al borrar los datos de la app. El catálogo se consulta con el repositorio existente y la pantalla indica que el stock puede tener cambios pendientes. No se modifican cantidades al asignar estanterías.

Solo el propietario puede editar ubicaciones de proveedores o asignaciones. Propietario y vendedor pueden consultar estanterías. Cada pantalla resuelve la membresía activa antes de leer los datos del negocio.

## Cómo probar mapas
1. Registrar un proveedor desde Gestión > Proveedores si no existe.
2. Abrir Gestión > Mapa de proveedores como propietario.
3. Seleccionar proveedor, tocar su ubicación, completar dirección/referencia y pulsar Guardar punto.
4. Salir y volver: comprobar que el punto sigue guardado.
5. Pulsar Cómo llegar: verificar que la aplicación externa recibe las coordenadas del punto guardado.
6. Cambiar de negocio: no deben aparecer sus ubicaciones anteriores. Probar recreación y ausencia de internet.
7. Las atribuciones cartográficas del mapa deben permanecer visibles.

## Cómo preparar estanterías y demostrar RA
1. Actualizar el catálogo y abrir Gestión > Estanterías.
2. Como propietario, crear estantería y seleccionar las variantes que contiene.
3. Abrir Ver marcador > Imprimir PDF. Usar A4 al 100 %, sin ajustar a página.
4. Medir la imagen: debe ocupar 15 × 15 cm; colocarla plana y bien iluminada en la estantería.
5. En un teléfono compatible, abrir Ver en realidad aumentada > Activar cámara.
6. Aceptar el permiso y, si se solicita, instalar o actualizar Servicios de Google Play para RA.
7. Enfocar el marcador completo y mover lentamente la cámara. Comprobar que el panel se vincula a su posición.
8. Tapar o sacar el marcador del encuadre: el panel debe ocultarse. Volver a enfocar: debe reaparecer.
9. Probar pausa/reanudación, rotación, permiso denegado y retorno a Estanterías.
10. En un equipo incompatible debe mostrarse una explicación; la consulta convencional debe continuar disponible.

El patrón del marcador es determinista por estantería y no cambia al editar su nombre o variantes. El reconocimiento/calidad de impresión y la estabilidad espacial requieren comprobación física: si la cámara no obtiene seguimiento completo no se debe dar esta prueba por superada. El panel muestra hasta seis variantes; el listado completo está en Estanterías.

## Verificación realizada
- testDebugUnitTest: exitoso. Incluye coordenadas inválidas/no finitas, URL de ruta, asignaciones inválidas y proyección de objetivos detrás/fuera de cámara.
- assembleDebug: exitoso.
- assembleDebugAndroidTest: exitoso; compila pruebas de persistencia y aislamiento por negocio.
- lintDebug: exitoso, con recomendaciones de estilo y recursos de texto. No se deshabilitaron detectores para estas funciones.
- Verificación inicial: no había dispositivo conectado. En la revisión de diseño se conectó un SM-S908E (Android 16): SpatialThemeTest (claro/oscuro), ProviderLocationStoreTest y ShelfStoreTest terminaron correctamente, 4 casos en total.
- La revisión por studio_ui_state encontró el teléfono bloqueado. Las pruebas instrumentadas no sustituyen la inspección visual de la app desbloqueada ni validan el seguimiento físico del marcador.
- No se han desplegado cambios ni migraciones de Supabase.
- Los cambios de recuperación de contraseña que ya existían se mantuvieron fuera de los commits de esta función.

Para ejecutar las pruebas de almacenamiento al conectar un dispositivo:
`.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.dajho.ProviderLocationStoreTest,com.example.dajho.ShelfStoreTest`

## Revisión de diseño DAJHO
Las pantallas de mapas, estanterías y RA utilizan layouts XML con estilos compartidos que reutilizan la paleta día/noche existente, ThemeOverlay.Dajho.Sale, colores de botones habilitados/deshabilitados, tarjetas de 16 dp, campos delineados y espaciado de 16 dp. Se reutilizan los iconos de inventario, proveedores, edición e impresión y se incorporan iconos de cámara y ubicación del mismo tipo vectorial. Las acciones de edición y eliminación se agrupan en Opciones para conservar jerarquía. El panel de RA adapta fondo, borde y texto al tema. Las pruebas comprueban inflación, fondos, texto y tintes reales en claro y oscuro.

## Fuentes técnicas
- https://maplibre.org/maplibre-native/android/examples/getting-started/
- https://openfreemap.org/quick_start/
- https://developers.google.com/ar/develop/java/augmented-images/guide
- https://developers.google.com/ar/develop/java/enable-arcore

## Pendientes para cerrar la validación académica
Confirmar resultados físicos de impresión, seguimiento y rutas con la Ing. Patricia. Si su rúbrica exige otro comportamiento (por ejemplo modelos 3D o navegación interior), debe especificarse como ampliación: el alcance implementado es inventario anclado a imágenes y mapa de proveedores.
