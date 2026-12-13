package com.pedia.movil.ui.camarero

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pedia.movil.datos.Ajustes
import com.pedia.movil.datos.Destino
import com.pedia.movil.datos.eurosACentimos
import com.pedia.movil.datos.ItemPedido
import com.pedia.movil.datos.LineaCarrito
import com.pedia.movil.datos.Pedido
import com.pedia.movil.datos.Producto
import com.pedia.movil.datos.InfoAlergenos
import com.pedia.movil.datos.infoAlergenos
import com.pedia.movil.datos.ingredientesQuitables
import com.pedia.movil.datos.textoSin
import com.pedia.movil.ui.DialogoAlergenos
import com.pedia.movil.ui.QuitarIngredientes
import com.pedia.movil.ui.VentanaCompleta
import com.pedia.movil.ui.kiosco.AsistenteProducto
import com.pedia.movil.ui.kiosco.ModoAsistente
import com.pedia.movil.datos.ZonaMesas
import com.pedia.movil.ui.AvisoError
import com.pedia.movil.ui.AzulPedia
import com.pedia.movil.ui.AzulSuave
import com.pedia.movil.ui.DialogoConfirmar
import com.pedia.movil.ui.Etiqueta
import com.pedia.movil.ui.FondoOscuro
import com.pedia.movil.ui.Naranja
import com.pedia.movil.ui.NaranjaSuave
import com.pedia.movil.ui.Rojo
import com.pedia.movil.ui.SelectorCantidad
import com.pedia.movil.ui.Verde
import com.pedia.movil.ui.VerdeSuave
import com.pedia.movil.ui.euros
import com.pedia.movil.ui.minutosDesde
import com.pedia.movil.ui.textoEstado
import com.pedia.movil.ui.textoTiempo
import kotlinx.coroutines.delay

private const val SEGUNDOS_REFRESCO = 4L

@Composable
fun PantallaCamarero(ajustes: Ajustes, alAbrirAjustes: () -> Unit, alCambiarModo: () -> Unit) {
    val vm: CamareroVM = viewModel { CamareroVM(ajustes) }
    val avisos = remember { SnackbarHostState() }
    val ciclo = LocalLifecycleOwner.current.lifecycle

    // Cada vez que se abre la app (o se vuelve a ella) se piden de nuevo a PedIA la carta y las mesas de
    // cada zona: lo que se cambie en el TPV se ve sin tener que recargar a mano.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.cargarCarta() }

    // Las mesas se refrescan solas mientras la pantalla está encendida: así se ve al
    // momento lo que piden otros camareros o el propio TPV.
    LaunchedEffect(Unit) {
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.refrescarMesas()
                delay(SEGUNDOS_REFRESCO * 1000)
            }
        }
    }
    LaunchedEffect(vm.aviso) {
        vm.aviso?.let {
            avisos.showSnackbar(it)
            vm.aviso = null
        }
    }

    // Mientras se está eligiendo camarero se pide la lista a PedIA; si aún no hay conexión, se reintenta solo.
    LaunchedEffect(vm.eligiendoCamarero) {
        while (vm.eligiendoCamarero) {
            vm.cargarCamareros()
            if (vm.errorCamareros == null) break
            delay(3000)
        }
    }

    // El camarero elegido se recuerda hasta que se cierre la app o se cambie desde ella (también al cambiar de modo y volver).
    val mesa = vm.mesaAbierta
    when {
        vm.eligiendoCamarero -> PantallaElegirCamarero(vm, ajustes, alAbrirAjustes, alCambiarModo)
        mesa == null -> PantallaMesas(vm, ajustes, avisos, alAbrirAjustes, alCambiarModo)
        else -> PantallaComanda(vm, ajustes, mesa, avisos)
    }
}

