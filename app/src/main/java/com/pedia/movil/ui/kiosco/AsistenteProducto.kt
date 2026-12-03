package com.pedia.movil.ui.kiosco

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedia.movil.datos.Carta
import com.pedia.movil.datos.ExtraProducto
import com.pedia.movil.datos.GrupoProducto
import com.pedia.movil.datos.LineaCarrito
import com.pedia.movil.datos.MAX_VECES_EXTRA
import com.pedia.movil.datos.OpcionGrupo
import com.pedia.movil.datos.PediaApi
import com.pedia.movil.datos.Producto
import com.pedia.movil.datos.claveTexto
import com.pedia.movil.datos.esGrupoExtras
import com.pedia.movil.datos.grupoDePantalla
import com.pedia.movil.datos.grupoPadre
import com.pedia.movil.datos.gruposActivos
import com.pedia.movil.datos.gruposDebajoDe
import com.pedia.movil.datos.infoAlergenos
import com.pedia.movil.datos.partesDeNota
import com.pedia.movil.datos.podarElegidas
import com.pedia.movil.datos.secuenciaDePasos
import com.pedia.movil.datos.sinCambios
import com.pedia.movil.datos.textoExtra
import com.pedia.movil.datos.textoSin
import com.pedia.movil.datos.textoSinOpcion
import com.pedia.movil.ui.Acento
import com.pedia.movil.ui.AcentoSuave
import com.pedia.movil.ui.Crema
import com.pedia.movil.ui.DialogoAlergenos
import com.pedia.movil.ui.GrisTexto
import com.pedia.movil.ui.Rojo
import com.pedia.movil.ui.SelectorCantidad
import com.pedia.movil.ui.Tinta
import com.pedia.movil.ui.esMovil
import com.pedia.movil.ui.euros
import kotlinx.coroutines.delay
import kotlin.math.abs

// Carrusel de un producto, paso a paso, igual que el de PedIA (ElegirMenuModal): un paso por cada grupo del producto con el
// nombre que tiene en la carta (de la carta del local para el camarero y de la del kiosko en el kiosko), los pasos fijos
// «Ingredientes» (Sin / Extra), «Añadir extra» y «¿Algo más?» con el nombre y el orden que el dueño les ha puesto
// (titulos_pasos), y al final el «Resumen» con «Cambiar» en cada paso. Nunca se avanza solo: «Siguiente», «Atrás» y
// «Continuar sin cambios», y no se sigue sin elegir lo obligatorio. Los pasos que solo salen al elegir una opción se eligen
// debajo de ella. El camarero lo ve compacto (como el TPV) y el kiosko con fotos; el kiosko añade «Completa tu menú».

enum class ModoAsistente { KIOSCO, CAMARERO }

private enum class TipoPaso { GRUPO, INGREDIENTES, EXTRAS, OPCIONES, RESUMEN, COMPLETA }

private data class Paso(val clave: String, val tipo: TipoPaso, val titulo: String, val ayuda: String?, val grupo: GrupoProducto? = null)

// Ayudas de los pasos fijos, las mismas que en PedIA.
private const val AYUDA_INGREDIENTES = "Quita lo que no quieras (gratis) o pide extra de lo que sí"
private const val AYUDA_EXTRAS = "Cosas que no lleva, con suplemento; toca otra vez para repetirlas"
private const val AYUDA_OPCIONES = "Opciones del producto, sin coste; puedes escribir otra"
private const val AYUDA_RESUMEN = "Revisa el pedido y añádelo"

private fun textoRegla(g: GrupoProducto): String {
    val varias = g.maxSelecciones > 1
    return if (g.obligatorio) (if (varias) "Elige hasta ${g.maxSelecciones}" else "Elige una")
    else (if (varias) "Opcional, hasta ${g.maxSelecciones}" else "Opcional")
}

