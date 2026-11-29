package com.example.dajho

import kotlinx.serialization.json.*

/** Local envelope consumed by SyncContract and the deployed operacion_sucursal/producto RPC. */
object ProductCreationPayload {
    fun build(business:Long,branch:Long,request:String,name:String,brand:String?,category:Long?,season:Long?,
              variants:List<VarianteInputDto>,content:ProductContent):JsonObject {
        require(business>0 && branch>0 && request.isNotBlank()) {"Negocio, sucursal y solicitud requeridos"}
        listOf(ProductValidator.validateNombre(name),ProductValidator.validateMarca(brand),
            ProductValidator.validateDescripcion(content.descripcion),ProductValidator.validateVariantesList(variants)).forEach {
            if(it is ProductValidator.ValidationResult.Error) throw IllegalArgumentException(it.message)
        }
        require(content.photos.size<=3) {"Máximo tres fotos por producto"}
        val rows=buildJsonArray {
            variants.forEach {variant ->
                val cost=Money.amount(variant.precioCosto.ifBlank {"0"})
                val price=Money.amount(variant.precioVenta)
                val minimum=variant.precioMinimo.takeIf {it.isNotBlank()}?.let(Money::amount) ?: cost
                val stock=variant.stock.trim().toInt()
                val stockMinimum=variant.stockMinimo.takeIf {it.isNotBlank()}?.trim()?.toInt() ?: 0
                require(cost.signum()>0 && minimum>=cost && price>=minimum) {"El costo debe ser positivo y los precios deben respetar costo ≤ mínimo ≤ venta"}
                require(stock>=0 && stockMinimum>=0) {"Las existencias y el stock mínimo no pueden ser negativos"}
                add(buildJsonObject {
                    put("sku",variant.sku.trim());put("talla",variant.talla.trim().ifBlank {null})
                    put("color",variant.color.trim().ifBlank {null})
                    put("precio_costo",Money.json(cost));put("precio_venta",Money.json(price))
                    put("precio_minimo",Money.json(minimum));put("stock_actual",stock);put("stock_minimo",stockMinimum)
                })
            }
        }
        return buildJsonObject {
            put("p_negocio",business);put("p_solicitud",request);put("_sucursal",branch)
            put("p_datos",buildJsonObject {
                put("p_nombre",name.trim());put("p_marca",brand?.trim()?.ifBlank {null})
                put("p_categoria",category);put("p_temporada",season);put("p_variantes",rows)
            })
            put("_ficha",ScreenArgs.json.encodeToJsonElement(content))
        }
    }
}