// ---------- Mesas ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PantallaMesas(
    vm: CamareroVM,
    ajustes: Ajustes,
    avisos: SnackbarHostState,
    alAbrirAjustes: () -> Unit,
    alCambiarModo: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val carta = vm.carta
    val zonas = carta?.zonas ?: listOf(ZonaMesas("Mesas", "", 20))
    // Pedidos de mesas que no están en ninguna zona (números de antes de las zonas): se enseñan aparte para no perderlos.
    val conocidas = zonas.flatMap { it.mesas }.toSet()
    val otras = vm.pedidosPorMesa.keys.filter { it !in conocidas }.sorted()
    val pestanas = zonas.map { it.nombre to it.mesas } + if (otras.isNotEmpty()) listOf("Otras" to otras) else emptyList()
    val pestana = pestanas.indexOfFirst { it.first == vm.zonaElegida }.coerceAtLeast(0)

    Scaffold(
        snackbarHost = { SnackbarHost(avisos) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = FondoOscuro, titleContentColor = Color.White, actionIconContentColor = Color.White),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        // Tocar el nombre es lo más rápido para cambiar de camarero.
                        modifier = if (vm.camareros.isNotEmpty()) Modifier.clip(RoundedCornerShape(12.dp)).clickable { vm.cambiarDeCamarero() } else Modifier,
                    ) {
                        vm.camarero?.let { InsigniaCamarero(it.id, it.nombre, tamano = 32.dp); Spacer(Modifier.width(10.dp)) }
                        Column {
                            Text("Mesas", fontWeight = FontWeight.Bold)
                            Text(
                                listOfNotNull(carta?.nombreLocal, (vm.camarero?.nombre ?: ajustes.nombreCamarero).ifBlank { null }).joinToString(" · "),
                                fontSize = 14.sp,
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    PuntoConexion(vm.conectado)
                    Spacer(Modifier.width(8.dp))
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Menú") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (vm.camareros.isNotEmpty()) DropdownMenuItem(text = { Text("Cambiar de camarero") }, onClick = { menu = false; vm.cambiarDeCamarero() })
                            DropdownMenuItem(text = { Text("Recargar carta") }, onClick = { menu = false; vm.cargarCarta() })
                            DropdownMenuItem(text = { Text("Ajustes") }, onClick = { menu = false; alAbrirAjustes() })
                            DropdownMenuItem(text = { Text("Cambiar de modo") }, onClick = { menu = false; alCambiarModo() })
                        }
                    }
                },
            )
        },
    ) { relleno ->
        Column(Modifier.padding(relleno).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            vm.errorConexion?.let { Box(Modifier.padding(12.dp)) { AvisoError(it) } }
            vm.errorCarta?.let { if (carta == null) Box(Modifier.padding(12.dp)) { AvisoError(it, vm::cargarCarta) } }
            Leyenda(vm.pedidosPorMesa.keys.count { it in conocidas }, conocidas.size)
            vm.camarero?.let { yo ->
                val mias = vm.pedidosPorMesa.values.count { it.camareroId == yo.id }
                Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = vm.soloMias,
                        onClick = { vm.soloMias = !vm.soloMias },
                        label = { Text("Mis mesas ($mias)", fontSize = 15.sp) },
                    )
                    if (vm.soloMias) Text("  Se ocultan las mesas de otros camareros", fontSize = 13.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (pestanas.size > 1) {
                TabRow(selectedTabIndex = pestana, modifier = Modifier.padding(top = 8.dp)) {
                    pestanas.forEachIndexed { i, (nombre, mesas) ->
                        val ocupadas = mesas.count { it in vm.pedidosPorMesa }
                        Tab(
                            selected = i == pestana,
                            onClick = { vm.zonaElegida = nombre },
                            text = { Text(if (ocupadas > 0) "$nombre ($ocupadas)" else nombre, fontSize = 16.sp, maxLines = 1) },
                        )
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(130.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Con «Mis mesas» se ven las libres (para abrir una nueva) y las propias; las de otros se ocultan.
                val visibles = pestanas[pestana].second.filter { m -> !vm.soloMias || vm.pedidoDe(m)?.let(vm::esMia) != false }
                items(visibles, key = { it }) { mesa ->
                    val pedido = vm.pedidoDe(mesa)
                    TarjetaMesa(mesa, pedido, mia = pedido != null && vm.esMia(pedido), pedidos = vm.pedidosDe(mesa)) { vm.abrirMesa(mesa) }
                }
            }
        }
    }
}

@Composable
private fun PuntoConexion(conectado: Boolean?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(12.dp).clip(CircleShape).background(
                when (conectado) {
                    true -> Color(0xFF4ADE80)
                    false -> Color(0xFFF87171)
                    null -> Color.Gray
                }
            )
        )
        Spacer(Modifier.width(6.dp))
        Text(
            when (conectado) {
                true -> "PedIA"
                false -> "Sin conexión"
                null -> "…"
            },
            fontSize = 14.sp,
            color = Color.White,
        )
    }
}

@Composable
private fun Leyenda(ocupadas: Int, total: Int) {
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$ocupadas ocupadas · ${total - ocupadas} libres", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Etiqueta("Libre", MaterialTheme.colorScheme.surfaceVariant, Color.DarkGray)
        Spacer(Modifier.width(6.dp))
        Etiqueta("Ocupada", AzulSuave, AzulPedia)
        Spacer(Modifier.width(6.dp))
        Etiqueta("Listo", VerdeSuave, Verde)
    }
}

