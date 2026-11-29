package com.example.dajho

import java.math.BigDecimal
import java.math.RoundingMode

object ProductValidator {

    sealed class ValidationResult {
        object Success : ValidationResult()
        data class Error(val field: String, val message: String) : ValidationResult()
    }

    private val noiseSymbols = setOf(
        '@', '#', '$', '*', '_', '=', '+', '?', '!', '~', '^',
        '<', '>', '[', ']', '{', '}', '|', '\\', ';', ':', '"'
    )

    /**
     * Validates product name. Accepts commercial titles (e.g. Pantalón Jean, Levi's 501, H&M Blazer, Algodón 100%).
     * Rejects pure symbols (---, ***, ___), symbol-digit strings (---123---), and trailing symbol noise (Camisa@@@).
     */
    fun validateNombre(nombre: String?): ValidationResult {
        val str = nombre?.trim().orEmpty()
        if (str.isBlank()) {
            return ValidationResult.Error("nombre", "El nombre del producto es obligatorio.")
        }
        if (str.length < 2 || str.length > 60) {
            return ValidationResult.Error("nombre", "El nombre debe tener entre 2 y 60 caracteres.")
        }

        if (str.any { it in noiseSymbols || it < ' ' }) {
            return ValidationResult.Error("nombre", "El nombre contiene símbolos o caracteres no permitidos.")
        }

        val letterCount = str.count { it.isLetter() }
        if (letterCount < 2) {
            return ValidationResult.Error("nombre", "Escribe un nombre de producto válido (ej. Jeans 501, Camisa Polo).")
        }

        return ValidationResult.Success
    }

    /**
     * Validates optional brand name (e.g. Zara, 361°, H&M, C&A, Levi's, Nike). Rejects symbol noise (***, ---).
     */
    fun validateMarca(marca: String?): ValidationResult {
        val str = marca?.trim().orEmpty()
        if (str.isEmpty()) return ValidationResult.Success
        if (str.length < 2 || str.length > 40) {
            return ValidationResult.Error("marca", "La marca debe tener entre 2 y 40 caracteres.")
        }

        if (str.any { it in noiseSymbols || it < ' ' }) {
            return ValidationResult.Error("marca", "La marca contiene símbolos no permitidos.")
        }

        val letterOrDigitCount = str.count { it.isLetterOrDigit() }
        if (letterOrDigitCount < 2) {
            return ValidationResult.Error("marca", "Escribe una marca válida (ej. Nike, Levi's, H&M).")
        }

        return ValidationResult.Success
    }

    /**
     * Validates optional product description. Max 2000 chars, no illegal control chars.
     */
    fun validateDescripcion(descripcion: String?): ValidationResult {
        val str = descripcion?.trim().orEmpty()
        if (str.isEmpty()) return ValidationResult.Success
        if (str.length > 2000) {
            return ValidationResult.Error("descripcion", "La descripción no puede exceder 2000 caracteres.")
        }

        if (str.any { it < ' ' && it != '\n' && it != '\r' && it != '\t' }) {
            return ValidationResult.Error("descripcion", "La descripción contiene caracteres de control no permitidos.")
        }

        return ValidationResult.Success
    }

    /**
     * Validates size token (e.g. XS, S, M, L, XL, 38, 40, 35.5, Única).
     * Rejects noise symbols (***, ---, M@@@, 38$$$).
     */
    fun validateTalla(talla: String?): ValidationResult {
        val str = talla?.trim().orEmpty()
        if (str.isEmpty() || str.equals("Única", ignoreCase = true) || str.equals("Sin talla", ignoreCase = true)) {
            return ValidationResult.Success
        }
        if (str.length > 20) {
            return ValidationResult.Error("talla", "La talla no puede exceder 20 caracteres.")
        }

        if (str.any { it in noiseSymbols || it < ' ' }) {
            return ValidationResult.Error("talla", "La talla contiene símbolos no permitidos.")
        }

        val alphanumericCount = str.count { it.isLetterOrDigit() }
        if (alphanumericCount == 0) {
            return ValidationResult.Error("talla", "Escribe una talla válida (ej. M, 38, 40).")
        }

        return ValidationResult.Success
    }

    /**
     * Validates color token (e.g. Negro, Blanco, Azul marino, Rojo vino, Café, Beige, Blanco/Negro, Multicolor).
     * Rejects symbol noise (Marrón@@@, Azul@@@, Negro$$$, Rojo123###, ***, ---).
     */
    fun validateColor(color: String?): ValidationResult {
        val str = color?.trim().orEmpty()
        if (str.isEmpty() || str.equals("Estándar", ignoreCase = true) || str.equals("Sin color", ignoreCase = true)) {
            return ValidationResult.Success
        }
        if (str.length < 2 || str.length > 30) {
            return ValidationResult.Error("color", "El color debe tener entre 2 y 30 caracteres.")
        }

        if (!str.all { it.isLetter() || it.isWhitespace() || it == '/' || it == '-' }) {
            return ValidationResult.Error("color", "Escribe un nombre de color válido (ej. Azul marino, Rojo vino, Café).")
        }

        val letterCount = str.count { it.isLetter() }
        if (letterCount < 2) {
            return ValidationResult.Error("color", "Escribe un nombre de color válido (ej. Azul, Negro, Blanco).")
        }

        return ValidationResult.Success
    }

