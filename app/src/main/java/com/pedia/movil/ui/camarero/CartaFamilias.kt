package com.pedia.movil.ui.camarero

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedia.movil.R
import com.pedia.movil.datos.Ajustes
import com.pedia.movil.datos.Carta
import com.pedia.movil.datos.Categoria
import com.pedia.movil.datos.LineaCarrito
import com.pedia.movil.datos.PediaApi
import com.pedia.movil.datos.Producto
import com.pedia.movil.datos.Subfamilia
import com.pedia.movil.datos.claveTexto
import com.pedia.movil.ui.AvisoError
import com.pedia.movil.ui.AzulPedia
import com.pedia.movil.ui.DialogoProducto
import com.pedia.movil.ui.FondoOscuro
import com.pedia.movil.ui.FotoProducto
import com.pedia.movil.ui.VentanaCompleta
import com.pedia.movil.ui.euros
import com.pedia.movil.ui.kiosco.AsistenteProducto
import com.pedia.movil.ui.kiosco.ModoAsistente
import com.pedia.movil.ui.kiosco.iconoCategoria

// La carta del camarero, ordenada como «Nuevo pedido» de PedIA: primero las familias; dentro de una familia, sus
// subfamilias y los productos sueltos; dentro de una subfamilia, sus productos. Los productos con el mismo
// «grupo_barra» salen juntos en una carpeta. El buscador busca en todas las familias.

/** Lo que se ve en una rejilla de productos: un producto suelto o una carpeta de variantes. */
private sealed interface Ficha {
    class Suelto(val producto: Producto) : Ficha
    class Carpeta(val clave: String, val nombre: String, val variantes: List<Producto>) : Ficha
}

private fun fichas(productos: List<Producto>): List<Ficha> {
    fun claveDe(p: Producto) = p.grupoBarra?.let(::claveTexto).orEmpty()
    val grupos = productos.filter { claveDe(it).isNotEmpty() }.groupBy(::claveDe).filterValues { it.size >= 2 }
    val puestas = mutableSetOf<String>()
    return productos.mapNotNull { p ->
        val clave = claveDe(p)
        val variantes = grupos[clave]
        when {
            variantes == null -> Ficha.Suelto(p)
            puestas.add(clave) -> Ficha.Carpeta(clave, variantes.first().grupoBarra.orEmpty().trim(), variantes)
            else -> null
        }
    }
}

/** Las subfamilias de [familia] que tienen algo, con sus productos, y los productos que no están en ninguna. */
private fun repartir(familia: Categoria, productos: List<Producto>): Pair<List<Pair<Subfamilia, List<Producto>>>, List<Producto>> {
    val conProductos = familia.subfamilias
        .map { s -> s to productos.filter { it.subfamiliaId == s.id } }
        .filter { it.second.isNotEmpty() }
    val dentro = conProductos.map { it.first.id }.toSet()
    return conProductos to productos.filter { it.subfamiliaId !in dentro }
}

/** El color de la ficha de PedIA («#rrggbb»), o null. */
private fun colorDe(hex: String?): Color? {
    val t = hex?.trim()?.removePrefix("#") ?: return null
    if (t.length != 6) return null
    return t.toLongOrNull(16)?.let { Color(0xFF000000L or it) }
}

/** Letra oscura sobre colores claros y blanca sobre los oscuros, igual que PedIA. */
private fun textoSobre(color: Color): Color {
    val brillo = (color.red * 255 * 299 + color.green * 255 * 587 + color.blue * 255 * 114) / 1000
    return if (brillo >= 160) Color(0xFF1A1A1A) else Color.White
}