@Composable
private fun TarjetaMesa(mesa: String, pedido: Pedido?, mia: Boolean, pedidos: List<Pedido>, alPulsar: () -> Unit) {
    val listo = pedido?.estado == "listo"
    val (fondo, texto) = when {
        pedido == null -> Color.White to FondoOscuro
        listo -> Verde to Color.White
        else -> AzulPedia to Color.White
    }
    Card(
        onClick = alPulsar,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = fondo, contentColor = texto),
        elevation = CardDefaults.cardElevation(defaultElevation = if (pedido == null) 1.dp else 4.dp),
        modifier = Modifier.height(132.dp),
    ) {
        Box {
        // El camarero que cogió la comanda: su inicial y su color.
        if (pedido?.camareroNombre != null) {
            InsigniaCamarero(pedido.camareroId, pedido.camareroNombre, tamano = 30.dp, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp).fillMaxWidth()) {
            Text(if (mia) "Mesa · tuya" else "Mesa", fontSize = 14.sp, color = texto.copy(alpha = 0.7f))
            Text(mesa, fontSize = 34.sp, fontWeight = FontWeight.Black, lineHeight = 36.sp, maxLines = 1)
            if (pedido == null) {
                Text("Libre", fontSize = 14.sp, color = texto.copy(alpha = 0.5f))
            } else {
                Text(euros(pedidos.sumOf { it.total }), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                val minutos = minutosDesde(pedido.creadoEn)
                Text(
                    listOfNotNull(
                        if (pedidos.size > 1) "${pedidos.size} pedidos" else "${pedido.unidades} prod.",
                        minutos?.let(::textoTiempo),
                        if (pedido.pagado) "Pagada" else null,
                    ).joinToString(" · "),
                    fontSize = 13.sp,
                    color = texto.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        }
    }
}

// ---------- Comanda de una mesa ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PantallaComanda(vm: CamareroVM, ajustes: Ajustes, mesa: String, avisos: SnackbarHostState) {
    val pedido = vm.pedidoDe(mesa)
    var salirSinEnviar by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmar by remember { mutableStateOf<String?>(null) }
    var cambiarMesa by remember { mutableStateOf(false) }
    var pasarA by remember { mutableStateOf(false) }

    fun volver() {
        if (vm.hayAlgo) salirSinEnviar = true else vm.cerrarMesa()
    }
    BackHandler(onBack = ::volver)

    Scaffold(
        snackbarHost = { SnackbarHost(avisos) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FondoOscuro,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
                navigationIcon = { IconButton(onClick = ::volver) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Mesas") } },
                title = {
                    Column {
                        Text("Mesa $mesa", fontWeight = FontWeight.Bold)
                        Text(
                            if (vm.destino.paraLlevar) "Pedido nuevo para llevar: no ocupa la mesa"
                            else pedido?.let {
                                "Pedido nº ${it.numeroDia ?: it.id} · ${textoEstado(it.estado)}" + (if (it.pagado) " · Pagada" else "") +
                                    (it.camareroNombre?.let { c -> " · $c" } ?: "")
                            }
                                ?: "Mesa libre: nueva comanda",
                            fontSize = 14.sp,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                },
                actions = {
                    if (vm.ocupado) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    if (pedido != null) Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Opciones de la mesa") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (!pedido.pagado) {
                                DropdownMenuItem(text = { Text("Cobrar en efectivo") }, onClick = { menu = false; confirmar = "cobrar" })
                            }
                            DropdownMenuItem(text = { Text("Cambiar de mesa") }, onClick = { menu = false; cambiarMesa = true })
                            if (vm.camarero != null && !vm.esMia(pedido)) {
                                DropdownMenuItem(text = { Text("Coger esta comanda") }, onClick = { menu = false; vm.cogerComanda(pedido) })
                            }
                            if (vm.camareros.isNotEmpty()) {
                                DropdownMenuItem(text = { Text("Pasar a otro camarero") }, onClick = { menu = false; pasarA = true })
                            }
                        }
                    }
                },
            )
        },
    ) { relleno ->
        Column(Modifier.padding(relleno).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            BarraDestinos(vm)
            val pedidos = vm.pedidosDe(mesa)
            if (pedidos.size > 1 && vm.destino == Destino.NORMAL) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pedidos.forEach { p ->
                        FilterChip(
                            selected = p.id == pedido?.id,
                            onClick = { vm.pedidoElegido = p.id },
                            label = { Text((if (p.evento == "cumpleanos") "🎂 " else "") + "Pedido nº ${p.numeroDia ?: p.id} · ${euros(p.total)}", fontSize = 15.sp) },
                        )
                    }
                }
            }
            if (pedido != null && vm.destino == Destino.NORMAL) {
                BarraMesa(
                    pedido,
                    habilitada = !vm.ocupado,
                    alCerrarComanda = {
                        // Lo que aún no se ha enviado no saldría en el ticket final.
                        if (!vm.hayAlgo) confirmar = "cerrar"
                        else vm.aviso = "Primero envía a cocina lo apuntado o quítalo de la comanda"
                    },
                    alLiberar = { confirmar = "liberar" },
                )
            }
            var pestana by remember { mutableIntStateOf(0) }
            TabRow(selectedTabIndex = pestana) {
                Tab(pestana == 0, { pestana = 0 }, text = { Text("Carta", fontSize = 16.sp) })
                Tab(pestana == 1, { pestana = 1 }, text = {
                    val n = vm.nuevas.sumOf { it.cantidad } + vm.extras.size + (if (vm.cumple != null) 1 else 0)
                    Text(if (n > 0) "Comanda ($n)" else "Comanda", fontSize = 16.sp)
                })
            }
            Box(Modifier.weight(1f)) {
                if (pestana == 0) CartaFamilias(vm, ajustes, Modifier.fillMaxSize())
                else PanelComanda(vm, ajustes, mesa)
            }
            BarraEnviar(vm)
        }
    }

    VentanasPedido(vm, ajustes, mesa)

    if (salirSinEnviar) {
        DialogoConfirmar(
            titulo = "¿Salir sin enviar?",
            texto = "Hay productos apuntados que no se han mandado a cocina. Si sales, se pierden.",
            textoSi = "Salir sin enviar",
            peligroso = true,
            alConfirmar = { salirSinEnviar = false; vm.cerrarMesa() },
            alCancelar = { salirSinEnviar = false },
        )
    }
    if (pedido != null) when (confirmar) {
        "cobrar" -> DialogoConfirmar(
            titulo = "Cobrar mesa $mesa",
            texto = "Se marcará como cobrada en efectivo ${euros(pedido.total)} (igual que «Abrir caja» en PedIA).",
            textoSi = "Cobrado",
            alConfirmar = { confirmar = null; vm.cobrarEnEfectivo(pedido) },
            alCancelar = { confirmar = null },
        )
        "cerrar" -> DialogoConfirmar(
            titulo = "Cerrar comanda de la mesa $mesa",
            texto = "PedIA imprimirá el ticket con todos los artículos (${euros(pedido.total)}). En cocina no sale nada.",
            textoSi = "Cerrar comanda",
            alConfirmar = { confirmar = null; vm.cerrarComanda(pedido) },
            alCancelar = { confirmar = null },
        )
        "liberar" -> DialogoConfirmar(
            titulo = "Liberar mesa $mesa",
            texto = (if (vm.pedidosDe(mesa).size > 1) "Se quita de la mesa este pedido; el otro sigue en ella. " else "La mesa quedará libre. ") +
                (if (pedido.pagado) "" else "Aún no está cobrada (${euros(pedido.total)}). ") +
                "El pedido no se borra: sigue en PedIA.",
            textoSi = "Liberar",
            alConfirmar = { confirmar = null; vm.liberarMesa(pedido) },
            alCancelar = { confirmar = null },
        )
    }
    if (pasarA && pedido != null) {
        DialogoCamarero(
            titulo = "Comanda de la mesa $mesa para…",
            camareros = vm.camareros,
            actual = pedido.camareroId,
            alElegir = { c -> pasarA = false; vm.pasarComanda(pedido, c) },
            alCancelar = { pasarA = false },
        )
    }
    if (cambiarMesa && pedido != null) {
        DialogoCambiarMesa(
            actual = mesa,
            zonas = vm.carta?.zonas.orEmpty(),
            ocupadas = vm.pedidosPorMesa.keys,
            alElegir = { nueva -> cambiarMesa = false; vm.cambiarDeMesa(pedido, nueva) },
            alCancelar = { cambiarMesa = false },
        )
    }
}

