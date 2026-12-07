package com.ventas.synkapp.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Product>>

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun findByBarcode(barcode: String): Product?

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun findById(id: Long): Product?

    @Insert
    suspend fun insert(product: Product): Long

    @Update
    suspend fun update(product: Product)

    @Delete
    suspend fun delete(product: Product)

    /** Descuenta stock solo si alcanza. Devuelve cuántas filas cambió (0 = no alcanzaba). */
    @Query("UPDATE products SET stock = stock - :qty WHERE id = :id AND stock >= :qty")
    suspend fun decrementStock(id: Long, qty: Int): Int

    @Query("UPDATE products SET stock = stock + :qty WHERE id = :id")
    suspend fun incrementStock(id: Long, qty: Int): Int
}

@Dao
interface SaleDao {
    @Insert
    suspend fun insertSale(sale: Sale): Long

    @Insert
    suspend fun insertItems(items: List<SaleItem>)

    @Transaction
    @Query("SELECT * FROM sales WHERE timestamp >= :from ORDER BY timestamp DESC LIMIT 500")
    fun observeSince(from: Long): Flow<List<SaleWithItems>>

    @Query(
        "SELECT paymentMethod AS method, SUM(total) AS total, COUNT(*) AS count " +
            "FROM sales WHERE timestamp >= :from GROUP BY paymentMethod"
    )
    fun observeTotalsSince(from: Long): Flow<List<MethodTotal>>

    @Transaction
    @Query("SELECT * FROM sales WHERE id = :id")
    suspend fun findWithItems(id: Long): SaleWithItems?

    @Delete
    suspend fun deleteSale(sale: Sale)
}
