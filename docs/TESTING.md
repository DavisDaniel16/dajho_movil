# 🧪 Estrategia de Pruebas — DAJHO 2.0

La estrategia de calidad de **DAJHO 2.0** combina pruebas unitarias automatizadas sobre la máquina virtual Java (JVM) y análisis estático de código.

---

## 1. Alcance de las Pruebas

Para cumplir de forma estricta con las restricciones del proyecto (prohibición de generar archivos APK/AAB o realizar ejecuciones ADB), la verificación del código se ejecuta mediante **pruebas unitarias localizadas en la JVM**:

```bash
./gradlew :app:testDebugUnitTest
```

---

## 2. Cobertura de la Suite de Pruebas Unitarias (`:app:testDebugUnitTest`)

La línea base auditada de `0a33d3c` aprobó **239 pruebas JVM**. La fase 45.2.1 amplía la suite a **305 pruebas**, con cero fallos u omisiones en la ejecución validada. Los resultados y límites se detallan en [FASE_45_2_1_VALIDACION.md](FASE_45_2_1_VALIDACION.md). Las pruebas usan producción real con SQLite Robolectric y sustitutos únicamente en los límites de red; no equivalen a una validación integral en dispositivo.

La fase 45.2.3 conserva esas 305 pruebas y añade 30: **335 aprobadas, 0 fallos y 0 omitidas** el 03/12/2026. `CashOperationContractTest` comprueba importes, parámetros y escalares de caja, preflight y autorización; `FinancialFiltersTest` comprueba filtros individuales/combinados y totales; `FinancialFiltersSheetTest` y `HomeAccessCardTest` inflan XML Material real; `DebtHistoryContractTest` verifica el cliente PostgREST, paginación y SQLite; las pruebas Auth ejercen el SDK real con Ktor MockEngine y los contratos de URL/404. No se abrieron cajas, crearon cuentas ni enviaron correos reales. Lint finaliza correctamente con 907 advertencias en el proyecto. El 404 histórico del navegador permanece sin reproducción y pendiente de la configuración remota, como detalla [FASE_45_2_3_AUTH.md](FASE_45_2_3_AUTH.md).

La fase 45.2.4 añade 34 pruebas y conserva las 335 previas: **369 pruebas JVM, 0 fallos y 0 omitidas** en la ejecución validada. Se ejercen SDK Auth 2.6.0 con transporte MockEngine, aislamiento de recuperación y bloqueo de recovery histórico live/offline, propósitos OTP, parámetros/errores, concurrencia, correo enmascarado, callbacks históricos, XML y recreación sin persistir código. No son pruebas reales de correo, caducidad/consumo de OTP en Supabase ni dispositivo. Dos reproducciones RED detectaron acceso a Reset sin recuperación y parámetros type ambiguos; una mutación temporal inocua del formato enmascarado fue detectada por la prueba y restaurada. [Informe completo](FASE_45_2_4_AUTH.md), [transición de plantillas y configuración pendiente](FASE_45_2_4_PLANTILLAS.md).

La validación conjunta permitida es `./gradlew :app:testDebugUnitTest :app:lintDebug`. Su grafo se inspeccionó antes: produce clases/recursos de pruebas JVM, sin tareas de empaquetado APK/AAB ni ejecución de instrumentación.

Áreas cubiertas por la fase:
- `DailySummaryIsolationTest` y `DailySummaryRefreshTest`: cuenta/negocio/fecha, inclusión UUID, reintentos/revisión, gastos anidados, ayer, cero confirmado, fallo sin caché y escritura descartada tras cambiar contexto.
- `SummaryCancellationTest`: restauración exclusivamente de efectos propios y comparación del día siguiente.
- `PendingResourcePolicyTest` y `PendingResourceStorageTest`: dependencias, recursos independientes, sucursales, documentos, preservación entre cuentas en tablas compartidas y resoluciones terminales.
- `HistoricalProductResolutionTest` y `SyncResponseContractTest`: revisión coincidente/conflictiva, auditoría conservada, efectos/dependencias y éxito void sin deserializar.
- `ErrorAndLoadRegressionTest`, `ScopedLoadAndConnectionTest`, `BusinessScopePublicationTest` y `MembershipSnapshotStorageTest`: causas diferenciadas, cancelación/fecha/contexto obsoleto, autorización rechazada y persistencia con identidad capturada.

Las pruebas previas se conservan; se ajustaron sus lecturas del resumen para indicar propietario y su fixture de versión 2 para representar registros realmente sin dueño. La ejecución RED reprodujo tres defectos de aislamiento y cinco de mensajes/cancelación. Otra ejecución RED detectó cancelación de gasto impagado y comparación obsoleta. La comprobación opcional mediante mutación de una guarda financiera fue rechazada por revisión automática y no se aplicó; no se declara puntuación de mutación.

Las áreas previas incluyen:

### A. Repositorios y Operaciones de Datos
- `StockBranchRepositoryTest`: Aislamiento y selección de sucursales por negocio.
- `SizeCatalogPersistenceTest`: Persistencia local de catálogo de tallas.
- `LocalBalanceStorageTest` & `LocalBalanceTest`: Cálculo de balance financiero local, entradas, salidas y caja.
- `ProductCreationPayloadTest` & `ProductGroupAndCatalogTest`: Formato de carga de productos, agrupación por variante, imágenes y precios.

### B. Módulo de Empleados y Seguridad
- `EmployeeModuleTest`:
  - Serialización `EmpleadoDto`.
  - Validación de nombres, correos, longitud de contraseñas y topes de descuento.
  - Regla comercial de límites de descuento por vendedor.
  - Filtros de búsqueda y estados de empleados.
  - Reconocimiento de palabras clave de desasignación de sucursal.

### C. Clasificación y Normalización
- `Phase2RegressionTest`:
  - Normalización y deduplicación de tallas (`"UNICA"` $\rightarrow$ `"Única"`).
  - Clasificación multicriterio de calzado por categoría (*Botas*, *Sandalias*, *Mocasines*, *Tacones*, etc.) y por tallas numéricas en variantes.
  - Detección de preferencias de tallas locales en `SyncQueuePolicy`.
  - Verificación de que operaciones de configuración encoladas no bloquean ventas independientes.

### D. Cobranza e Idempotencia
- `CheckoutLayoutTest`, `SaleReceiptTest`, `SaleIdempotencyTest`: Layout de cobro, desglose de ítems, cálculo exacto de totales y generación de UUIDs para idempotencia.

### E. Geometría y Visión QR
- `QrOverlayGeometryTest`: Cálculo de cuadros de superposición, centroides y conectores visuales para lectura de código QR.

---

## 3. Instrucciones para Ejecutar las Pruebas

Para ejecutar la suite completa de pruebas unitarias desde la terminal o IDE:

```bash
./gradlew :app:testDebugUnitTest
```

Para ejecutar una prueba específica:

```bash
./gradlew :app:testDebugUnitTest --tests com.example.dajho.Phase2RegressionTest
```

---

## 4. Guía para Agregar Nuevas Pruebas de Regresión

Al realizar correcciones o añadir nuevas características:
1. Agrega el test correspondiente en `app/src/test/java/com/example/dajho/`.
2. Utiliza las clases y métodos reales de producción (evitando duplicar la lógica dentro del test).
3. Asegura que la prueba sea determínica, rápida y no requiera conexión de red ni emulador Android.