private fun textoSuplemento(centimos: Long) = if (centimos == 0L) "" else (if (centimos > 0) "+" else "−") + euros(abs(centimos))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AsistenteProducto(
    producto: Producto,
    carta: Carta,
    api: PediaApi,
    /** La línea del pedido que se está editando; sin ella, se añade una nueva. */
    linea: LineaCarrito? = null,
    modo: ModoAsistente = ModoAsistente.KIOSCO,
    /** Lo que se ofrece en «Completa tu menú» (solo kiosko, y vacío al editar). */
    sugerencias: List<Producto> = emptyList(),
    /** Camarero, al editar varias unidades iguales: guarda los cambios solo en una de ellas. */
    alGuardarSoloUna: ((LineaCarrito) -> Unit)? = null,
    /** Botón «Continuar sin cambios» (como en los pedidos del local de PedIA). No sale al editar. */
    conSinCambios: Boolean = true,
    alTerminar: (principal: LineaCarrito, extras: List<LineaCarrito>) -> Unit,
    alCerrar: () -> Unit,
) {
    val camarero = modo == ModoAsistente.CAMARERO
    val movil = esMovil()
    val gruposProducto = producto.grupos
    val extrasDisponibles = producto.extrasDisponibles
    val inicialIds = linea?.selecciones.orEmpty()

    // ---------- Lo elegido ----------
    var elegidas by remember { mutableStateOf(podarElegidas(gruposProducto, inicialIds.toSet())) }
    // Una misma opción pedida varias veces (2 de jamón), desde el resumen: id -> cuántas (solo si son más de una).
    var repeticiones by remember { mutableStateOf(inicialIds.groupingBy { it }.eachCount().filterValues { it > 1 }) }
    var veces by remember { mutableStateOf(linea?.extras.orEmpty().filterValues { it > 0 }) }
    val modificaciones = producto.opciones
    val ingredientes = producto.ingredientes
    val sinTextos = ingredientes.map(::textoSin)
    // Extra de cada ingrediente (va en su fila de «Ingredientes»); los demás extras, en «Añadir extra».
    val extraDeIngrediente = extrasDisponibles.filter { it.ingrediente }.associateBy { claveTexto(it.texto) }
    val enFilas = ingredientes.mapNotNull { extraDeIngrediente[claveTexto(it)]?.texto }.toSet()
    val extrasAparte = extrasDisponibles.filter { it.texto !in enFilas }

    val activos = gruposActivos(gruposProducto, elegidas)
    val grupos = gruposProducto.filterIndexed { i, g -> i in activos && !(extrasDisponibles.isNotEmpty() && esGrupoExtras(g.nombre) && !g.obligatorio) }

    // Ingredientes de una opción que es un producto de la carta (los manda PedIA; si no, los del producto enlazado).
    fun ingredientesDe(o: OpcionGrupo) = o.ingredientes.ifEmpty { carta.productoDe(o)?.ingredientes.orEmpty() }
    val sinDeOpcionesPosibles = gruposProducto.flatMap { g -> g.opciones.flatMap { o -> ingredientesDe(o).map { textoSinOpcion(o, it) } } }
    val conocidas = (modificaciones + sinTextos + sinDeOpcionesPosibles).toSet()
    var modsMarcadas by remember { mutableStateOf(linea?.opcionesMarcadas.orEmpty().filter { it in conocidas }.toSet()) }
    // Opciones escritas a mano ya añadidas (se ven como botones marcados) y lo que se está escribiendo.
    var escritas by remember { mutableStateOf(partesDeNota(linea?.notaLibre).distinct()) }
    var notaLibre by remember { mutableStateOf("") }
    var cantidad by remember { mutableIntStateOf(linea?.cantidad ?: 1) }
    var complementos by remember { mutableStateOf(mapOf<Long, Int>()) }
    var verAlergenos by remember { mutableStateOf(false) }

    fun elegidasDe(g: GrupoProducto) = g.opciones.filter { it.id in elegidas }
    fun cantidadDe(id: Long) = if (id in elegidas) repeticiones[id] ?: 1 else 0
    fun cuentaDe(g: GrupoProducto) = elegidasDe(g).sumOf { cantidadDe(it.id) }
    val faltan = grupos.filter { it.obligatorio && elegidasDe(it).isEmpty() }
    val suplemento = grupos.flatMap { it.opciones }.filter { it.id in elegidas }.sumOf { it.suplemento * cantidadDe(it.id) }
    val extrasElegidos = extrasDisponibles.filter { (veces[it.texto] ?: 0) > 0 }
    val precio = producto.precio + suplemento + extrasElegidos.sumOf { it.suplemento * (veces[it.texto] ?: 0) }
    val unidades = if (camarero) cantidad else linea?.cantidad ?: 1

    // ---------- Los pasos ----------
    val propios = producto.titulosPasos
    val tituloIngredientes = propios.ingredientes?.takeIf { it.isNotBlank() } ?: "Ingredientes"
    val tituloExtras = propios.extras?.takeIf { it.isNotBlank() } ?: "Añadir extra"
    val tituloOpciones = propios.opciones?.takeIf { it.isNotBlank() } ?: "¿Algo más?"
    val fijos = mapOf(
        "ingredientes" to if (ingredientes.isNotEmpty()) Paso("ingredientes", TipoPaso.INGREDIENTES, tituloIngredientes, AYUDA_INGREDIENTES) else null,
        "extras" to if (extrasAparte.isNotEmpty()) Paso("extras", TipoPaso.EXTRAS, tituloExtras, AYUDA_EXTRAS) else null,
        "opciones" to if (modificaciones.isNotEmpty()) Paso("opciones", TipoPaso.OPCIONES, tituloOpciones, AYUDA_OPCIONES) else null,
    )
    val contenido = secuenciaDePasos(gruposProducto.size, propios.orden).flatMap { e ->
        if (e.fijo != null) listOfNotNull(fijos[e.fijo])
        else {
            val g = gruposProducto[e.grupo!!]
            // Los que van debajo de una opción no son una pantalla: salen dentro del paso de esa opción.
            if (g in grupos && grupoPadre(grupos, g) == null) listOf(Paso("g-${g.id}", TipoPaso.GRUPO, g.nombre, textoRegla(g), g)) else emptyList()
        }
    }
    val pasoResumen = Paso("resumen", TipoPaso.RESUMEN, "Resumen", AYUDA_RESUMEN)
    // Con un solo paso se abre directamente en él (sin resumen); sin ninguno, solo el resumen.
    val pasos = buildList {
        when {
            contenido.size > 1 -> { addAll(contenido); add(pasoResumen) }
            contenido.size == 1 -> addAll(contenido)
            else -> add(pasoResumen)
        }
        if (!camarero && linea == null && sugerencias.isNotEmpty()) {
            add(Paso("completa", TipoPaso.COMPLETA, "Completa tu menú", "¿Te apetece algo más? Añádelo ahora"))
        }
    }
    val ultimo = pasos.lastIndex
    val iResumen = pasos.indexOfFirst { it.tipo == TipoPaso.RESUMEN }
    // Al editar, se abre en el resumen (con «Cambiar» en cada paso).
    var indice by remember { mutableIntStateOf(if (linea != null && pasos.size > 1) iResumen.coerceAtLeast(0) else 0) }
    var desdeResumen by remember { mutableStateOf(false) }
    var adelante by remember { mutableStateOf(true) }
    val paso = indice.coerceIn(0, ultimo)
    val actual = pasos[paso]

    fun pantallaDe(g: GrupoProducto) = "g-${grupoDePantalla(grupos, g).id}"
    fun faltaEn(p: Paso) = if (p.tipo == TipoPaso.GRUPO) faltan.firstOrNull { grupoDePantalla(grupos, it) == p.grupo } else null
    fun textoFalta(p: Paso): String {
        val g = faltaEn(p)
        if (g != null && g != p.grupo) return "Falta: ${g.nombre}"
        return if ((p.grupo?.maxSelecciones ?: 1) > 1) "Elige al menos una opción para seguir" else "Elige una opción para seguir"
    }
    val bloqueado = faltaEn(actual) != null

    fun irA(i: Int, cambiar: Boolean = false) {
        adelante = i >= paso
        desdeResumen = cambiar
        indice = i.coerceIn(0, ultimo)
    }
    fun siguiente() {
        if (bloqueado) return
        if (desdeResumen && iResumen >= 0) irA(iResumen) else irA(paso + 1)
    }
    fun atras() {
        when {
            desdeResumen && iResumen >= 0 -> irA(iResumen)
            paso == 0 -> alCerrar()
            else -> irA(paso - 1)
        }
    }
    BackHandler(onBack = ::atras)

    // ---------- Cambios ----------
    fun alternar(g: GrupoProducto, o: OpcionGrupo) {
        if (o.id in elegidas) {
            elegidas = podarElegidas(gruposProducto, elegidas - o.id)
            repeticiones = repeticiones - o.id
            return
        }
        var nuevas = elegidas
        if (g.maxSelecciones <= 1) nuevas = nuevas - g.opciones.map { it.id }.toSet()   // otra opción sustituye a la anterior
        else if (cuentaDe(g) >= g.maxSelecciones) return
        elegidas = podarElegidas(gruposProducto, nuevas + o.id)
    }
    fun cambiarCantidadOpcion(g: GrupoProducto, o: OpcionGrupo, delta: Int) {
        val n = cantidadDe(o.id) + delta
        if (delta > 0 && cuentaDe(g) >= g.maxSelecciones) return
        if (n < 1) {
            elegidas = podarElegidas(gruposProducto, elegidas - o.id)
            repeticiones = repeticiones - o.id
            return
        }
        repeticiones = if (n == 1) repeticiones - o.id else repeticiones + (o.id to n)
    }
    fun cambiarVeces(texto: String, delta: Int) {
        val n = ((veces[texto] ?: 0) + delta).coerceIn(0, MAX_VECES_EXTRA)
        veces = if (n == 0) veces - texto else veces + (texto to n)
    }
    fun alternarMod(t: String) {
        modsMarcadas = if (t in modsMarcadas) modsMarcadas - t else modsMarcadas + t
    }
    // «Sin» y «Extra» del mismo ingrediente se excluyen.
    fun alternarSin(ing: String, extra: ExtraProducto) {
        if (textoSin(ing) !in modsMarcadas) veces = veces - extra.texto
        alternarMod(textoSin(ing))
    }
    fun sumarExtraIngrediente(ing: String, extra: ExtraProducto) {
        modsMarcadas = modsMarcadas - textoSin(ing)
        cambiarVeces(extra.texto, 1)
    }
    fun anadirEscrita() {
        val nuevas = partesDeNota(notaLibre)
        if (nuevas.isEmpty()) return
        escritas = escritas + nuevas.filter { n -> escritas.none { it.equals(n, ignoreCase = true) } }
        notaLibre = ""
    }
    fun sinDeOpcionesElegidas() = grupos.flatMap { g ->
        g.opciones.filter { it.id in elegidas }.flatMap { o -> ingredientesDe(o).map { textoSinOpcion(o, it) }.filter { it in modsMarcadas } }
    }

    fun construir(n: Int, ids: List<Long>, notas: List<String>, marcadas: Set<String>, libres: List<String>, conExtras: Map<String, Int>) =
        LineaCarrito(producto, n, notas.distinct().joinToString(", "), ids, marcadas, emptyMap(), libres.joinToString(", "), conExtras)

    fun lineaActual(n: Int): LineaCarrito {
        val ids = grupos.flatMap { g -> elegidasDe(g).flatMap { o -> List(cantidadDe(o.id)) { o.id } } }
        val pendientes = partesDeNota(notaLibre)
        // Lo que viaja en la nota de la línea, en el mismo orden que PedIA.
        val notas = modificaciones.filter { it in modsMarcadas } + sinTextos.filter { it in modsMarcadas } + sinDeOpcionesElegidas() + escritas + pendientes
        return construir(n, ids, notas, modsMarcadas, escritas + pendientes, veces.filterValues { it > 0 })
    }
    fun anadidos() = complementos.filterValues { it > 0 }.mapNotNull { (id, n) -> sugerencias.firstOrNull { it.id == id }?.let { LineaCarrito(it, n) } }
    fun confirmar() {
        if (faltan.isNotEmpty()) return
        alTerminar(lineaActual(unidades), anadidos())
    }

    // «Continuar sin cambios»: fuera todo lo opcional. Si queda algo obligatorio por elegir se va a ese paso; si no, se añade.
    val ofrecerSinCambios = conSinCambios && linea == null
    val plano = if (ofrecerSinCambios) sinCambios(gruposProducto, elegidas) else null
    var irAlGrupo by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(irAlGrupo, pasos.size) {
        val id = irAlGrupo ?: return@LaunchedEffect
        val g = grupos.firstOrNull { it.id == id } ?: return@LaunchedEffect
        val i = pasos.indexOfFirst { it.clave == pantallaDe(g) }
        if (i >= 0) {
            irAlGrupo = null
            irA(i)
        }
    }
    fun continuarSinCambios() {
        val p = plano ?: return
        modsMarcadas = emptySet()
        veces = emptyMap()
        escritas = emptyList()
        notaLibre = ""
        if (p.falta != null) {
            elegidas = p.ids
            irAlGrupo = p.falta.id
            return
        }
        val ids = gruposProducto.flatMap { g -> g.opciones.filter { it.id in p.ids }.flatMap { o -> List(cantidadDe(o.id).coerceAtLeast(1)) { o.id } } }
        alTerminar(construir(unidades, ids, emptyList(), emptySet(), emptyList(), emptyMap()), anadidos())
    }
    val sinCambiosBloqueado = plano?.falta != null && actual.grupo != null && grupoDePantalla(gruposProducto, plano.falta) == actual.grupo

    // ---------- Lo que se ve ----------
    fun tarjetaOpcion(scope: LazyGridScope, g: GrupoProducto) {
        scope.itemsIndexed(g.opciones, key = { _, o -> "o-${g.id}-${o.id}" }) { n, o ->
            val activa = o.id in elegidas
            val lleno = !activa && g.maxSelecciones > 1 && cuentaDe(g) >= g.maxSelecciones
            val suyo = if (camarero) null else carta.productoDe(o)
            TarjetaEleccion(
                titulo = o.texto,
                detalle = when {
                    o.agotada -> "Agotado"
                    o.suplemento != 0L -> textoSuplemento(o.suplemento)
                    else -> null
                },
                urlFoto = suyo?.let { api.urlFoto(it.fotoPath) },
                icono = if (camarero) null else carta.iconoDe(suyo ?: producto),
                marcada = activa,
                habilitada = !o.agotada && !lleno,
                compacta = camarero,
                modifier = Modifier.aparicion(n),
            ) { alternar(g, o) }
        }
        // Debajo de lo elegido: sus ingredientes para quitarlos y lo que hay que elegir por haberla pedido (el tipo de café).
        elegidasDe(g).forEach { o ->
            val ings = ingredientesDe(o)
            if (ings.isNotEmpty()) {
                scope.item(key = "t-ing-${g.id}-${o.id}", span = { GridItemSpan(maxLineSpan) }) {
                    SubtituloDebajo("Ingredientes de «${o.texto}» — toca los que quieras quitar")
                }
                scope.itemsIndexed(ings, key = { i, _ -> "i-${g.id}-${o.id}-$i" }) { _, ing ->
                    val t = textoSinOpcion(o, ing)
                    TarjetaEleccion(ing, null, null, null, t in modsMarcadas, true, compacta = true, quitar = true, modifier = Modifier) { alternarMod(t) }
                }
            }
            gruposDebajoDe(grupos, g, o).forEach { hijo ->
                scope.item(key = "t-g-${hijo.id}", span = { GridItemSpan(maxLineSpan) }) {
                    SubtituloDebajo("${hijo.nombre} · ${textoRegla(hijo)}")
                }
                tarjetaOpcion(scope, hijo)
            }
        }
    }

    Surface(color = Crema, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Cabecera: el producto (con foto en el kiosko) y los puntos de los pasos.
            Column(Modifier.fillMaxWidth().background(Color.White).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (camarero) {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = alCerrar) { Icon(Icons.Filled.Close, "Cerrar", tint = Tinta) }
                        Column(Modifier.weight(1f)) {
                            Text(producto.nombre, fontSize = 19.sp, fontWeight = FontWeight.Black, color = Tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Desde ${euros(producto.precio)}", fontSize = 13.sp, color = GrisTexto)
                        }
                        TextButton(onClick = { verAlergenos = true }) { Text("Alérgenos", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Acento, maxLines = 1) }
                    }
                } else {
                    Text(
                        producto.nombre,
                        fontSize = if (movil) 24.sp else 30.sp,
                        fontWeight = FontWeight.Black,
                        color = Tinta,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 16.dp, start = 16.dp, end = 16.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    ImagenProducto(
                        api.urlFoto(producto.fotoPath),
                        carta.iconoDe(producto),
                        Modifier.height(if (movil) 96.dp else 150.dp).aspectRatio(1.4f).clip(RoundedCornerShape(18.dp)),
                        tamanoIcono = 0.6f,
                    )
                }
                if (pasos.size > 1) PuntosPasos(pasos.size, paso) { if (it <= paso) irA(it) }
            }
            // Título del paso: el nombre que tiene en la carta y lo que hay que hacer.
            Column(Modifier.fillMaxWidth().padding(top = if (camarero) 10.dp else 14.dp, start = 16.dp, end = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (pasos.size > 1) Text("Paso ${paso + 1} de ${pasos.size}", fontSize = 13.sp, color = GrisTexto)
                Text(
                    actual.titulo,
                    fontSize = if (camarero) 21.sp else if (movil) 23.sp else 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Tinta,
                    textAlign = TextAlign.Center,
                )
                val ayuda = actual.ayuda?.let { a ->
                    a + (actual.grupo?.takeIf { it.maxSelecciones > 1 }?.let { " · Elegidas ${cuentaDe(it)} de ${it.maxSelecciones}" } ?: "")
                }
                ayuda?.let { Text(it, fontSize = if (actual.tipo == TipoPaso.COMPLETA && !camarero) 19.sp else 15.sp, color = GrisTexto, textAlign = TextAlign.Center) }
            }
            AnimatedContent(
                targetState = actual.clave,
                transitionSpec = {
                    val desde = if (adelante) 1 else -1
                    (fadeIn(tween(240, delayMillis = 60)) + slideInHorizontally(tween(280)) { desde * it / 6 }) togetherWith fadeOut(tween(110))
                },
                label = "paso",
                modifier = Modifier.weight(1f),
            ) { clave ->
                val p = pasos.firstOrNull { it.clave == clave } ?: actual
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(if (camarero) (if (movil) 140.dp else 170.dp) else if (movil) 135.dp else 175.dp),
                    contentPadding = PaddingValues(if (movil) 12.dp else 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when (p.tipo) {
                        TipoPaso.GRUPO -> tarjetaOpcion(this, p.grupo!!)
                        TipoPaso.INGREDIENTES -> ingredientes.forEachIndexed { n, ing ->
                            val extra = extraDeIngrediente[claveTexto(ing)]
                            if (extra == null) {
                                item(key = "ing-$n") {
                                    TarjetaEleccion(ing, null, null, null, textoSin(ing) in modsMarcadas, true, compacta = true, quitar = true, modifier = Modifier.aparicion(n)) {
                                        alternarMod(textoSin(ing))
                                    }
                                }
                            } else {
                                item(key = "ing-$n", span = { GridItemSpan(maxLineSpan) }) {
                                    FilaIngredienteExtra(
                                        ingrediente = ing,
                                        quitado = textoSin(ing) in modsMarcadas,
                                        veces = veces[extra.texto] ?: 0,
                                        suplemento = extra.suplemento,
                                        alSin = { alternarSin(ing, extra) },
                                        alExtra = { sumarExtraIngrediente(ing, extra) },
                                        alMenos = { cambiarVeces(extra.texto, -1) },
                                    )
                                }
                            }
                        }
                        TipoPaso.EXTRAS -> itemsIndexed(extrasAparte, key = { n, _ -> "x-$n" }) { n, extra ->
                            TarjetaExtraTexto(extra.texto, extra.suplemento, veces[extra.texto] ?: 0, Modifier.aparicion(n)) { nuevo ->
                                cambiarVeces(extra.texto, nuevo - (veces[extra.texto] ?: 0))
                            }
                        }
                        TipoPaso.OPCIONES -> {
                            itemsIndexed(modificaciones, key = { n, _ -> "m-$n" }) { n, m ->
                                TarjetaEleccion(m, null, null, null, m in modsMarcadas, true, compacta = true, modifier = Modifier.aparicion(n)) { alternarMod(m) }
                            }
                            item(key = "escribir", span = { GridItemSpan(maxLineSpan) }) {
                                CampoOpcionEscrita(escritas, notaLibre, { notaLibre = it.take(200) }, ::anadirEscrita) { quitada -> escritas = escritas - quitada }
                            }
                        }
                        TipoPaso.RESUMEN -> item(key = "resumen", span = { GridItemSpan(maxLineSpan) }) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilaResumen(producto.nombre, euros(producto.precio))
                                @Composable
                                fun filaGrupo(g: GrupoProducto) {
                                    val e = elegidasDe(g)
                                    val i = pasos.indexOfFirst { it.clave == pantallaDe(g) }
                                    FilaResumen(
                                        titulo = g.nombre,
                                        // Con contadores (pasos de varias opciones), lo elegido sale en ellos y no se repite aquí.
                                        texto = when {
                                            e.isEmpty() -> "Nada elegido"
                                            g.maxSelecciones > 1 -> ""
                                            else -> e.joinToString(", ") { o -> o.texto + textoSuplemento(o.suplemento).let { if (it.isEmpty()) "" else " $it" } }
                                        },
                                        vacio = e.isEmpty(),
                                        alCambiar = if (i >= 0) ({ irA(i, cambiar = true) }) else null,
                                    ) {
                                        // En los pasos de varias opciones, cada elegida con su contador para pedir más de la misma.
                                        if (g.maxSelecciones > 1 && e.isNotEmpty()) e.forEach { o ->
                                            val n = cantidadDe(o.id)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(o.texto, fontSize = 15.sp, color = Tinta, modifier = Modifier.weight(1f))
                                                if (o.suplemento != 0L) Text(textoSuplemento(o.suplemento * n) + "  ", fontSize = 14.sp, color = GrisTexto)
                                                SelectorCantidad(n, { cambiarCantidadOpcion(g, o, it - n) }, minimo = 0, tamano = 34.dp)
                                            }
                                        }
                                    }
                                }
                                val sin = sinTextos.filter { it in modsMarcadas }
                                val extrasIng = extrasElegidos.filter { it.texto in enFilas }.map { textoExtra(it.texto, veces[it.texto] ?: 1) }
                                val extrasFuera = extrasElegidos.filter { it.texto !in enFilas }.map { textoExtra(it.texto, veces[it.texto] ?: 1) }
                                val marcadas = modificaciones.filter { it in modsMarcadas } + escritas
                                val iOpc = pasos.indexOfFirst { it.tipo == TipoPaso.OPCIONES }
                                // Una línea por cada paso, en el mismo orden que los pasos, todas con «Cambiar» (también los pasos fijos
                                // aunque no se haya tocado nada: así se puede quitar un ingrediente o añadir un extra desde aquí).
                                val mostrados = mutableSetOf<Long>()
                                pasos.forEachIndexed { i, p ->
                                    when (p.tipo) {
                                        TipoPaso.GRUPO -> {
                                            val g = p.grupo!!
                                            // El paso y los que se eligen debajo de sus opciones.
                                            (listOf(g) + grupos.filter { it != g && grupoDePantalla(grupos, it) == g }).forEach { h ->
                                                mostrados += h.id
                                                filaGrupo(h)
                                            }
                                        }
                                        TipoPaso.INGREDIENTES -> FilaResumen(
                                            tituloIngredientes,
                                            (sin + extrasIng).joinToString(" · ").ifEmpty { "Con todos sus ingredientes" },
                                            vacio = sin.isEmpty() && extrasIng.isEmpty(),
                                            alCambiar = { irA(i, cambiar = true) },
                                        )
                                        TipoPaso.EXTRAS -> FilaResumen(
                                            tituloExtras,
                                            extrasFuera.joinToString(" · ").ifEmpty { "Nada elegido" },
                                            vacio = extrasFuera.isEmpty(),
                                            alCambiar = { irA(i, cambiar = true) },
                                        )
                                        TipoPaso.OPCIONES -> FilaResumen(
                                            tituloOpciones,
                                            marcadas.joinToString(" · ").ifEmpty { "Nada elegido" },
                                            vacio = marcadas.isEmpty(),
                                            alCambiar = { irA(i, cambiar = true) },
                                        )
                                        else -> Unit
                                    }
                                }
                                grupos.filter { it.id !in mostrados }.forEach { filaGrupo(it) }
                                val quitadosOpciones = sinDeOpcionesElegidas()
                                if (quitadosOpciones.isNotEmpty()) FilaResumen("Quitado del menú", quitadosOpciones.joinToString(", "))
                                if (notaLibre.isNotBlank() && iOpc >= 0) FilaResumen("Nota", notaLibre.trim())
                                // Sin paso de opciones, la nota se escribe aquí.
                                if (iOpc < 0) {
                                    Text("¿Algo más? Escribe una nota (opcional)", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Tinta, modifier = Modifier.padding(top = 6.dp))
                                    CampoOpcionEscrita(escritas, notaLibre, { notaLibre = it.take(200) }, ::anadirEscrita) { quitada -> escritas = escritas - quitada }
                                }
                                if (faltan.isNotEmpty()) {
                                    FlowRow(verticalArrangement = Arrangement.Center) {
                                        Text("Falta elegir: ", color = Rojo, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                                        faltan.forEach { g ->
                                            val i = pasos.indexOfFirst { it.clave == pantallaDe(g) }
                                            TextButton(onClick = { if (i >= 0) irA(i, cambiar = true) }) { Text(g.nombre, color = Rojo, fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                }
                            }
                        }
                        TipoPaso.COMPLETA -> itemsIndexed(sugerencias, key = { _, s -> "c-${s.id}" }) { n, sugerido ->
                            TarjetaExtra(sugerido, api.urlFoto(sugerido.fotoPath), carta.iconoDe(sugerido), complementos[sugerido.id] ?: 0, Modifier.aparicion(n)) {
                                complementos = complementos + (sugerido.id to it.coerceIn(0, 20))
                            }
                        }
                    }
                }
            }
            // «Elige una opción para seguir»: siempre ocupa su sitio, para que nada se mueva al elegir.
            Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                if (bloqueado) Text(textoFalta(actual), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Rojo)
            }
            val textoFinal = if (linea != null) "Guardar cambios" else "Añadir al pedido"
            val puedeConfirmar = faltan.isEmpty()
            Surface(color = Color.White, shadowElevation = 12.dp) {
                if (camarero) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = alCerrar) { Text("Cancelar", fontSize = 15.sp, color = GrisTexto) }
                            Spacer(Modifier.weight(1f))
                            Text("Uds.", fontSize = 14.sp, color = GrisTexto)
                            Spacer(Modifier.width(6.dp))
                            SelectorCantidad(cantidad, { cantidad = it.coerceIn(1, 99) }, tamano = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Total", fontSize = 12.sp, color = GrisTexto)
                                Text(euros(precio * cantidad), fontSize = 18.sp, fontWeight = FontWeight.Black, color = Tinta)
                            }
                        }
                        // Editando varias unidades iguales: cambiar solo una de ellas.
                        if (paso == ultimo && alGuardarSoloUna != null && linea != null && linea.cantidad > 1 && cantidad == linea.cantidad) {
                            OutlinedButton(
                                onClick = { if (puedeConfirmar) alGuardarSoloUna(lineaActual(1)) },
                                enabled = puedeConfirmar,
                                border = BorderStroke(2.dp, Acento),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                            ) { Text("Guardar solo en 1 de las ${linea.cantidad}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Tinta) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (paso > 0) {
                                OutlinedButton(onClick = ::atras, modifier = Modifier.weight(1f).heightIn(min = 52.dp), contentPadding = PaddingValues(horizontal = 6.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Tinta, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (desdeResumen) "Resumen" else "Atrás", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Tinta, maxLines = 1)
                                }
                            }
                            if (ofrecerSinCambios && !desdeResumen && actual.tipo != TipoPaso.RESUMEN) {
                                BotonSinCambios(plano?.tamano, !sinCambiosBloqueado, compacto = true, modifier = Modifier.weight(1.2f), alPulsar = ::continuarSinCambios)
                            }
                            BotonPrincipal(
                                texto = if (paso < ultimo) (if (desdeResumen) "Listo" else "Siguiente") else textoFinal,
                                flecha = paso < ultimo,
                                habilitado = if (paso < ultimo) !bloqueado else puedeConfirmar,
                                compacto = true,
                                modifier = Modifier.weight(1.3f),
                            ) { if (paso < ultimo) siguiente() else confirmar() }
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = if (movil) 12.dp else 24.dp, vertical = if (movil) 10.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BotonRedondoKiosco(Icons.AutoMirrored.Filled.ArrowBack, "Volver", ::atras)
                        if (ofrecerSinCambios && !desdeResumen && actual.tipo != TipoPaso.RESUMEN && actual.tipo != TipoPaso.COMPLETA) {
                            BotonSinCambios(plano?.tamano, !sinCambiosBloqueado, compacto = false, modifier = Modifier.weight(1f), alPulsar = ::continuarSinCambios)
                        }
                        val total = precio * unidades + complementos.entries.sumOf { (id, n) -> (sugerencias.firstOrNull { it.id == id }?.precio ?: 0L) * n }
                        BotonPrincipal(
                            texto = if (paso < ultimo) (if (desdeResumen) "Listo" else "Siguiente") else "$textoFinal · ${euros(total)}",
                            flecha = paso < ultimo,
                            habilitado = if (paso < ultimo) !bloqueado else puedeConfirmar,
                            compacto = false,
                            modifier = Modifier.weight(1.3f),
                        ) { if (paso < ultimo) siguiente() else confirmar() }
                    }
                }
            }
        }
    }
    if (verAlergenos) DialogoAlergenos(producto.nombre, infoAlergenos(producto, carta, elegidas.toList())) { verAlergenos = false }
}

