package com.ventas.synkapp.data

import androidx.room.withTransaction

data class CartLine(val product: Product, val quantity: Int)

class InsufficientStockException(val productName: String) : Exception("Sin stock: $productName")

class Repository(private val db: AppDatabase) {
    val products: ProductDao = db.productDao()
    val sales: SaleDao = db.saleDao()

    /**
     * Registra la venta y descuenta el stock en una sola operación:
     * si algo falla (por ejemplo no alcanza el stock), no se guarda nada.
     */
    suspend fun completeSale(lines: List<CartLine>, method: String): Long =
        db.withTransaction {
            // Se vuelve a leer cada producto para cobrar el precio y nombre actuales
            val current = lines.map { line ->
                val fresh = products.findById(line.product.id)
                    ?: throw InsufficientStockException(line.product.name)
                CartLine(fresh, line.quantity)
            }
            val total = current.sumOf { it.product.price * it.quantity }
            val saleId = sales.insertSale(
                Sale(timestamp = System.currentTimeMillis(), paymentMethod = method, total = total)
            )
            for (line in current) {
                val changed = products.decrementStock(line.product.id, line.quantity)
                if (changed == 0) throw InsufficientStockException(line.product.name)
            }
            sales.insertItems(
                current.map {
                    SaleItem(
                        saleId = saleId,
                        productId = it.product.id,
                        productName = it.product.name,
                        unitPrice = it.product.price,
                        quantity = it.quantity
                    )
                }
            )
            saleId
        }

    /** Anula una venta: devuelve los productos al inventario y borra el registro. */
    suspend fun voidSale(saleId: Long) {
        db.withTransaction {
            val sale = sales.findWithItems(saleId)
            if (sale != null) {
                sale.items.forEach { item ->
                    item.productId?.let { products.incrementStock(it, item.quantity) }
                }
                sales.deleteSale(sale.sale)
            }
        }
    }
}
