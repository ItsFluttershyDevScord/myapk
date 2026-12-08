package com.ventas.synkapp.ui.sell

import android.app.Application
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ventas.synkapp.data.AppDatabase
import com.ventas.synkapp.data.CartLine
import com.ventas.synkapp.data.InsufficientStockException
import com.ventas.synkapp.data.PaymentMethod
import com.ventas.synkapp.data.Product
import com.ventas.synkapp.data.Repository
import com.ventas.synkapp.ui.BarcodeScannerView
import com.ventas.synkapp.ui.rememberCameraPermission
import com.ventas.synkapp.util.Fmt
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SellViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(AppDatabase.get(app))

    private val _cart = MutableStateFlow<List<CartLine>>(emptyList())
    val cart: StateFlow<List<CartLine>> = _cart.asStateFlow()

    private val _method = MutableStateFlow<String?>(null)
    val method: StateFlow<String?> = _method.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    // Lista de productos para vender sin escanear (con buscador)
    val query = MutableStateFlow("")

    val products: StateFlow<List<Product>> =
        combine(repo.products.observeAll(), query) { list, q ->
            val t = q.trim()
            if (t.isEmpty()) list
            else list.filter { it.name.contains(t, ignoreCase = true) || it.barcode.contains(t) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var lastCode: String? = null
    private var lastSeen = 0L
    private var checkingOut = false

    private fun say(text: String) {
        _messages.tryEmit(text)
    }

    fun selectMethod(m: String) {
        _method.value = m
    }

    /**
     * Se llama cada vez que la cámara ve un código. Si el mismo código sigue frente a la cámara
     * se cuenta una sola vez; para agregar otra unidad hay que alejarlo un momento o usar el botón +.
     */
    fun onBarcode(code: String) {
        if (checkingOut) return // no agregar nada mientras se guarda la venta
        val now = SystemClock.elapsedRealtime()
        val repeated = code == lastCode && now - lastSeen < 1500
        lastCode = code
        lastSeen = now
        if (repeated) return

        viewModelScope.launch {
            val product = repo.products.findByBarcode(code)
            if (product == null) {
                say("El código $code no está en el inventario")
            } else {
                addProduct(product)
            }
        }
    }

    /** Suma una unidad desde la lista de productos (sin escanear). */
    fun addManual(product: Product) {
        if (checkingOut) return
        addProduct(product, announce = false)
    }

    private fun addProduct(product: Product, announce: Boolean = true) {
        val inCart = _cart.value.firstOrNull { it.product.id == product.id }?.quantity ?: 0
        if (inCart + 1 > product.stock) {
            say(
                if (product.stock <= 0) "«${product.name}» está agotado"
                else "No hay más stock de «${product.name}»"
            )
            return
        }
        _cart.update { list ->
            if (inCart == 0) list + CartLine(product, 1)
            else list.map { if (it.product.id == product.id) CartLine(product, inCart + 1) else it }
        }
        if (announce) say("Agregado: ${product.name}")
    }

    fun increment(productId: Long) {
        val line = _cart.value.firstOrNull { it.product.id == productId } ?: return
        if (line.quantity + 1 > line.product.stock) {
            say("No hay más stock de «${line.product.name}»")
            return
        }
        _cart.update { list ->
            list.map { if (it.product.id == productId) CartLine(it.product, it.quantity + 1) else it }
        }
    }

    fun decrement(productId: Long) {
        _cart.update { list ->
            list.mapNotNull {
                when {
                    it.product.id != productId -> it
                    it.quantity <= 1 -> null
                    else -> CartLine(it.product, it.quantity - 1)
                }
            }
        }
    }

    fun clear() {
        _cart.value = emptyList()
        _method.value = null
    }

    fun checkout() {
        val method = _method.value ?: return
        val lines = _cart.value
        if (lines.isEmpty() || checkingOut) return
        checkingOut = true
        viewModelScope.launch {
            try {
                repo.completeSale(lines, method)
                _cart.value = emptyList()
                _method.value = null
                say("Venta registrada")
            } catch (e: InsufficientStockException) {
                say("No alcanza el stock de «${e.productName}». Revisa el carrito.")
            } catch (e: Exception) {
                say("No se pudo guardar la venta, intenta de nuevo")
            } finally {
                checkingOut = false
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellScreen(vm: SellViewModel = viewModel()) {
    val cart by vm.cart.collectAsStateWithLifecycle()
    val method by vm.method.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val cameraPermission = rememberCameraPermission()
    var torch by rememberSaveable { mutableStateOf(false) }
    var showManual by rememberSaveable { mutableStateOf(false) }
    val products by vm.products.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (!cameraPermission.granted) cameraPermission.request()
    }

    LaunchedEffect(Unit) {
        vm.messages.collect { text ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            snackbar.currentSnackbarData?.dismiss()
            scope.launch { snackbar.showSnackbar(text) }
        }
    }

    val total = cart.sumOf { it.product.price * it.quantity }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Vender") },
                actions = {
                    if (cart.isNotEmpty()) {
                        TextButton(onClick = vm::clear) { Text("Vaciar") }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // Cámara
            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                if (cameraPermission.granted) {
                    BarcodeScannerView(
                        modifier = Modifier.fillMaxSize(),
                        torchOn = torch,
                        onBarcode = vm::onBarcode
                    )
                    TextButton(
                        onClick = { torch = !torch },
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) { Text(if (torch) "Apagar linterna" else "Linterna") }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Se necesita permiso de cámara para escanear.\n" +
                                "Si no aparece la ventana, actívalo en Ajustes > Aplicaciones > Synk Ventas > Permisos.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        TextButton(onClick = cameraPermission.request) { Text("Dar permiso") }
                    }
                }
            }

            // Vender sin escanear
            OutlinedButton(
                onClick = { showManual = true },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
            ) { Text("Agregar sin escanear") }

            if (showManual) {
                ManualAddDialog(
                    products = products,
                    cart = cart,
                    query = query,
                    onQuery = { vm.query.value = it },
                    onAdd = vm::addManual,
                    onRemove = vm::decrement,
                    onClose = {
                        showManual = false
                        vm.query.value = ""
                    }
                )
            }

            // Carrito
            if (cart.isEmpty()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Escanea un producto para agregarlo a la venta",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 16.dp
                    )
                ) {
                    items(cart, key = { it.product.id }) { line ->
                        CartRow(
                            line = line,
                            onMinus = { vm.decrement(line.product.id) },
                            onPlus = { vm.increment(line.product.id) }
                        )
                    }
                }
            }

            // Cobro
            Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Total", style = MaterialTheme.typography.titleMedium)
                        Text(
                            Fmt.money(total),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = method == PaymentMethod.CASH,
                            onClick = { vm.selectMethod(PaymentMethod.CASH) },
                            label = { Text("Efectivo") }
                        )
                        FilterChip(
                            selected = method == PaymentMethod.TRANSFER,
                            onClick = { vm.selectMethod(PaymentMethod.TRANSFER) },
                            label = { Text("Transferencia") }
                        )
                    }
                    Button(
                        onClick = vm::checkout,
                        enabled = cart.isNotEmpty() && method != null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when {
                                cart.isEmpty() -> "Confirmar venta"
                                method == null -> "Elige cómo pagó el cliente"
                                else -> "Confirmar venta · ${Fmt.money(total)}"
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Lista de productos con buscador para agregar a la venta sin escanear, eligiendo la cantidad con + y −. */
@Composable
private fun ManualAddDialog(
    products: List<Product>,
    cart: List<CartLine>,
    query: String,
    onQuery: (String) -> Unit,
    onAdd: (Product) -> Unit,
    onRemove: (Long) -> Unit,
    onClose: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.85f)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Agregar sin escanear", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    placeholder = { Text("Buscar producto") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )

                if (products.isEmpty()) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "No se encontró ningún producto",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(Modifier.weight(1f)) {
                        items(products, key = { it.id }) { p ->
                            val qty = cart.firstOrNull { it.product.id == p.id }?.quantity ?: 0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        p.name,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (p.stock <= 0) "Agotado"
                                        else "${Fmt.money(p.price)} · stock ${p.stock}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (p.stock <= 0) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (qty > 0) {
                                    IconButton(onClick = { onRemove(p.id) }) {
                                        Text("−", fontSize = 22.sp)
                                    }
                                    Text("$qty", fontWeight = FontWeight.Bold)
                                }
                                IconButton(onClick = { onAdd(p) }, enabled = qty < p.stock) {
                                    Icon(Icons.Default.Add, contentDescription = "Sumar uno")
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }

                Button(
                    onClick = onClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Text(
                        if (cart.isEmpty()) "Cerrar"
                        else "Listo · ${cart.sumOf { it.quantity }} en la venta"
                    )
                }
            }
        }
    }
}

@Composable
private fun CartRow(line: CartLine, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                line.product.name,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${Fmt.money(line.product.price)} c/u",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onMinus) { Text("−", fontSize = 22.sp) }
        Text("${line.quantity}", fontWeight = FontWeight.Bold)
        IconButton(onClick = onPlus) { Icon(Icons.Default.Add, contentDescription = "Sumar uno") }
        Text(
            Fmt.money(line.product.price * line.quantity),
            textAlign = TextAlign.End,
            modifier = Modifier.width(84.dp)
        )
    }
}