/** Total de la mesa ocupada y sus botones de cerrar comanda y liberar, a la vista nada más abrirla. */
@Composable
private fun BarraMesa(pedido: Pedido, habilitada: Boolean, alCerrarComanda: () -> Unit, alLiberar: () -> Unit) {
    Surface(shadowElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(euros(pedido.total), fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
            OutlinedButton(
                onClick = alLiberar,
                enabled = habilitada,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) { Text("Liberar mesa", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = alCerrarComanda,
                enabled = habilitada,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) { Text("Cerrar comanda", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}

@Composable
private fun PanelComanda(vm: CamareroVM, ajustes: Ajustes, mesa: String) {
    // El pedido de la mesa al que se añade (solo en «Pedido normal»); en las demás pestañas es un pedido nuevo.
    val pedido = vm.pedidoAbierto()
    var vaciar by remember { mutableStateOf(false) }
    var itemElegido by remember { mutableStateOf<ItemPedido?>(null) }
    var lineaEditada by remember { mutableStateOf<LineaCarrito?>(null) }
    var itemEditado by remember { mutableStateOf<ItemPedido?>(null) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(
                    when (vm.destino) {
                        Destino.NORMAL -> "Pedido en curso"
                        Destino.DOMICILIO -> "Pedido a domicilio"
                        Destino.RECOGIDA -> "Pedido para recoger"
                        Destino.CUMPLEANOS -> "Pedido de cumpleaños"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
            }
            // Lo que solo se puede poner al crear el pedido.
            if (pedido == null) item { DatosDelPedido(vm, ajustes, mesa) }
            item {
                Text("Para enviar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Naranja)
            }
            if (vm.nuevas.isEmpty()) item {
                Text("Toca productos de la carta para apuntarlos.", color = Color.Gray)
            }
            items(vm.nuevas, key = { "n" + it.clave }) { linea ->
                FilaNueva(linea, alEditar = { lineaEditada = linea }, alCambiar = { vm.cambiarCantidad(linea.clave, it) })
            }
            items(vm.cargosDelPedido(), key = { "g" + it.id }) { FilaImporte(it.concepto, it.importe) }
            items(vm.extras, key = { "x" + it.clave }) { extra ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { FilaImporte("Extra: ${extra.concepto}", extra.importe) }
                    IconButton(onClick = { vm.extras.remove(extra) }) { Icon(Icons.Filled.Clear, "Quitar extra") }
                }
            }
            item { NuevoCosteExtra(vm) }
            if (vm.hayAlgo) item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilaImporte(if (pedido == null) "Total" else "Total por enviar", vm.totalNuevo(), destacada = true)
                    TextButton(onClick = { vaciar = true }) { Text("Cancelar pedido", color = Rojo) }
                }
            }
            if (pedido != null && pedido.items.isNotEmpty()) {
                item {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Ya en cocina", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(euros(pedido.total), fontWeight = FontWeight.Bold)
                    }
                }
                items(pedido.items, key = { "e" + it.id }) { item ->
                    Surface(
                        onClick = { itemElegido = item },
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${item.cantidad}×", fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.productoNombre ?: "Producto")
                                item.notas?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 13.sp, color = Color.Gray) }
                            }
                            Text(euros(item.precioUnitario * item.cantidad), color = Color.DarkGray)
                        }
                    }
                }
            }
        }
    }

    if (vaciar) DialogoConfirmar(
        titulo = "¿Cancelar el pedido?",
        texto = "Se borra todo lo que hay por enviar. Lo que ya está en cocina no se toca.",
        textoSi = "Cancelar pedido",
        peligroso = true,
        alConfirmar = { vaciar = false; vm.vaciarPedido() },
        alCancelar = { vaciar = false },
    )

    lineaEditada?.let { linea ->
        val carta = vm.carta
        if (linea.producto.tieneAsistente && carta != null) {
            // Se edita en el mismo carrusel con lo que ya estaba elegido: cambiar la bebida, quitar un ingrediente, un extra...
            VentanaCompleta(alCerrar = { lineaEditada = null }) {
                AsistenteProducto(
                    producto = linea.producto,
                    carta = carta,
                    api = ajustes.api(),
                    linea = linea,
                    modo = ModoAsistente.CAMARERO,
                    alGuardarSoloUna = { vm.editarLinea(linea.clave, it, soloUna = true); lineaEditada = null },
                    alTerminar = { principal, _ -> vm.editarLinea(linea.clave, principal, soloUna = false); lineaEditada = null },
                    alCerrar = { lineaEditada = null },
                )
            }
        } else {
            DialogoNota(
                nombre = linea.producto.nombre,
                notasIniciales = linea.notas,
                opciones = linea.producto.opciones,
                ingredientes = linea.producto.ingredientesQuitables,
                alergenos = infoAlergenos(linea.producto, carta, emptyList()),
                unidades = linea.cantidad,
                aviso = null,
                alGuardar = { notas, soloUna -> vm.editarNota(linea.clave, notas, soloUna); lineaEditada = null },
                alCancelar = { lineaEditada = null },
            )
        }
    }
    val editado = itemEditado
    if (editado != null && pedido != null) {
        val suyo = vm.carta?.productos?.firstOrNull { it.id == editado.productoId }
        DialogoNota(
            nombre = editado.productoNombre ?: "Producto",
            notasIniciales = editado.notas.orEmpty(),
            opciones = suyo?.opciones.orEmpty(),
            ingredientes = suyo?.ingredientesQuitables.orEmpty(),
            alergenos = suyo?.let { infoAlergenos(it, vm.carta, emptyList()) },
            unidades = 1,
            aviso = "Este producto ya está en cocina: el cambio se guarda en PedIA, pero no se vuelve a imprimir. Avisa a cocina.",
            alGuardar = { notas, _ -> vm.editarNotaEnviada(pedido, editado, notas); itemEditado = null },
            alCancelar = { itemEditado = null },
        )
    }

    val elegido = itemElegido
    if (elegido != null && pedido != null) {
        AlertDialog(
            onDismissRequest = { itemElegido = null },
            title = { Text("${elegido.cantidad}× ${elegido.productoNombre ?: "Producto"}") },
            text = { Text("Este producto ya está enviado a cocina. ¿Qué quieres hacer?") },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { itemElegido = null; itemEditado = elegido }) { Text("Editar") }
                    if (elegido.cantidad > 1) {
                        TextButton(onClick = { itemElegido = null; vm.quitarUnaEnviada(pedido, elegido) }) { Text("Quitar una unidad") }
                    }
                    TextButton(onClick = { itemElegido = null; vm.eliminarEnviada(pedido, elegido) }) { Text("Eliminar la línea", color = Rojo) }
                    TextButton(onClick = { itemElegido = null }) { Text("Cancelar") }
                }
            },
        )
    }
}

