package com.example.dajho

import java.math.BigDecimal
import java.math.RoundingMode

/** Margin is profit / sale price; markup is profit / cost. No percentages are applied as sale discounts. */
object PriceCalculator {
    fun sellingPrice(cost:BigDecimal,percent:BigDecimal,margin:Boolean):BigDecimal {
        require(cost.signum()>0 && cost.scale()<=2) {"El costo debe ser positivo, con hasta dos decimales"}
        require(percent.signum()>=0 && percent.scale()<=2 && percent<=BigDecimal("1000")) {"Porcentaje inválido"}
        val hundred=BigDecimal("100")
        val price=if(margin) {require(percent<hundred) {"El margen debe ser menor al 100 %"};(cost*hundred).divide(hundred-percent,2,RoundingMode.CEILING)} else (cost*(hundred+percent)).divide(hundred,2,RoundingMode.CEILING)
        return price.setScale(2,RoundingMode.CEILING)
    }
    fun profit(cost:BigDecimal,price:BigDecimal)=price-cost
    fun margin(cost:BigDecimal,price:BigDecimal):BigDecimal {require(price.signum()>0);return ((price-cost)*BigDecimal("100")).divide(price,2,RoundingMode.HALF_UP)}
}
