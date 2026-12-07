package com.ventas.synkapp.ui.product

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ventas.synkapp.data.AppDatabase
import com.ventas.synkapp.data.Product
import com.ventas.synkapp.data.Repository
import com.ventas.synkapp.ui.BarcodeScannerView
import com.ventas.synkapp.ui.ProductImage
import com.ventas.synkapp.ui.rememberCameraPermission
import com.ventas.synkapp.util.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProductFormState(
    val id: Long = 0,
    val barcode: String = "",
    val name: String = "",
    val description: String = "",
    val price: String = "",
    val stock: String = "",
    val imagePath: String? = null,
    val loaded: Boolean = false,
    val error: String? = null
)

class ProductFormViewModel(private val app: Application) : AndroidViewModel(app) {
    private val repo = Repository(AppDatabase.get(app))
    private val _state = MutableStateFlow(ProductFormState())
    val state: StateFlow<ProductFormState> = _state.asStateFlow()

    private var original: Product? = null
    private var initialized = false
    private var saving = false
    private var finished = false // true si se guardó o eliminó el producto

    override fun onCleared() {
        // Si se sale del formulario sin guardar, se borra la foto nueva que quedó suelta
        if (!finished) {
            val current = _state.value.imagePath
            if (current != null && current != original?.imagePath) ImageStore.delete(current)
        }
        super.onCleared()
    }

    fun load(id: Long) {
        if (initialized) return
        initialized = true
        if (id == 0L) {
            _state.value = ProductFormState(loaded = true)
            return
        }
        viewModelScope.launch {
            val p = repo.products.findById(id)
            original = p
            _state.value = if (p != null) {
                ProductFormState(
                    id = p.id,
                    barcode = p.barcode,
                    name = p.name,
                    description = p.description,
                    price = p.price.toString(),
                    stock = p.stock.toString(),
                    imagePath = p.imagePath,
                    loaded = true
                )
            } else {
                ProductFormState(loaded = true)
            }
        }
    }

    fun onName(v: String) = _state.update { it.copy(name = v, error = null) }
    fun onBarcode(v: String) = _state.update { it.copy(barcode = v.trim(), error = null) }
    fun onDescription(v: String) = _state.update { it.copy(description = v, error = null) }
    fun onPrice(v: String) =
        _state.update { it.copy(price = v.filter(Char::isDigit).take(9), error = null) }
    fun onStock(v: String) =
        _state.update { it.copy(stock = v.filter(Char::isDigit).take(6), error = null) }