/** Mesa, avisador, alergias, cliente y cumpleaños: lo que PedIA pregunta según la pestaña. */
@Composable
private fun DatosDelPedido(vm: CamareroVM, ajustes: Ajustes, mesa: String) {
    val carta = vm.carta ?: return
    var avisador by remember { mutableStateOf(false) }
    var alergias by remember { mutableStateOf(false) }
    var cliente by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!vm.destino.paraLlevar) Text("Mesa $mesa", fontWeight = FontWeight.Bold)
        if (vm.destino == Destino.NORMAL && carta.mostrarAvisador && carta.avisadores > 0) {
            OutlinedButton(onClick = { avisador = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(vm.avisador?.let { "Avisador nº $it" } ?: "Avisador: sin elegir", fontSize = 16.sp)
            }
        }
        OutlinedButton(onClick = { alergias = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(
                if (vm.alergias.isEmpty()) "Alergias del cliente (opcional)" else "⚠ Alergias: ${textoAlergias(vm.alergias)}",
                fontSize = 16.sp,
                color = if (vm.alergias.isEmpty()) Color.Unspecified else Rojo,
            )
        }
        if (vm.destino.paraLlevar) {
            val d = vm.datosCliente
            Surface(onClick = { cliente = true }, color = AzulSuave, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(if (d.hayDatos) listOf(d.nombre, d.telefono).filter { it.isNotBlank() }.joinToString(" · ") else "Poner datos del cliente", fontWeight = FontWeight.Bold)
                    if (d.direccion.isNotBlank()) Text(d.direccion)
                    if (d.horaRecogida.isNotBlank()) Text("Recoge a las ${d.horaRecogida}")
                    if (d.enBarra) Text("Llevar en barra" + (d.avisador?.let { " · avisador nº $it" } ?: ""))
                }
            }
        }
        if (vm.destino == Destino.CUMPLEANOS) {
            val cumple = vm.cumple
            Surface(color = AzulSuave, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (cumple == null) {
                        Button(onClick = { vm.ventana = Ventana.CUMPLE }) { Text("Poner el cumpleaños") }
                    } else {
                        Text(cumple.texto, fontWeight = FontWeight.Bold)
                        lineasDeCumple(cumple.calculo, null).forEach { FilaImporte(it.concepto, it.importe) }
                        Row {
                            TextButton(onClick = { vm.ventana = Ventana.CUMPLE }) { Text("Editar") }
                            TextButton(onClick = { vm.ponerCumple(null) }) { Text("Quitar", color = Rojo) }
                        }
                    }
                }
            }
        }
    }
    if (avisador) DialogoAvisador(carta.avisadores, alElegir = { vm.elegirAvisador(it); avisador = false }, alCancelar = { avisador = false })
    if (alergias) DialogoAlergias(vm.alergias, { vm.alergias = it }, { alergias = false })
    if (cliente) VentanaCliente(
        vm, ajustes,
        textoAceptar = "Guardar",
        alAceptar = { vm.datosCliente = it; cliente = false },
        alCancelar = { cliente = false },
    )
}

