# Sistema visual DAJHO

Actualizado: 2026-11-13. Esta guía describe las reglas implementadas en Views/XML.
Complementa la fotografía histórica de la interfaz en DESIGN.md.

## Identidad y color

Conservar el azul de marca. Usar superficies neutras como base y reservar el color
saturado para acciones y selección. La proporción 60/30/10 orienta el equilibrio
visual; no es un requisito matemático ni obliga a usar tres colores saturados.

| Función | Recursos |
| --- | --- |
| Fondo y tarjetas | bg_app, card_bg |
| Texto principal y secundario | text_primary, text_secondary |
| Acción principal y contenido | sale_action_background, sale_action_foreground |
| Selección y acentos | sale_product_bg, sale_accent |
| Éxito, error, información y pendiente | feedback_*_bg, feedback_*_fg |
| Cabeceras oscuras | ui_header_bg, ui_header_text, ui_header_muted |
| Contornos de controles | ui_control_outline, ui_input_outline |
| Acción destructiva llena | ui_danger_action |

Las variantes día/noche se resuelven mediante recursos, incluyendo los colores
aplicados desde Kotlin. No reutilizar un color de texto como fondo de botón:
su valor en modo oscuro puede ser demasiado claro para texto blanco.
Los bordes decorativos suaves de tarjetas usan sale_outline; los controles de
entrada tienen un contorno más visible con estados de foco y deshabilitado.

Contrastes calculados sobre los valores declarados, sin transparencia:

| Pareja | Relación |
| --- | --- |
| Texto secundario sobre fondo claro | 4,51:1 |
| Texto secundario sobre tarjeta oscura | 5,71:1 |
| Éxito sobre su superficie clara | 6,49:1 |
| Error sobre su superficie clara | 6,80:1 |
| Pendiente sobre su superficie clara | 6,37:1 |
| Blanco sobre cabecera clara / oscura | 14,29:1 / 14,69:1 |

Estos cálculos no certifican la accesibilidad de todas las composiciones.
Evitar aplicar opacidad al texto secundario: su contraste debe verificarse
contra la superficie real.

## Componentes compartidos

ui_styles.xml define Theme.Dajho.Foundation y los estilos:
Widget.Dajho.Button.Primary, Secondary, Text, Input y Card.
Los temas claro y oscuro heredan de la misma base; los recursos cambian por modo.
Los overlays existentes de Venta, Espacial y Piloto se conservan.

ui_dimens.xml proporciona:
- Espaciado: 4, 8, 12, 16, 24 y 32 dp.
- Texto secundario: 14 sp; cuerpo: 16 sp; sección: 20 sp; título: 24 sp; importe: 28 sp.
- Radios: 12 dp en controles y 16 dp en tarjetas compartidas.
- Área táctil objetivo: al menos 48 dp; acciones principales de ancho completo: mínimo 56 dp.

Preferir altura automática con mínimo. No reducir el texto para hacerlo caber.
Las tarjetas de inventario, deudas y movimientos separan el importe del nombre,
permitiendo que los textos crezcan sin disputar la misma fila.
Los controles compactos de cantidad conservan su tamaño táctil mínimo.

## Jerarquía y estados

Una acción principal por contexto. Usar etiquetas en forma de oración:
Guardar cambios, Crear producto, Registrar abono.
Las acciones destructivas deben tener texto explícito, no depender solo del rojo.

Inventario, Deudas y Balance distinguen carga, lista vacía y fallo de carga.
Cuando la lista está vacía y falla la carga, se muestra explicación y Reintentar.
Si ya hay registros visibles, se conservan y el error se informa con AppFeedback.
Balance inicia con un guion en sus importes hasta disponer de datos.
El stock bajo se comunica con la etiqueta Stock bajo y color, sin depender solo del color.
AppFeedback mantiene sus estados de éxito, error, información y pendiente.

## Alcance aplicado

Venta, Carrito, Inventario, Balance, Deudas, Perfil, acceso y recuperación de
contraseña, formularios y tarjetas administrativas comparten recursos.
Clientes, Proveedores y los demás módulos de gestión construidos desde Kotlin
usan colores adaptables; los badges resuelven pares de recursos por función.
Las tarjetas de compras, ventas, reportes y sucursales también usan recursos
de tema en sus superficies y textos principales.

## Verificación y límites

Comandos completados correctamente:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:lintDebug --console=plain
git diff --check
```

assembleDebugAndroidTest compila el APK de pruebas; no ejecuta pruebas en hardware.
No había un dispositivo o emulador en ejecución. Quedan pendientes:
- Revisión de pantallas pequeñas, claro/oscuro y fuente al 200 %.
- Teclado abierto en búsquedas, cobro y formularios.
- Nombres, SKU, teléfonos, importes y descripciones largos.
- TalkBack: orden de lectura, nombres de acciones y anuncio de estados.
- Comprobación de foco, navegación y reintento con fallos reales.
- Pruebas instrumentadas conectadas y comparación visual del resultado.

Referencias: [roles de color Material 3](https://m3.material.io/styles/color/roles),
[accesibilidad Android Views](https://developer.android.com/guide/topics/ui/accessibility/views/apps-views),
[contraste WCAG](https://www.w3.org/WAI/WCAG21/Understanding/contrast-minimum/).