/** PedIA usa espacios «duros» en algunos nombres: aquí se parten como los demás. */
private fun limpio(nombre: String) = nombre.replace(' ', ' ')

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CartaFamilias(vm: CamareroVM, ajustes: Ajustes, modifier: Modifier) {
    val carta = vm.carta
    if (carta == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            vm.errorCarta?.let { Box(Modifier.padding(16.dp)) { AvisoError(it, vm::cargarCarta) } } ?: CircularProgressIndicator()
        }
        return
    }
    var busqueda by remember { mutableStateOf("") }
    // Con algo que elegir, quitar o añadir se abre el carrusel paso a paso; el resto, un cuadro con la nota.
    var carrusel by remember { mutableStateOf<Producto?>(null) }
    var detalle by remember { mutableStateOf<Producto?>(null) }
    var libre by remember { mutableStateOf<Producto?>(null) }
    val vibrar = LocalHapticFeedback.current
    val api = remember(ajustes.urlBase) { ajustes.api() }

    val familias = carta.categorias.filter { c -> carta.productos.any { it.categoriaId == c.id } }
    val familia = familias.firstOrNull { it.id == vm.familia }
    val delaFamilia = familia?.let { carta.productosDe(it.id) }.orEmpty()
    val (subfamilias, sueltos) = familia?.let { repartir(it, delaFamilia) } ?: (emptyList<Pair<Subfamilia, List<Producto>>>() to emptyList())
    val subfamilia = subfamilias.firstOrNull { it.first.id == vm.subfamilia }
    val enSubfamilia = subfamilia?.second
    val buscando = busqueda.isNotBlank()

    fun pulsar(producto: Producto, largo: Boolean) {
        vibrar.performHapticFeedback(if (largo) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        when {
            // El artículo de precio libre pide primero qué es y cuánto cuesta.
            producto.precioLibre -> libre = producto
            // Un menú hay que elegirlo (bebida, patatas...): abre su ficha.
            producto.tieneAsistente -> carrusel = producto
            largo -> detalle = producto
            else -> vm.anadir(producto)
        }
    }

    fun abrirFamilia(f: Categoria) {
        val suyos = carta.productosDe(f.id)
        val unico = suyos.singleOrNull()
        // Como PedIA: una familia con un solo producto lo añade directamente.
        if (unico != null && unico.estaDisponible) pulsar(unico, largo = false)
        else {
            vm.familia = f.id
            vm.subfamilia = null
            vm.carpeta = null
        }
    }

    fun atras() {
        when {
            busqueda.isNotEmpty() -> busqueda = ""
            vm.carpeta != null -> vm.carpeta = null
            vm.subfamilia != null -> vm.subfamilia = null
            else -> vm.familia = null
        }
    }
    BackHandler(enabled = buscando || vm.familia != null, onBack = ::atras)

    val productosVisibles = when {
        buscando -> carta.productos.filter { claveTexto(it.nombre).contains(claveTexto(busqueda)) }
        enSubfamilia != null -> enSubfamilia
        familia != null -> sueltos
        else -> emptyList()
    }
    // Al buscar se ven los productos uno a uno; si no, las variantes van en su carpeta.
    val todas = if (buscando) productosVisibles.map { Ficha.Suelto(it) } else fichas(productosVisibles)
    val carpeta = todas.filterIsInstance<Ficha.Carpeta>().firstOrNull { it.clave == vm.carpeta }

    Column(modifier) {
        OutlinedTextField(
            value = busqueda,
            onValueChange = { busqueda = it },
            placeholder = { Text("Buscar producto…") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (busqueda.isNotEmpty()) IconButton(onClick = { busqueda = "" }) { Icon(Icons.Filled.Clear, "Borrar") } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
        )

        if (!buscando && familia != null) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = ::atras, contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.heightIn(min = 44.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(18.dp))
                    Text(
                        " " + when {
                            carpeta != null -> "Volver"
                            subfamilia != null -> familia.nombre
                            else -> "Familias"
                        },
                        maxLines = 1,
                    )
                }
                Text(
                    "  " + (carpeta?.nombre ?: subfamilia?.first?.nombre ?: familia.nombre),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = FondoOscuro,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Para saltar entre las hermanas sin volver atrás.
            if (carpeta == null) LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (subfamilia != null) items(subfamilias, key = { "s" + it.first.id }) { (s, _) ->
                    FilterChip(
                        selected = s.id == vm.subfamilia,
                        onClick = { vm.subfamilia = s.id; vm.carpeta = null },
                        label = { Text(s.nombre, fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp)) },
                    )
                } else items(familias, key = { "f" + it.id }) { f ->
                    FilterChip(
                        selected = f.id == vm.familia,
                        onClick = { abrirFamilia(f) },
                        label = { Text(f.nombre, fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp)) },
                    )
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(128.dp),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            when {
                carpeta != null -> items(carpeta.variantes, key = { "p" + it.id }) { p ->
                    TarjetaProducto(p, apuntados(vm, listOf(p)), api, ::pulsar)
                }
                !buscando && familia == null -> items(familias, key = { "f" + it.id }) { f ->
                    TarjetaFamilia(f.nombre, colorDe(f.color), apuntados(vm, carta.productosDe(f.id))) { abrirFamilia(f) }
                }
                else -> {
                    if (!buscando && subfamilia == null) items(subfamilias, key = { "s" + it.first.id }) { (s, suyos) ->
                        // El dibujo de su familia (un «Sándwich» de helado no es una hamburguesa); si la familia no tiene, el suyo.
                        val dibujo = iconoCategoria(familia?.nombre.orEmpty()).takeIf { it != R.drawable.ic_comer_aqui } ?: iconoCategoria(s.nombre)
                        TarjetaFamilia(s.nombre, colorDe(s.color), apuntados(vm, suyos), dibujo) { vm.subfamilia = s.id; vm.carpeta = null }
                    }
                    items(todas, key = { f -> if (f is Ficha.Suelto) "p${f.producto.id}" else "c" + (f as Ficha.Carpeta).clave }) { f ->
                        when (f) {
                            is Ficha.Suelto -> TarjetaProducto(f.producto, apuntados(vm, listOf(f.producto)), api, ::pulsar)
                            is Ficha.Carpeta -> TarjetaCarpeta(f, apuntados(vm, f.variantes)) { vm.carpeta = f.clave }
                        }
                    }
                }
            }
        }
    }

    carrusel?.let { producto ->
        VentanaCompleta(alCerrar = { carrusel = null }) {
            AsistenteProducto(
                producto = producto,
                carta = carta,
                api = api,
                modo = ModoAsistente.CAMARERO,
                alTerminar = { principal, _ -> vm.anadir(principal); carrusel = null },
                alCerrar = { carrusel = null },
            )
        }
    }
    detalle?.let { producto ->
        DialogoProducto(
            producto = producto,
            urlFoto = api.urlFoto(producto.fotoPath),
            textoBoton = "Añadir",
            permitirNota = true,
            alAnadir = { cantidad, notas -> vm.anadir(producto, cantidad, notas); detalle = null },
            alCerrar = { detalle = null },
            carta = carta,
        )
    }
    libre?.let { producto ->
        DialogoArticuloLibre(
            producto = producto,
            alAceptar = { texto, precio -> vm.anadir(LineaCarrito(producto, 1, texto, precioEscrito = precio)); libre = null },
            alCancelar = { libre = null },
        )
    }
}