/** «Coste extra»: un concepto y su importe, como en PedIA. */
@Composable
private fun NuevoCosteExtra(vm: CamareroVM) {
    var concepto by remember { mutableStateOf("") }
    var importe by remember { mutableStateOf("") }
    val centimos = eurosACentimos(importe)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = concepto,
            onValueChange = { concepto = it.take(80) },
            label = { Text("Coste extra", maxLines = 1) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = importe,
            onValueChange = { importe = it.take(8) },
            label = { Text("€") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.width(86.dp),
        )
        OutlinedButton(
            onClick = { vm.anadirExtra(concepto, centimos!!); concepto = ""; importe = "" },
            enabled = concepto.isNotBlank() && centimos != null && centimos > 0,
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) { Text("Extra") }
    }
}

@Composable
private fun FilaNueva(linea: LineaCarrito, alEditar: () -> Unit, alCambiar: (Int) -> Unit) {
    Surface(color = NaranjaSuave, shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(linea.producto.nombre, fontWeight = FontWeight.Bold)
                if (linea.detalle.isNotBlank()) Text(linea.detalle, fontSize = 13.sp, color = Color.DarkGray)
                Text(euros(linea.subtotal), fontSize = 13.sp, color = Color.DarkGray)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = alEditar,
                modifier = Modifier.heightIn(min = 44.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) { Text("Editar", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(8.dp))
            SelectorCantidad(linea.cantidad, { alCambiar(it - linea.cantidad) }, minimo = 0, tamano = 40.dp)
        }
    }
}

