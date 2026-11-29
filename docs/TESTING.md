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

Actualmente la suite consta de **208 pruebas unitarias aprobadas**, organizadas en las siguientes áreas de prueba:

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