    fun setImageFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val path = ImageStore.saveFromUri(app, uri)
            if (path != null) {
                val old = _state.value.imagePath
                _state.update { it.copy(imagePath = path, error = null) }
                if (old != null && old != original?.imagePath) ImageStore.delete(old)
            } else {
                _state.update { it.copy(error = "No se pudo cargar la imagen") }
            }
        }
    }

    fun removeImage() {
        val old = _state.value.imagePath
        _state.update { it.copy(imagePath = null) }
        if (old != null && old != original?.imagePath) ImageStore.delete(old)
    }

    fun save(onSaved: () -> Unit) {
        if (saving) return
        val s = _state.value
        val name = s.name.trim()
        val code = s.barcode.trim()
        val price = s.price.toLongOrNull()
        val stock = if (s.stock.isBlank()) 0 else s.stock.toIntOrNull()

        val error = when {
            name.isEmpty() -> "Escribe el nombre del producto"
            code.isEmpty() -> "Escribe o escanea el código de barras"
            price == null -> "Escribe el precio"
            stock == null -> "El stock no es válido"
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(error = error) }
            return
        }

        saving = true
        viewModelScope.launch {
            try {
                val existing = repo.products.findByBarcode(code)
                if (existing != null && existing.id != s.id) {
                    _state.update { it.copy(error = "Ese código ya pertenece a «${existing.name}»") }
                    return@launch
                }
                val product = Product(
                    id = s.id,
                    barcode = code,
                    name = name,
                    description = s.description.trim(),
                    price = price!!,
                    stock = stock!!,
                    imagePath = s.imagePath,
                    createdAt = original?.createdAt ?: System.currentTimeMillis()
                )
                if (s.id == 0L) repo.products.insert(product) else repo.products.update(product)

                val oldImage = original?.imagePath
                if (oldImage != null && oldImage != s.imagePath) ImageStore.delete(oldImage)
                finished = true
                onSaved()
            } catch (e: SQLiteConstraintException) {
                _state.update { it.copy(error = "Ese código de barras ya existe") }
            } catch (e: Exception) {
                _state.update { it.copy(error = "No se pudo guardar el producto") }
            } finally {
                saving = false
            }
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val product = original ?: return
        viewModelScope.launch {
            repo.products.delete(product)
            ImageStore.delete(product.imagePath)
            if (_state.value.imagePath != product.imagePath) ImageStore.delete(_state.value.imagePath)
            finished = true
            onDeleted()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductFormScreen(
    productId: Long,
    onDone: () -> Unit,
    vm: ProductFormViewModel = viewModel()
) {
    LaunchedEffect(productId) { vm.load(productId) }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showDelete by remember { mutableStateOf(false) }
    var showScanner by rememberSaveable { mutableStateOf(false) }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.setImageFromUri(uri)
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) vm.setImageFromUri(uri)
        pendingCameraUri = null
    }
    fun launchCamera() {
        val uri = ImageStore.newCameraUri(context)
        pendingCameraUri = uri
        takePicture.launch(uri)
    }
    // Tomar la foto con la cámara requiere el permiso porque la app lo declara
    val photoPermission = rememberCameraPermission { granted -> if (granted) launchCamera() }
    val scanPermission = rememberCameraPermission { granted -> if (granted) showScanner = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (productId == 0L) "Nuevo producto" else "Editar producto") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (productId != 0L) {
                        IconButton(onClick = { showDelete = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar producto")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (!s.loaded) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Foto referencial
            ProductImage(
                path = s.imagePath,
                modifier = Modifier
                    .size(160.dp)
                    .align(Alignment.CenterHorizontally)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                OutlinedButton(onClick = {
                    if (photoPermission.granted) launchCamera() else photoPermission.request()
                }) { Text("Cámara") }
                OutlinedButton(onClick = { gallery.launch("image/*") }) { Text("Galería") }
                if (s.imagePath != null) {
                    TextButton(onClick = vm::removeImage) { Text("Quitar") }
                }
            }

            OutlinedTextField(
                value = s.name,
                onValueChange = vm::onName,
                label = { Text("Nombre del producto") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = s.barcode,
                onValueChange = vm::onBarcode,
                label = { Text("Código de barras") },
                singleLine = true,
                trailingIcon = {
                    TextButton(onClick = {
                        if (scanPermission.granted) showScanner = true else scanPermission.request()
                    }) { Text("Escanear") }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = s.price,
                    onValueChange = vm::onPrice,
                    label = { Text("Precio ($)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = s.stock,
                    onValueChange = vm::onStock,
                    label = { Text("Stock (cantidad)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = s.description,
                onValueChange = vm::onDescription,
                label = { Text("Descripción (opcional)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            s.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }

            Button(
                onClick = { vm.save(onDone) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Guardar") }
        }
    }

    if (showScanner) {
        Dialog(
            onDismissRequest = { showScanner = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(modifier = Modifier.fillMaxWidth(0.94f)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Apunta al código de barras", style = MaterialTheme.typography.titleMedium)
                    BarcodeScannerView(
                        modifier = Modifier
                            .padding(vertical = 12.dp)
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(12.dp))
                    ) { code ->
                        vm.onBarcode(code)
                        showScanner = false
                    }
                    TextButton(
                        onClick = { showScanner = false },
                        modifier = Modifier.align(Alignment.End)
                    ) { Text("Cancelar") }
                }
            }
        }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("¿Eliminar producto?") },
            text = { Text("Se borrará «${s.name}» del inventario. Las ventas ya registradas no cambian.") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    vm.delete(onDone)
                }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("Cancelar") }
            }
        )
    }
}
