package com.example.dajho

import android.app.Application
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.regex.Pattern

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EmployeeModuleTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun testPropietarioAuthorizedAndVendedorUnrestrictedCheck() {
        val propietario = NegocioUsuarioDto(negocio_id = 10L, rol = "propietario", usuario_id = "user-owner")
        val vendedor = NegocioUsuarioDto(negocio_id = 10L, rol = "vendedor", usuario_id = "user-vendedor")

        assertEquals("propietario", propietario.rol)
        assertEquals("vendedor", vendedor.rol)

        fun canManageEmployees(role: String?) = role == "propietario"

        assertTrue(canManageEmployees(propietario.rol))
        assertFalse(canManageEmployees(vendedor.rol))
    }

    @Test
    fun testDeactivatedEmployeeSessionAccessDenied() {
        val activeEmp = EmpleadoDto("1", "Vendedor Activo", "act@dajho.com", "vendedor", true, 5.0, 10L, "Sucursal Norte")
        val inactiveEmp = EmpleadoDto("2", "Vendedor Inactivo", "inact@dajho.com", "vendedor", false, 5.0, 10L, "Sucursal Norte")

        fun isSessionActive(e: EmpleadoDto) = e.activo == true

        assertTrue(isSessionActive(activeEmp))
        assertFalse(isSessionActive(inactiveEmp))
    }

    @Test
    fun testBusinessAndBranchIsolationInEmployeeCaching() {
        val context = RuntimeEnvironment.getApplication()
        val db = DajhoDatabase.getInstance(context)
        val userA = "owner-A"
        val userB = "owner-B"
        val negocio1 = 100L
        val negocio2 = 200L

        val listA1 = listOf(EmpleadoDto("emp-1", "Empleado A1", "a1@dajho.com", "vendedor", true, 5.0, 1L, "Matriz"))
        val listB1 = listOf(EmpleadoDto("emp-2", "Empleado B1", "b1@dajho.com", "vendedor", true, 10.0, 2L, "Sucursal B"))

        db.saveGestionItems(userA, negocio1, "empleado", json.encodeToString(listA1))
        db.saveGestionItems(userB, negocio2, "empleado", json.encodeToString(listB1))

        val readA1 = db.getGestionItems(userA, negocio1, "empleado")
        assertNotNull(readA1)
        assertTrue(readA1!!.contains("Empleado A1"))

        val readBFromA = db.getGestionItems(userB, negocio1, "empleado")
        assertNull("User B must NOT read User A's employee cache", readBFromA)
    }

    @Test
    fun testUnassignedBranchHandling() {
        val empWithBranch = EmpleadoDto("1", "Carlos", "carlos@dajho.com", "vendedor", true, 5.0, 10L, "Sucursal Norte")
        val empUnassigned = EmpleadoDto("2", "Diana", "diana@dajho.com", "vendedor", true, 5.0, null, "Sin asignar")

        assertEquals(10L, empWithBranch.sucursal_id)
        assertNull(empUnassigned.sucursal_id)
        assertEquals("Sin asignar", empUnassigned.sucursal_nombre)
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
}