/**
 * Lo que pide el cliente en un producto, con sus palabras: «sin pan» aunque en la carta de PedIA no exista.
 * Las opciones del producto, si tiene, son atajos que añaden o quitan su texto.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogoNota(
    nombre: String,
    notasIniciales: String,
    opciones: List<String>,
    /** Lo que se puede quitar del producto: al tocarlo se anota "sin <ingrediente>". */
    ingredientes: List<String>,
    /** Lo que lleva y sus alérgenos, para el botón "Ver alérgenos" (null = no se sabe). */
    alergenos: InfoAlergenos?,
    unidades: Int,
    aviso: String?,
    alGuardar: (notas: String, soloUna: Boolean) -> Unit,
    alCancelar: () -> Unit,
) {
    var texto by remember { mutableStateOf(notasIniciales) }
    var verAlergenos by remember { mutableStateOf(false) }
    val partes = texto.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text(nombre) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                aviso?.let { Text(it, color = Naranja, fontSize = 14.sp) }
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it.take(200) },
                    label = { Text("Qué pide el cliente") },
                    placeholder = { Text("Sin pan, sin cebolla, poco hecha…") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (ingredientes.isNotEmpty()) {
                    QuitarIngredientes(
                        ingredientes = ingredientes,
                        quitado = { ing -> partes.any { it.equals(textoSin(ing), ignoreCase = true) } },
                        alPulsar = { ing ->
                            val sin = textoSin(ing)
                            val puesto = partes.any { it.equals(sin, ignoreCase = true) }
                            texto = (if (puesto) partes.filterNot { it.equals(sin, ignoreCase = true) } else partes + sin).joinToString(", ")
                        },
                    )
                }
                if (alergenos != null) {
                    OutlinedButton(onClick = { verAlergenos = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Ver alérgenos e ingredientes", fontWeight = FontWeight.Bold)
                    }
                }
                if (opciones.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        opciones.forEach { opcion ->
                            val marcada = partes.any { it.equals(opcion, ignoreCase = true) }
                            FilterChip(
                                selected = marcada,
                                onClick = {
                                    texto = (if (marcada) partes.filterNot { it.equals(opcion, ignoreCase = true) } else partes + opcion)
                                        .joinToString(", ")
                                },
                                label = { Text(opcion, fontSize = 14.sp) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (unidades > 1) {
                    Button(onClick = { alGuardar(texto, true) }) { Text("Guardar solo en 1 de las $unidades") }
                    OutlinedButton(onClick = { alGuardar(texto, false) }) { Text("Guardar en las $unidades") }
                } else {
                    Button(onClick = { alGuardar(texto, false) }) { Text("Guardar") }
                }
                TextButton(onClick = alCancelar) { Text("Cancelar") }
            }
        },
    )
    if (verAlergenos && alergenos != null) DialogoAlergenos(nombre, alergenos) { verAlergenos = false }
}

@Composable
private fun BarraEnviar(vm: CamareroVM) {
    val unidades = vm.nuevas.sumOf { it.cantidad }
    Surface(shadowElevation = 8.dp) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        unidades > 0 -> "$unidades por enviar"
                        vm.hayAlgo -> "Por enviar"
                        else -> "Nada por enviar"
                    },
                    fontWeight = FontWeight.Medium,
                )
                if (vm.hayAlgo) Text(euros(vm.totalNuevo()), color = Color.Gray)
            }
            Button(
                onClick = vm::aceptarPedido,
                enabled = vm.hayAlgo && !vm.enviando,
                colors = ButtonDefaults.buttonColors(containerColor = Verde),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.heightIn(min = 60.dp),
                contentPadding = PaddingValues(horizontal = 24.dp),
            ) {
                if (vm.enviando) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                else Text(if (vm.destino == Destino.NORMAL) "ENVIAR A COCINA" else "ACEPTAR PEDIDO", fontWeight = FontWeight.Black, fontSize = 18.sp)
            }
        }
    }
}

/** Pasar el pedido a otra mesa: se toca una de las mesas libres de cada zona. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogoCambiarMesa(actual: String, zonas: List<ZonaMesas>, ocupadas: Set<String>, alElegir: (String) -> Unit, alCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text("Pasar la mesa $actual a…") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                zonas.forEach { zona ->
                    val libres = zona.mesas.filter { it != actual && it !in ocupadas }
                    Text(zona.nombre, fontWeight = FontWeight.Bold)
                    if (libres.isEmpty()) {
                        Text("No hay mesas libres", color = Color.Gray, fontSize = 14.sp)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            libres.forEach { mesa ->
                                OutlinedButton(
                                    onClick = { alElegir(mesa) },
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                ) { Text(mesa, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCancelar) { Text("Cancelar") } },
    )
}
