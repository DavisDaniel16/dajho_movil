# 🔒 Seguridad y Protección de Datos — DAJHO 2.0

La seguridad en **DAJHO 2.0** está diseñada bajo el principio de **defensa en profundidad**, protegiendo la autenticación, autorización por rol, integridad de transacciones locales y aislamiento de datos comerciales.

---

## 1. Autenticación y Tokens JWT

- **Manejo de Sesión**: Autenticación gestionada a través de Supabase Auth (GoTrue) emitiendo tokens JWT con clave asimétrica.
- **Persistencia Segura**: Las claves públicas de la API de Supabase se almacenan en `local.properties` e insertadas en `BuildConfig` en tiempo de compilación.
- **Prohibición de Credenciales**: No se almacenan contraseñas en texto plano ni tokens de administración (`service_role`) en el código o paquetes compilados de la aplicación.

---

## 2. Row Level Security (RLS) y Aislamiento Multitenant

Todas las tablas en PostgreSQL tienen **Row Level Security (RLS)** habilitado:

- **Políticas Basadas en Membresía (`mi_rol`)**:
  - Las consultas verifican dinámicamente si el usuario autenticado posee un registro activo en `negocio_usuario` para el `negocio_id` solicitado.
  - Los usuarios solo pueden leer o escribir en el negocio al cual pertenecen.
- **Aislamiento por Sucursal (`dajho_sucursal_permitida`)**:
  - Los vendedores asignados a una sucursal específica solo tienen permisos de lectura y movimiento de stock en su sucursal autorizada.

---

## 3. Control de Acceso Basado en Roles (RBAC)

### Rol: Propietario (`propietario`)
- Acceso completo a la gestión comercial y administrativa.
- Módulos exclusivos:
  - Creación y edición de empleados.
  - Creación y edición de sucursales.
  - Configuración de tallas personalizadas.
  - Creación, edición e importación masiva de productos.
  - Cuentas por pagar y registro de compras a proveedores.
  - Registro y consulta de gastos operativos.
  - Consulta de reportes de rentabilidad y margen comercial.

### Rol: Vendedor (`vendedor`)
- Acceso limitado a la operación comercial en el punto de venta.
- **Restricción de Descuentos (`tope_descuento_usd`)**:
  - Los vendedores poseen un límite máximo de descuento en dólares autorizado por el propietario.
  - El límite se valida tanto en la interfaz (`CobroBottomSheet`) como en la función almacenada de base de datos (`registrar_venta`).
- Módulos administrativos ocultos y protegidos a nivel de UI y RPC.

---

## 4. Sanitización e Inmunidad contra Inyecciones

- **Sanitización de Entradas (`InputSanitizer`)**:
  - Limpieza de caracteres de control y filtrado anti-XSS.
  - Escape de caracteres especiales (`%`, `_`, `\`) en consultas de búsqueda para evitar inyecciones LIKE.
- **Validación Estricta (`ProductValidator`)**:
  - Verificación de nombres, marcas, precios (evitando desbordamiento o importes negativos con `BigDecimal`) y formatos de identificación.
- **Consultas Parametrizadas**:
  - Todas las operaciones locales SQLite utilizan consultas parametrizadas (`selectionArgs`), eliminando cualquier vulnerabilidad de inyección SQL local.

---

## 5. Idempotencia y Prevención de Reventas

- **Identificadores Únicos de Solicitud (`p_solicitud` / `p_uuid_dispositivo`)**:
  - Cada registro de venta, pago o modificación encolada genera un UUID v4 único.
  - La tabla `solicitud_operacion` en Supabase registra las solicitudes procesadas. Si un reintento por problemas de red envía la misma solicitud, el servidor retorna el resultado previo sin duplicar el cobro ni el descuento de inventario.
