# DAJHO POS — Sistema Punto de Venta Móvil para Comercio de Ropa y Calzado

**DAJHO** es una solución móvil integral de Punto de Venta (POS), administración de inventarios y control comercial diseñada específicamente para tiendas de ropa, calzado y accesorios. Ofrece arquitectura **Offline-First**, matrices dinámicas por talla y color, aislamiento por sucursal, consulta aumentada por código QR y sincronización automática en la nube.

---

## 🚀 Funcionalidades Principales

### 📦 Gestión de Inventario y Variantes
- **Matriz por Talla y Color**: Generación y administración ágil de variantes combinadas.
- **Clasificación Ropa y Calzado**: Selección formal de prendas y calzado con detección de tallas numéricas o estándar (XS..4XL, Única).
- **Catálogo de Tallas Personalizables**: Adición, activación y desactivación de tallas específicas por negocio.
- **Alertas de Stock Mínimo**: Control de existencias disponibles por sucursal y avisos visuales de reabastecimiento.

### 💳 Ventas y Cobranza Offline-First
- **Carrito de Compras y Cobro Rápido**: Transacciones fluidas en efectivo, transferencias o crédito.
- **Descuentos Controlados**: Límites de descuento configurables por vendedor (`tope_descuento_usd`).
- **Comprobantes y Recibos**: Generación de comprobantes en imagen/PDF para imprimir o compartir por WhatsApp.
- **Cobranza Idempotente**: Registro seguro en cola offline local con reintento automático.

### 📊 Gestión Financiera y Balance
- **Caja Chica y Cortes de Caja**: Apertura, arqueo y cierre diario de caja con resumen de ingresos y egresos.
- **Cuentas por Cobrar y Pagar (Fiados y Abonos)**: Control de deudas de clientes e historial de abonos periódicos.
- **Reportes de Rentabilidad**: Análisis de ingresos, costos, margen bruto y desglose por vendedor.

### 👥 Módulo de Empleados y Permisos
- **Roles Diferenciados**: Distinción estricta entre `propietario` (acceso total) y `vendedor` (operación comercial limitada).
- **Asignación a Sucursales**: Vinculación o desvinculación de personal a puntos de venta específicos.
- **Edge Function Segura**: Alta de empleados en Supabase Auth mediante microservicio administrativo.

### 📷 Realidad Aumentada y Consulta QR
- **Escaneo con CameraX y ML Kit**: Lectura inmediata de códigos QR vinculados al SKU del producto.
- **Seguimiento Espacial y Panel Flotante**: Superposición geométrica del detalle de producto, variante, precio y existencias.
- **Operación Local Aislada**: Funciona tanto en línea como con caché local por sucursal.

---

## 🛠️ Arquitectura y Tecnologías

El sistema utiliza una arquitectura móvil moderna por capas:

```
[ Capa de Presentación (UI) ]
       │ (Activities, Fragments, BottomSheets, ViewBinding)
       ▼
[ Capa de Dominio / Repositorios ]
       │ (CatalogRepository, SizeCatalogRepository, BalanceRepository, etc.)
       ▼
[ Capa de Persistencia Local ]
       │ (DajhoDatabase - SQLite, SyncManager, WorkManager)
       ▼
[ Backend en la Nube (BaaS) ]
       │ (Supabase PostgreSQL, GoTrue Auth, PostgREST, Storage, Edge Functions)
```

- **Lenguaje**: Kotlin (Coroutines, Flow, kotlinx.serialization).
- **UI**: XML Layouts + Material Design 3 (Estilos personalizados, Skeleton Loading).
- **Persistencia Local**: `SQLiteOpenHelper` (`DajhoDatabase`).
- **Nube / BaaS**: Supabase PostgreSQL (RLS, RPCs defensivos, Triggers).
- **Conectividad**: Ktor HTTP Client.
- **Visión / AR**: CameraX + Google ML Kit Barcode Scanning.

---

## ⚙️ Configuración del Entorno de Desarrollo

### Requisitos Previos
- Android Studio Ladybug (o superior).
- JDK 17 o posterior.
- Dispositivo o Emulador con Android 8.0 (API 26) o superior.

### Variables de Entorno (`local.properties`)
Para configurar la conexión con el servidor Supabase sin exponer credenciales en el control de versiones, añade en tu archivo `local.properties`:

```properties
SUPABASE_URL=https://tu-proyecto.supabase.co
SUPABASE_ANON_KEY=tu-anon-key-publica
```

> **Nota**: Nunca agregues la clave `SERVICE_ROLE_KEY` ni contraseñas en archivos rastreados por Git.

---

## 📄 Documentación Técnica

Para profundizar en el diseño e implementación del sistema, consulta la documentación en `/docs`:

- 🏗️ [Arquitectura del Sistema](docs/ARCHITECTURE.md)
- 🗄️ [Diseño de Base de Datos (PostgreSQL y SQLite)](docs/DATABASE.md)
- 🔒 [Seguridad, RLS y Roles](docs/SECURITY.md)
- 🧪 [Estrategia de Pruebas](docs/TESTING.md)
- 🗺️ [Roadmap del Proyecto](docs/ROADMAP.md)
- 🎨 [Sistema de Diseño UI](docs/DESIGN_SYSTEM.md)
- 📜 [Historial de Cambios (CHANGELOG)](CHANGELOG.md)
- 🤝 [Guía de Contribución](CONTRIBUTING.md)
- 🤖 [Protocolo de Agentes de Desarrollo](AGENTS.md)

---

## 📜 Licencia y Propiedad

Propiedad exclusiva de **DAJHO POS**. Todos los derechos reservados. Licencia comercial en definición.