/** Los puntos de los pasos: el actual, los hechos (se puede volver a ellos) y los que faltan. */
@Composable
private fun PuntosPasos(total: Int, actual: Int, alPulsar: (Int) -> Unit) {
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(total) { i ->
            val color = when {
                i == actual -> Acento
                i < actual -> Acento.copy(alpha = 0.45f)
                else -> Color(0xFFD1D5DB)
            }
            Box(
                Modifier
                    .size(if (i == actual) 12.dp else 9.dp)
                    .clip(CircleShape)
                    .background(color)
                    .clickable(enabled = i < actual) { alPulsar(i) },
            )
        }
    }
}

@Composable
private fun SubtituloDebajo(texto: String) {
    Text(texto, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Tinta, modifier = Modifier.padding(top = 8.dp))
}

/** Una línea del resumen: el paso, lo elegido y «Cambiar». */
@Composable
private fun FilaResumen(
    titulo: String,
    texto: String,
    vacio: Boolean = false,
    alCambiar: (() -> Unit)? = null,
    debajo: (@Composable () -> Unit)? = null,
) {
    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), shadowElevation = 1.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(titulo, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Tinta)
                if (texto.isNotBlank()) {
                    Text(texto, fontSize = 15.sp, color = GrisTexto, fontStyle = if (vacio) FontStyle.Italic else FontStyle.Normal)
                }
                debajo?.invoke()
            }
            if (alCambiar != null) TextButton(onClick = alCambiar) { Text("Cambiar", fontWeight = FontWeight.Bold, color = Acento) }
        }
    }
}

