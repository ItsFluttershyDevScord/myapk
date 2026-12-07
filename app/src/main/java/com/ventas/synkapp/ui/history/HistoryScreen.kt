package com.ventas.synkapp.ui.history

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ventas.synkapp.data.AppDatabase
import com.ventas.synkapp.data.MethodTotal
import com.ventas.synkapp.data.PaymentMethod
import com.ventas.synkapp.data.Repository
import com.ventas.synkapp.data.SaleWithItems
import com.ventas.synkapp.util.Fmt
import java.util.Calendar
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HistoryRange(val label: String, private val daysBack: Int?) {
    TODAY("Hoy", 0),
    WEEK("7 días", 6),
    MONTH("30 días", 29),
    ALL("Todo", null);

    /** Milisegundos desde los que se cuentan las ventas (0 = desde siempre). */
    fun fromMillis(): Long {
        val back = daysBack ?: return 0L
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -back)
        }
        return cal.timeInMillis
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(AppDatabase.get(app))

    private val _range = MutableStateFlow(HistoryRange.TODAY)
    val range: StateFlow<HistoryRange> = _range

    val sales: StateFlow<List<SaleWithItems>> = _range
        .flatMapLatest { repo.sales.observeSince(it.fromMillis()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totals: StateFlow<List<MethodTotal>> = _range
        .flatMapLatest { repo.sales.observeTotalsSince(it.fromMillis()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setRange(r: HistoryRange) {
        _range.value = r
    }

    fun voidSale(saleId: Long) {
        viewModelScope.launch { repo.voidSale(saleId) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(vm: HistoryViewModel = viewModel()) {
    val range by vm.range.collectAsStateWithLifecycle()
    val sales by vm.sales.collectAsStateWithLifecycle()
    val totals by vm.totals.collectAsStateWithLifecycle()

    var expandedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var toVoid by remember { mutableStateOf<SaleWithItems?>(null) }

    val cash = totals.firstOrNull { it.method == PaymentMethod.CASH }
    val transfer = totals.firstOrNull { it.method == PaymentMethod.TRANSFER }
    val grandTotal = totals.sumOf { it.total }
    val salesCount = totals.sumOf { it.count }

    Scaffold(topBar = { TopAppBar(title = { Text("Ventas") }) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryRange.entries.forEach { r ->
                    FilterChip(
                        selected = range == r,
                        onClick = { vm.setRange(r) },
                        label = { Text(r.label) }
                    )
                }
            }

            // Resumen del período
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Total vendido ($salesCount ventas)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        Fmt.money(grandTotal),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Efectivo", style = MaterialTheme.typography.labelMedium)
                            Text(Fmt.money(cash?.total ?: 0L), fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                            Text("Transferencia", style = MaterialTheme.typography.labelMedium)
                            Text(Fmt.money(transfer?.total ?: 0L), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (sales.isEmpty()) {
                Text(
                    "No hay ventas en este período.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sales, key = { it.sale.id }) { sw ->
                        val expanded = expandedId == sw.sale.id
                        Card(
                            onClick = { expandedId = if (expanded) null else sw.sale.id },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(Fmt.date(sw.sale.timestamp), fontWeight = FontWeight.Bold)
                                        Text(
                                            PaymentMethod.label(sw.sale.paymentMethod),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        Fmt.money(sw.sale.total),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (expanded) {
                                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                    sw.items.forEach { item ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "${item.quantity} × ${item.productName}",
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(Fmt.money(item.unitPrice * item.quantity))
                                        }
                                    }
                                    TextButton(onClick = { toVoid = sw }) {
                                        Text("Anular venta", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    toVoid?.let { sw ->
        AlertDialog(
            onDismissRequest = { toVoid = null },
            title = { Text("¿Anular esta venta?") },
            text = {
                Text("Se borrará el registro de ${Fmt.money(sw.sale.total)} y los productos volverán al inventario.")
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.voidSale(sw.sale.id)
                    toVoid = null
                    expandedId = null
                }) { Text("Anular", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { toVoid = null }) { Text("Cancelar") }
            }
        )
    }
}
