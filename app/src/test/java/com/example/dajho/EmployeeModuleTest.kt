package com.example.dajho

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.util.regex.Pattern

class EmployeeModuleTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun testEmpleadoDtoSerialization() {
        val dto = EmpleadoDto(
            usuario_id = "user-123",
            nombre = "Carlos Perez",
            correo = "carlos@dajho.com",
            rol = "vendedor",
            activo = true,
            tope_descuento_usd = 15.0,
            sucursal_id = 2L,
            sucursal_nombre = "Sucursal Norte"
        )

        val serialized = json.encodeToString(dto)
        assertTrue(serialized.contains("user-123"))
        assertTrue(serialized.contains("Carlos Perez"))
        assertTrue(serialized.contains("15.0"))

        val deserialized = json.decodeFromString<EmpleadoDto>(serialized)
        assertEquals(dto.usuario_id, deserialized.usuario_id)
        assertEquals(dto.nombre, deserialized.nombre)
        assertEquals(dto.correo, deserialized.correo)
        assertEquals(dto.rol, deserialized.rol)
        assertEquals(dto.activo, deserialized.activo)
        assertEquals(dto.tope_descuento_usd, deserialized.tope_descuento_usd)
        assertEquals(dto.sucursal_id, deserialized.sucursal_id)
        assertEquals(dto.sucursal_nombre, deserialized.sucursal_nombre)
    }

    @Test
    fun testEmployeeCreationValidationRules() {
        // Name validation
        assertTrue(InputSanitizer.isValidName("Maria Lopez", 40))
        assertFalse(InputSanitizer.isValidName("Maria123", 40))
        assertFalse(InputSanitizer.isValidName("A".repeat(41), 40))

        // Email pattern validation
        val emailPattern = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,6}$")
        assertTrue(emailPattern.matcher("empleado@dajho.com").matches())
        assertFalse(emailPattern.matcher("correo_invalido").matches())

        // Password length requirement (min 8)
        fun isPasswordValid(p: String) = p.length >= 8
        assertTrue(isPasswordValid("Password123"))
        assertFalse(isPasswordValid("short"))

        // Discount limit requirement (non-negative number)
        val validTope = "10.50".toDoubleOrNull()
        val negativeTope = "-5.00".toDoubleOrNull()
        val invalidTope = "abc".toDoubleOrNull()

        assertNotNull(validTope)
        assertTrue(validTope!! >= 0.0)

        assertNotNull(negativeTope)
        assertFalse(negativeTope!! >= 0.0)

        assertNull(invalidTope)
    }

    @Test
    fun testSellerDiscountLimitEnforcement() {
        val topeMaximoUsd = 10.0

        fun isDiscountAllowed(discount: Double, maxAllowed: Double) = discount <= maxAllowed

        assertTrue(isDiscountAllowed(5.0, topeMaximoUsd))
        assertTrue(isDiscountAllowed(10.0, topeMaximoUsd))
        assertFalse(isDiscountAllowed(12.5, topeMaximoUsd))
    }

    @Test
    fun testEmployeeFilterLogic() {
        val empleados = listOf(
            EmpleadoDto("1", "Ana Gomez", "ana@dajho.com", "vendedor", true, 5.0, 1L, "Matriz"),
            EmpleadoDto("2", "Bruno Diaz", "bruno@dajho.com", "vendedor", false, 10.0, 2L, "Sucursal Sur"),
            EmpleadoDto("3", "Carla Ruiz", "carla@dajho.com", "vendedor", true, 0.0, null, "Sin asignar")
        )

        // Filter by query "ana"
        val queryAna = empleados.filter {
            "${it.nombre} ${it.correo} ${it.sucursal_nombre}".contains("ana", true)
        }
        assertEquals(1, queryAna.size)
        assertEquals("Ana Gomez", queryAna[0].nombre)

        // Filter by active status (1 = Activos)
        val activos = empleados.filter { it.activo == true }
        assertEquals(2, activos.size)

        // Filter by active status (2 = Inactivos)
        val inactivos = empleados.filter { it.activo == false }
        assertEquals(1, inactivos.size)
        assertEquals("Bruno Diaz", inactivos[0].nombre)

        // Filter by branch "Sur"
        val branchSur = empleados.filter {
            it.sucursal_nombre.orEmpty().contains("Sur", true)
        }
        assertEquals(1, branchSur.size)
        assertEquals("Bruno Diaz", branchSur[0].nombre)
    }

    @Test
    fun testUnassignBranchKeywordRecognition() {
        val keywords = listOf("sin asignar", "sin_asignar", "sin sucursal", "ninguna", "ninguno", "")

        keywords.forEach { keyword ->
            val normalized = keyword.trim().lowercase()
            val isUnassign = normalized.isEmpty() || normalized in listOf(
                "sin asignar", "sin_asignar", "sin sucursal", "ninguna", "ninguno"
            )
            assertTrue("Expected '$keyword' to be recognized as unassign branch", isUnassign)
        }

        val realBranch = "Sucursal Central"
        val isUnassignReal = realBranch.trim().lowercase() in listOf(
            "sin asignar", "sin_asignar", "sin sucursal", "ninguna", "ninguno"
        )
        assertFalse(isUnassignReal)
    }
}