/** Ingrediente con su extra: «Sin» (gratis) o «Extra» (con suplemento, se puede repetir). Se excluyen. */
@Composable
private fun FilaIngredienteExtra(
    ingrediente: String,
    quitado: Boolean,
    veces: Int,
    suplemento: Long,
    alSin: () -> Unit,
    alExtra: () -> Unit,
    alMenos: () -> Unit,
) {
    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE5E7EB))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(ingrediente, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Tinta, modifier = Modifier.weight(1f))
            Surface(
                onClick = alSin,
                color = if (quitado) Color(0xFFFEE2E2) else Color.White,
                shape = RoundedCornerShape(50),
                border = BorderStroke(if (quitado) 2.dp else 1.dp, if (quitado) Rojo else Color(0xFFD1D5DB)),
            ) {
                Text((if (quitado) "✕ " else "") + "Sin", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (quitado) Rojo else Tinta, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            }
            Surface(
                onClick = alExtra,
                enabled = veces < MAX_VECES_EXTRA,
                color = if (veces > 0) AcentoSuave else Color.White,
                shape = RoundedCornerShape(50),
                border = BorderStroke(if (veces > 0) 2.dp else 1.dp, if (veces > 0) Acento else Color(0xFFD1D5DB)),
            ) {
                Text(
                    (if (veces > 0) "✓ " else "") + "Extra" + (if (veces > 1) " ×$veces" else "") + (if (suplemento != 0L) " ${textoSuplemento(suplemento)}" else ""),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Tinta,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            if (veces > 0) {
                Surface(onClick = alMenos, color = Color.White, shape = CircleShape, border = BorderStroke(1.dp, Color(0xFFD1D5DB))) {
                    Text("−", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Tinta, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                }
            }
        }
    }
}

/** Opciones escritas a mano: las ya añadidas (se quitan con un toque) y el campo para escribir otra. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampoOpcionEscrita(escritas: List<String>, texto: String, alCambiar: (String) -> Unit, alAnadir: () -> Unit, alQuitar: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (escritas.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                escritas.forEach { e ->
                    Surface(onClick = { alQuitar(e) }, color = AcentoSuave, shape = RoundedCornerShape(50), border = BorderStroke(2.dp, Acento)) {
                        Text("✓ $e  ✕", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Tinta, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = texto,
                onValueChange = alCambiar,
                placeholder = { Text("Escribe una opción o nota (bien hecho…)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { alAnadir() }),
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = alAnadir, enabled = texto.isNotBlank(), modifier = Modifier.heightIn(min = 52.dp)) {
                Text("Añadir opción", fontWeight = FontWeight.Bold, color = Tinta)
            }
        }
    }
}

@Composable
private fun BotonSinCambios(tamano: String?, habilitado: Boolean, compacto: Boolean, modifier: Modifier, alPulsar: () -> Unit) {
    OutlinedButton(
        onClick = alPulsar,
        enabled = habilitado,
        shape = RoundedCornerShape(if (compacto) 12.dp else 50.dp),
        border = BorderStroke(2.dp, if (habilitado) Acento else Color(0xFFE5E7EB)),
        contentPadding = PaddingValues(horizontal = 6.dp),
        modifier = modifier.heightIn(min = if (compacto) 52.dp else if (esMovil()) 54.dp else 64.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Continuar sin cambios",
                fontSize = if (compacto) 14.sp else if (esMovil()) 15.sp else 18.sp,
                fontWeight = FontWeight.Bold,
                color = Tinta,
                textAlign = TextAlign.Center,
                lineHeight = if (compacto) 16.sp else 20.sp,
            )
            tamano?.let { Text(it, fontSize = 12.sp, color = GrisTexto, maxLines = 1) }
        }
    }
}

@Composable
private fun BotonPrincipal(texto: String, flecha: Boolean, habilitado: Boolean, compacto: Boolean, modifier: Modifier, alPulsar: () -> Unit) {
    Button(
        onClick = alPulsar,
        enabled = habilitado,
        colors = ButtonDefaults.buttonColors(
            containerColor = Acento,
            contentColor = Color.White,
            disabledContainerColor = Color(0xFFEDEDED),
            disabledContentColor = Color(0xFF71717A),
        ),
        shape = RoundedCornerShape(if (compacto) 12.dp else 50.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = modifier.heightIn(min = if (compacto) 52.dp else if (esMovil()) 54.dp else 64.dp),
    ) {
        Text(
            texto,
            fontSize = if (compacto) 16.sp else if (esMovil()) 17.sp else 22.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (flecha) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(20.dp))
        }
    }
}

/** Las tarjetas de cada paso entran una detrás de otra, subiendo un poco y apareciendo. */
@Composable
private fun Modifier.aparicion(indice: Int): Modifier {
    val avance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(indice.coerceAtMost(12) * 35L)
        avance.animateTo(1f, tween(240))
    }
    return graphicsLayer {
        alpha = avance.value
        translationY = (1f - avance.value) * 30.dp.toPx()
    }
}

