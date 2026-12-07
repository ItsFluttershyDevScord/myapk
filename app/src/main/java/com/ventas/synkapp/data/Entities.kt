package com.ventas.synkapp.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Un producto del inventario. El precio va en pesos enteros (sin decimales). */
@Entity(
    tableName = "products",
    indices = [Index(value = ["barcode"], unique = true)]
)
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val barcode: String,
    val name: String,
    val description: String = "",
    val price: Long,
    val stock: Int = 0,
    val imagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/** Una venta registrada (solo para llevar la cuenta, no es factura). */
@Entity(tableName = "sales")
data class Sale(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val paymentMethod: String,
    val total: Long
)

/** Detalle de una venta. Guarda el nombre y precio al momento de vender, así el historial no cambia si editas el producto. */
@Entity(
    tableName = "sale_items",
    foreignKeys = [
        ForeignKey(
            entity = Sale::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("saleId")]
)
data class SaleItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val productId: Long?,
    val productName: String,
    val unitPrice: Long,
    val quantity: Int
)

data class SaleWithItems(
    @Embedded val sale: Sale,
    @Relation(parentColumn = "id", entityColumn = "saleId")
    val items: List<SaleItem>
)

/** Resultado de sumar ventas por forma de pago. */
data class MethodTotal(
    val method: String,
    val total: Long,
    val count: Int
)

object PaymentMethod {
    const val CASH = "CASH"
    const val TRANSFER = "TRANSFER"

    fun label(method: String): String = if (method == CASH) "Efectivo" else "Transferencia"
}
