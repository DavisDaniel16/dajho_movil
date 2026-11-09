# Mapas y realidad aumentada de DAJHO

Prioridad aprobada por el usuario. Las brechas anteriores permanecen pendientes.

## Entregas y commits
- [ ] Mapa nativo de proveedores: seleccionar proveedor registrado, indicar ubicación en mapa, guardar dirección/coordenadas y abrir ruta externa.
  Commit: feat: ubicar proveedores en el mapa.
- [ ] Estanterías: crear ubicación interna, asignar variantes y preparar marcador imprimible.
  Commit: feat: organizar variantes por estanteria.
- [ ] Realidad aumentada: detectar imagen de marcador con ARCore, crear ancla y proyectar información de stock sobre la cámara; gestionar permiso y compatibilidad.
  Commit: feat: consultar estanterias con realidad aumentada.
- [ ] Verificar build, unitarias, aislamiento de persistencia y dispositivo; registrar límites y guía.
  Commit: test: verificar mapas y estanterias aumentadas.

## Alcance de la primera versión
Mapa integrado mediante MapLibre con datos OpenStreetMap, sin pedir ubicación personal. La ruta se abre en una aplicación externa. ARCore usa seguimiento de imágenes y anclas, no un lector QR con pantalla aparte. La aplicación comercial sigue funcionando en equipos sin ARCore.

Las ubicaciones de proveedores y asignaciones a estanterías se conservan en almacenamiento privado de este dispositivo, separadas por negocio. No se anuncian como sincronizadas entre dispositivos. El catálogo se consulta con el repositorio existente y se etiqueta su posible antigüedad offline.

## Verificación
Pruebas de coordenadas, enlaces de ruta, persistencia aislada por negocio y selección de variantes. Compilación y pruebas unitarias. Para demostrar RA: imprimir el marcador al tamaño indicado, mover la cámara y comprobar que el panel permanece vinculado a la estantería. Probar permiso denegado, dispositivo incompatible, pausa/reanudación y pérdida de seguimiento.

## Fuentes técnicas
- https://maplibre.org/maplibre-native/android/examples/getting-started/
- https://developers.google.com/ar/develop/java/augmented-images/guide
- https://developers.google.com/ar/develop/java/enable-arcore

## Evidencia de ejecución
Pendiente. No se han desplegado cambios de Supabase.