/**
 * Tarjeta de una elección: con foto (opciones de menú en el kiosko) o solo texto ([compacta]: camarero, ingredientes,
 * opciones). Con [quitar], marcarla es quitar algo: sale tachada y en rojo.
 */
@Composable
private fun TarjetaEleccion(
    titulo: String,
    detalle: String?,
    urlFoto: String?,
    @DrawableRes icono: Int?,
    marcada: Boolean,
    habilitada: Boolean,
    compacta: Boolean = false,
    quitar: Boolean = false,
    modifier: Modifier,
    alPulsar: () -> Unit,
) {
    val color = if (quitar) Rojo else Acento
    Surface(
        onClick = alPulsar,
        enabled = habilitada,
        color = if (marcada) (if (quitar) Color(0xFFFEE2E2) else AcentoSuave) else Color.White,
        shape = RoundedCornerShape(if (compacta) 14.dp else 18.dp),
        border = BorderStroke(if (marcada) 2.dp else 1.dp, if (marcada) color else Color(0xFFE5E7EB)),
        shadowElevation = if (marcada) 3.dp else 1.dp,
        modifier = modifier,
    ) {
        Box {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = if (compacta) 10.dp else 12.dp).heightIn(min = if (compacta) 44.dp else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (icono != null && !compacta) {
                    ImagenProducto(urlFoto, icono, Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(12.dp)), tamanoIcono = 0.55f)
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    titulo,
                    fontSize = if (compacta) 16.sp else 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (habilitada) Tinta else GrisTexto,
                    textAlign = TextAlign.Center,
                    textDecoration = if (quitar && marcada) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = if (marcada) 20.dp else 0.dp),
                )
                detalle?.let { Text(it, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GrisTexto) }
            }
            if (marcada) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(if (compacta) 20.dp else 28.dp).clip(CircleShape).background(color),
                    contentAlignment = Alignment.Center,
                ) { Text(if (quitar) "✕" else "✓", color = Color.White, fontWeight = FontWeight.Black, fontSize = if (compacta) 12.sp else 15.sp) }
            }
        }
    }
}

