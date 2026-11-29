# 🏗️ Arquitectura del Sistema — DAJHO 2.0

## 1. Visión General de la Arquitectura

**DAJHO 2.0** implementa una arquitectura móvil por capas, orientada a eventos, con patrón **Repository** y capacidad nativa **Offline-First**.

Las ventas y sus efectos locales se guardan transaccionalmente y pueden sincronizarse después. Las operaciones administrativas, la apertura/cierre de caja y las confirmaciones de inventario que requieren autorización remota exigen conexión; Offline-First no convierte estos cambios en confirmaciones del servidor.

---

## 2. Diagrama de Arquitectura General

```mermaid
graph TD
    subgraph Capa_de_Presentacion [Capa de Presentación (UI)]
        UI_Act[Activities / ProtectedActivity]
        UI_Frag[Fragments / BottomSheets]
        UI_Adap[Adapters & ViewBinding]
        UI_VM[ViewModels / StateMachines]
    end

    subgraph Capa_de_Dominio [Capa de Dominio y Lógica Comercial]
        Dom_Val[ProductValidator & InputSanitizer]
        Dom_Help[ClothingFootwearHelper & SkuGenerator]
        Dom_AR[QrOverlayGeometry & AR Engine]
    end

    subgraph Capa_de_Repositorios [Capa de Repositorios]
        Repo_Cat[CatalogRepository]
        Repo_Size[SizeCatalogRepository]
        Repo_Bal[BalanceRepository]
        Repo_Branch[StockBranchRepository]
        Repo_Cust[CustomerRepository]
        Repo_Sale[SaleDetailRepository]
    end

    subgraph Capa_de_Persistencia_Local [Capa de Persistencia Local (Offline-First)]
        DB_Local[(DajhoDatabase - SQLite)]
        DB_SyncQueue[PendingSyncItem Queue]
        Sync_Mgr[SyncManager & WorkManager]
    end

    subgraph Backend_Nube [Backend BaaS (Supabase)]
        Supa_Auth[Supabase Auth - JWT]
        Supa_RPC[PostgreSQL RPCs & RLS]
        Supa_Storage[Supabase Storage - Imágenes]
        Supa_Edge[Edge Functions - crear-empleado]
    end

    Capa_de_Presentacion --> Capa_de_Dominio
    Capa_de_Presentacion --> Capa_de_Repositorios
    Capa_de_Repositorios --> DB_Local
    Capa_de_Repositorios --> Sync_Mgr
    Sync_Mgr --> DB_SyncQueue
    Sync_Mgr --> Supa_RPC
    Sync_Mgr --> Supa_Storage
    Repo_Cat --> Supa_RPC
```

---

## 3. Flujo de Registro de Ventas (Cobro e Idempotencia)

```mermaid
sequenceDiagram
    autonumber
    actor Vendedor as Vendedor / Propietario
    participant UI as CobroBottomSheet
    participant Val as ProductValidator / InputSanitizer
    participant DB as DajhoDatabase (SQLite)
    participant Sync as SyncManager
    participant Backend as Supabase (RPC operacion_sucursal)

    Vendedor->>UI: Confirmar Venta (Monto, Método, Descuento)
    UI->>Val: Validar tope de descuento y montos
    Val-->>UI: Validaciones OK

    UI->>DB: Registrar Venta Localmente (Caja & Inventario Local)
    UI->>DB: Encolar en PendingSyncItem (p_uuid_dispositivo = requestId)
    DB-->>UI: Confirmación de Escritura Local

    UI-->>Vendedor: Mostrar VentaExitosaBottomSheet + Comprobante Visual
    UI->>Sync: Disparar triggerSync()

    alt Conexión a Internet Disponible
        Sync->>DB: Leer PendingSyncItem
        Sync->>Backend: Ejecutar RPC operacion_sucursal(p_solicitud, p_datos)
        Backend-->>Sync: Éxito (Transacción confirmada en Supabase)
        Sync->>DB: Completar PendingSyncItem (completePending)
    else Sin Conectividad
        Sync-->>UI: Operación conservada en cola local
        Note over Sync,DB: WorkManager reintentará al detectar red
    end
```

---

## 4. Sincronización Offline-First y Reconciliación Desacoplada