/** Unidades ya apuntadas de estos productos. */
private fun apuntados(vm: CamareroVM, productos: List<Producto>): Int {
    val ids = productos.map { it.id }.toSet()
    return vm.nuevas.filter { it.producto.id in ids }.sumOf { it.cantidad }
}

@Composable
private fun Cuenta(cuenta: Int, modifier: Modifier) {
    if (cuenta > 0) Box(
        modifier.padding(6.dp).size(28.dp).clip(CircleShape).background(AzulPedia),
        contentAlignment = Alignment.Center,
    ) { Text(cuenta.toString(), color = Color.White, fontWeight = FontWeight.Bold) }
}

@Composable
private fun TarjetaFamilia(nombre: String, color: Color?, cuenta: Int, dibujo: Int = iconoCategoria(nombre), alPulsar: () -> Unit) {
    val fondo = color ?: Color.White
    val letra = color?.let(::textoSobre) ?: FondoOscuro
    Surface(onClick = alPulsar, color = fondo, shape = RoundedCornerShape(16.dp), shadowElevation = 2.dp, modifier = Modifier.height(116.dp)) {
        Box {
            Column(
                Modifier.fillMaxWidth().padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(painterResource(dibujo), null, tint = Color.Unspecified, modifier = Modifier.size(46.dp))
                Spacer(Modifier.height(6.dp))
                Text(
                    nombre,
                    color = letra,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Cuenta(cuenta, Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun TarjetaCarpeta(carpeta: Ficha.Carpeta, cuenta: Int, alPulsar: () -> Unit) {
    val hay = carpeta.variantes.filter { it.estaDisponible }
    Surface(
        onClick = alPulsar,
        enabled = hay.isNotEmpty(),
        color = if (hay.isEmpty()) Color(0xFFF1F5F9) else Color(0xFFEFF6FF),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 2.dp,
        modifier = Modifier.heightIn(min = 92.dp),
    ) {
        Box {
            Column(Modifier.padding(12.dp)) {
                Text(limpio(carpeta.nombre), fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, color = FondoOscuro)
                Spacer(Modifier.height(4.dp))
                Text("Desde ${euros((hay.ifEmpty { carpeta.variantes }).minOf { it.precio })}", color = AzulPedia, fontWeight = FontWeight.Bold)
                Text("${carpeta.variantes.size} variantes ›", color = Color.Gray, fontSize = 13.sp)
            }
            Cuenta(cuenta, Modifier.align(Alignment.TopEnd))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TarjetaProducto(producto: Producto, cuenta: Int, api: PediaApi, alPulsar: (Producto, Boolean) -> Unit) {
    val disponible = producto.estaDisponible
    val color = colorDe(producto.color).takeIf { disponible }
    val letra = color?.let(::textoSobre)
    Surface(
        color = when {
            !disponible -> Color(0xFFF1F5F9)
            color != null -> color
            else -> Color.White
        },
        shape = RoundedCornerShape(16.dp),
        shadowElevation = if (disponible) 2.dp else 0.dp,
        modifier = Modifier
            .heightIn(min = 92.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(enabled = disponible, onClick = { alPulsar(producto, false) }, onLongClick = { alPulsar(producto, true) }),
    ) {
        Box {
            Column(Modifier.fillMaxWidth()) {
                if (producto.fotoPath != null) FotoProducto(api.urlFoto(producto.fotoPath), producto.nombre, Modifier.fillMaxWidth().height(76.dp))
                Column(Modifier.padding(12.dp)) {
                    Text(
                        limpio(producto.nombre),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        color = if (!disponible) Color.Gray else letra ?: FondoOscuro,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when {
                            !disponible -> producto.textoNoDisponible
                            producto.precioLibre -> "Precio libre"
                            else -> euros(producto.precio)
                        },
                        color = if (!disponible) Color.Gray else letra ?: AzulPedia,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Cuenta(cuenta, Modifier.align(Alignment.TopEnd))
        }
    }
}