    /**
     * Validates variant prices using exact BigDecimal check: Cost >= 0, Sale > 0, MinPrice >= 0 and MinPrice <= SalePrice.
     */
    fun validatePrecios(
        precioCostoStr: String?,
        precioVentaStr: String?,
        precioMinimoStr: String?
    ): ValidationResult {
        val costoBd = try {
            precioCostoStr?.trim()?.takeIf { it.isNotBlank() }?.let { Money.amount(it) }
        } catch (_: Exception) {
            return ValidationResult.Error("precio_costo", "Escribe un precio de costo válido.")
        }
        if (costoBd != null && costoBd < BigDecimal.ZERO) {
            return ValidationResult.Error("precio_costo", "El precio de costo no puede ser negativo.")
        }

        val ventaBd = try {
            precioVentaStr?.trim()?.takeIf { it.isNotBlank() }?.let { Money.amount(it) }
        } catch (_: Exception) {
            return ValidationResult.Error("precio_venta", "Escribe un precio de venta válido.")
        }
        if (ventaBd == null || ventaBd <= BigDecimal.ZERO) {
            return ValidationResult.Error("precio_venta", "El precio de venta debe ser un monto mayor a $0.00.")
        }

        val minimoBd = try {
            precioMinimoStr?.trim()?.takeIf { it.isNotBlank() }?.let { Money.amount(it) }
        } catch (_: Exception) {
            return ValidationResult.Error("precio_minimo", "Escribe un precio mínimo válido.")
        }
        if (minimoBd != null) {
            if (minimoBd < BigDecimal.ZERO) {
                return ValidationResult.Error("precio_minimo", "El precio mínimo no puede ser negativo.")
            }
            if (minimoBd > ventaBd) {
                return ValidationResult.Error(
                    "precio_minimo",
                    "El precio mínimo ($${minimoBd.setScale(2, RoundingMode.HALF_UP)}) no puede ser mayor que el precio de venta ($${ventaBd.setScale(2, RoundingMode.HALF_UP)})."
                )
            }
        }

        return ValidationResult.Success
    }

    /**
     * Validates stock values: Initial Stock >= 0, Min Stock >= 0.
     */
    fun validateStock(
        stockInicialStr: String?,
        stockMinimoStr: String?
    ): ValidationResult {
        val stockInit = stockInicialStr?.trim()?.toIntOrNull()
        if (stockInit == null || stockInit < 0) {
            return ValidationResult.Error("stock_actual", "El stock inicial debe ser un número entero mayor o igual a 0.")
        }

        val stockMin = stockMinimoStr?.trim()?.takeIf { it.isNotBlank() }?.toIntOrNull()
        if (stockMin != null && stockMin < 0) {
            return ValidationResult.Error("stock_minimo", "El stock mínimo de alerta no puede ser negativo.")
        }

        return ValidationResult.Success
    }

    /**
     * Validates variant SKU: mandatory, 3-40 chars, alphanumeric + dashes/underscores.
     */
    fun validateSku(sku: String?): ValidationResult {
        val str = sku?.trim().orEmpty()
        if (str.isBlank()) {
            return ValidationResult.Error("sku", "El SKU es obligatorio.")
        }
        if (str.length < 3 || str.length > 40) {
            return ValidationResult.Error("sku", "El SKU debe tener entre 3 y 40 caracteres.")
        }
        if (!str.all { it.isLetterOrDigit() || it == '-' || it == '_' }) {
            return ValidationResult.Error("sku", "El SKU solo puede contener letras, números, guiones (-) y guiones bajos (_).")
        }
        return ValidationResult.Success
    }

    /**
     * Validates a complete variant input DTO.
     */
    fun validateVarianteInput(variant: VarianteInputDto): ValidationResult {
        val tallaRes = validateTalla(variant.talla)
        if (tallaRes is ValidationResult.Error) return tallaRes

        val colorRes = validateColor(variant.color)
        if (colorRes is ValidationResult.Error) return colorRes

        val skuRes = validateSku(variant.sku)
        if (skuRes is ValidationResult.Error) return skuRes

        val preciosRes = validatePrecios(variant.precioCosto, variant.precioVenta, variant.precioMinimo)
        if (preciosRes is ValidationResult.Error) return preciosRes

        val stockRes = validateStock(variant.stock, variant.stockMinimo)
        if (stockRes is ValidationResult.Error) return stockRes

        return ValidationResult.Success
    }

    /**
     * Validates full variant list for duplicate SKUs and duplicate size/color combinations.
     */
    fun validateVariantesList(variantes: List<VarianteInputDto>): ValidationResult {
        if (variantes.isEmpty()) {
            return ValidationResult.Error("variantes", "Agrega al menos una variante al producto.")
        }

        val seenSkus = mutableSetOf<String>()
        val seenCombos = mutableSetOf<String>()

        for ((idx, v) in variantes.withIndex()) {
            val vRes = validateVarianteInput(v)
            if (vRes is ValidationResult.Error) {
                return ValidationResult.Error(vRes.field, "Variante #${idx + 1}: ${vRes.message}")
            }

            val normalizedSku = v.sku.trim().uppercase()
            if (normalizedSku.isNotEmpty()) {
                if (seenSkus.contains(normalizedSku)) {
                    return ValidationResult.Error("sku", "SKU duplicado '${v.sku}' en la variante #${idx + 1}.")
                }
                seenSkus.add(normalizedSku)
            }

            val comboKey = "${v.talla.trim().uppercase()}:${v.color.trim().uppercase()}"
            if (seenCombos.contains(comboKey)) {
                return ValidationResult.Error("combo", "Combinación duplicada Talla '${v.talla}' y Color '${v.color}' en la variante #${idx + 1}.")
            }
            seenCombos.add(comboKey)
        }

        return ValidationResult.Success
    }
}