```mermaid
graph LR
    A[Operación UI] -->|insertOwnedPending| B[(Cola PendingSyncItem)]
    B --> C{SyncManager.syncBusiness}
    C -->|¿Es preferencia local de tallas?| D[Conservar sin enviar ni eliminar]
    C -->|¿Tiene conectividad?| E[Evaluar SyncQueuePolicy.next]
    E -->|Recurso libre| F[Ejecutar RPC en Supabase]
    E -->|Recurso bloqueado| G[Aislar item y procesar ventas independientes]
    F -->|Éxito HTTP 200| H[db.completePending & Retener Balance]
    F -->|Error HTTP 400/409| I[db.markSyncFailure - requiere_revision]
    F -->|Error HTTP 401| J[Retener; recuperar autenticación sin cerrar sesión]
```

---

## 5. Autenticación y Control de Sesiones

```mermaid
sequenceDiagram
    autonumber
    actor Usuario as Usuario (Propietario / Vendedor)
    participant LoginUI as LoginActivity
    participant SupaAuth as Supabase Auth (GoTrue)
    participant Session as BusinessSession
    participant DB as DajhoDatabase

    Usuario->>LoginUI: Ingresar Correo y Contraseña
    LoginUI->>SupaAuth: signInWith(Email, Password)
    SupaAuth-->>LoginUI: Devuelve JWT & Session
    LoginUI->>Session: Cargar Membresías (negocio_usuario)
    Session->>DB: Guardar Sesión Local (saveSession)
    Session-->>LoginUI: Membresía activa (Rol: Propietario / Vendedor)
    LoginUI->>HomeActivity: Iniciar Pantalla Principal (ProtectedActivity)
```

---

## 6. Resumen financiero y operaciones pendientes

`DailySummaryRepository` comparte el mutex de sincronización y el lector de confirmaciones UUID de `BalanceRepository`. Una confirmación permite usar el total remoto; la ausencia de recibo no acredita que una RPC anterior con timeout no se ejecutó. Por eso se conserva el resumen local cuando hay efectos cuya inclusión es incierta. No se agrega un monto local al total remoto. Las ventas del día anterior protegen también `ayer`.

Los resúmenes nuevos se almacenan en `retail_cache` con su clave primaria existente `(owner_id, negocio_id, kind)`, donde `kind` contiene la fecha. No hay cambio de versión SQLite. Las filas antiguas de `resumen_dia` siguen disponibles como archivo sin dueño acreditado, pero nunca se usan como fallback de otra cuenta. Las actualizaciones desde versiones 1/2 conservan esas filas y crean las tablas que ya pertenecían a la versión 3.

`PendingResourcePolicy` centraliza recursos, entidad, sucursal, fecha comercial Guayaquil y estados/dependencias. En tablas todavía compartidas por negocio (deudas, variantes antiguas y estado de caja) se utiliza `hasSharedPending` para evitar que otra cuenta sobrescriba efectos offline. Esto conserva la arquitectura de caja actual; no constituye aislamiento completo de esas tablas.

Los snapshots de cancelación señalan cuenta y `summary_applied`. Las operaciones sin efecto financiero no restauran un resumen anterior. Las operaciones financieras históricas sin atribución suficiente requieren revisión antes de cancelar.

Las ediciones históricas de producto en revisión no se reenvían automáticamente. La resolución explícita consulta autorización y estado remoto, revalida y conserva tanto la fila como una auditoría local. Sin versión de metadatos o `updated_at` no se puede probar quién ejecutó una edición histórica.

`BusinessSession.scopeVersion` y la cancelación de corrutinas descartan consultas obsoletas, incluidas transiciones A→B→A. Los logs técnicos contienen clases, HTTP y SQLSTATE; no payloads ni credenciales.

## 7. Estrategia de Carga y Acceso a Datos (Cache-First)

El acceso al catálogo e información del negocio aplica un patrón **Cache-First**:

1. **Lectura Inmediata**: La interfaz consulta primero el caché SQLite local (`DajhoDatabase.getGestionItems` / `branch_cache`). La pantalla se renderiza en milisegundos.
2. **Actualización Silenciosa en Segundo Plano**: Si existe conexión a Internet, una corrutina consulta el servidor remoto Supabase (`CatalogRepository.refreshBranch`).
3. **Refresco de Interfaz**: Al recibir los datos actualizados, se guarda la nueva versión en SQLite y se notifica al flujo de la UI para refrescar suavemente el contenido sin parpadear.
