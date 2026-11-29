# 🎨 Sistema de Diseño UI — DAJHO 2.0

Especificación técnica de la interfaz de usuario, sistema de color, tipografía y componentes visuales de **DAJHO 2.0**.

---

## 1. Paleta de Colores

DAJHO 2.0 aplica un tema **Material Design 3** con soporte para Modo Claro (Light Theme) y Modo Oscuro (Dark Theme):

| Rol de Color | Valor Hex (Modo Claro) | Descripción |
| :--- | :--- | :--- |
| **Primary** | `#1A365D` | Azul marino corporativo. Utilizado en barras superiores, botones primarios e íconos destacados. |
| **On Primary** | `#FFFFFF` | Texto e íconos sobre fondo primario. |
| **Primary Container** | `#E2E8F0` | Fondo de chips activos y contenedores secundarios. |
| **On Primary Container** | `#1A202C` | Texto sobre contenedores primarios. |
| **Secondary (Accent)** | `#2B6CB0` | Azul acento para acciones comerciales y resaltado de precios. |
| **Surface** | `#FFFFFF` | Fondo de tarjetas, hojas inferiores (BottomSheets) y diálogos. |
| **Surface Variant** | `#F7FAFC` | Fondo de elementos secundarios, chips inactivos y listas. |
| **Outline** | `#CBD5E0` | Bordes de tarjetas, campos de texto e insumos. |
| **Error (Aviso)** | `#C53030` | Indicador de stock agotado, errores o anulaciones. |
| **Success (Éxito)** | `#2F855A` | Confirmación de cobro, stock disponible y estados activos. |

---

## 2. Tipografía e Iconografía

- **Fuente Principal**: `Roboto` (Variantes Regular, Medium, Bold).
- **Escala Tipográfica**:
  - **Header Title**: 20sp Bold (Títulos de pantalla y encabezados comerciales).
  - **Subtitle**: 16sp Medium (Nombres de productos, secciones de balance).
  - **Body Text**: 14sp Regular (Detalles de variantes, campos de formulario).
  - **Caption / Secondary**: 12sp Regular (SKUs, estado de stock, fechas).

---

## 3. Componentes Visuales Reutilizables

### A. Animación de Carga Esqueleto (`SkeletonLoadingView`)
Utilizado durante el tiempo de respuesta inicial o carga Cache-First para evitar parpadeos de pantalla:
```xml
<com.example.dajho.SkeletonLoadingView
    android:layout_width="match_parent"
    android:layout_height="80dp"
    app:skeletonCornerRadius="12dp" />
```

### B. Chips de Tallas y Colores (`ChipGroup` & `Chip`)
Visualización de tallas activas e inactivas con estados comprobables:
- **Talla Activa**: Fondo `primary_container`, borde `primary`, ícono de verificación visible.
- **Talla Inactiva**: Fondo `surface_variant`, texto e ícono tenue.

### C. Hojas Inferiores (`BottomSheetDialogFragment`)
Utilizadas para diálogos operacionales rápidos:
- `CobroBottomSheet`: Proceso de pago, resumen y confirming.
- `VentaExitosaBottomSheet`: Confirmación visual con recibo para WhatsApp o impresión.
- `NuevoProductoBottomSheet` & `EditarProductoBottomSheet`: Creación y edición de matriz de variantes.
- `NuevoEmpleadoBottomSheet`: Registro de nuevo personal con límites de descuento.

### D. Indicadores de Stock (`RetailStockStatus`)
- **Disponible** (Verde): Cantidad superior al stock mínimo.
- **Stock Bajo** (Naranja): Cantidad mayor a cero pero igual o menor al stock mínimo.
- **Agotado** (Rojo): Cantidad cero.