/** «Añadir extra»: texto, suplemento y −/+ para pedirlo una o varias veces. */
@Composable
private fun TarjetaExtraTexto(texto: String, suplemento: Long, veces: Int, modifier: Modifier, alCambiar: (Int) -> Unit) {
    Surface(
        onClick = { if (veces < MAX_VECES_EXTRA) alCambiar(veces + 1) },
        color = if (veces > 0) AcentoSuave else Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (veces > 0) 2.dp else 1.dp, if (veces > 0) Acento else Color(0xFFE5E7EB)),
        modifier = modifier,
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(texto + if (veces > 1) " ×$veces" else "", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Tinta, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (suplemento != 0L) textoSuplemento(suplemento) else "Gratis", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GrisTexto)
            Spacer(Modifier.height(6.dp))
            SelectorCantidad(veces, { alCambiar(it.coerceIn(0, MAX_VECES_EXTRA)) }, minimo = 0, tamano = 38.dp)
        }
    }
}

/** «Completa tu menú»: producto con su cantidad para añadirlo de una vez. */
@Composable
private fun TarjetaExtra(producto: Producto, urlFoto: String?, @DrawableRes icono: Int, cantidad: Int, modifier: Modifier, alCambiar: (Int) -> Unit) {
    Surface(
        color = if (cantidad > 0) AcentoSuave else Color.White,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(if (cantidad > 0) 3.dp else 1.dp, if (cantidad > 0) Acento else Color(0xFFE5E7EB)),
        modifier = modifier,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ImagenProducto(urlFoto, icono, Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(12.dp)), tamanoIcono = 0.55f)
            Spacer(Modifier.height(8.dp))
            Text(producto.nombre, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Tinta, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
            Text(euros(producto.precio), fontSize = 16.sp, fontWeight = FontWeight.Black, color = Tinta)
            Spacer(Modifier.height(6.dp))
            SelectorCantidad(cantidad, alCambiar, minimo = 0, tamano = 40.dp)
        }
    }
}

/** Botón redondo de la barra de abajo (volver, inicio), como en los autoservicios. */
@Composable
fun BotonRedondoKiosco(icono: ImageVector, descripcion: String, alPulsar: () -> Unit) {
    Surface(
        onClick = alPulsar,
        color = Color.White,
        shape = CircleShape,
        border = BorderStroke(2.dp, Color(0xFFD1D5DB)),
        modifier = Modifier.size(if (esMovil()) 54.dp else 62.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icono, descripcion, tint = Tinta, modifier = Modifier.size(30.dp)) }
    }
}
