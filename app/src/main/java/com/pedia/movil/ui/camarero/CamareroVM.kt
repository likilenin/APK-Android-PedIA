package com.pedia.movil.ui.camarero

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pedia.movil.datos.Ajustes
import com.pedia.movil.datos.Camarero
import com.pedia.movil.datos.Cargo
import com.pedia.movil.datos.Carta
import com.pedia.movil.datos.Cartas
import com.pedia.movil.datos.CosteExtra
import com.pedia.movil.datos.Cumple
import com.pedia.movil.datos.DatosCliente
import com.pedia.movil.datos.DatosNuevoPedido
import com.pedia.movil.datos.Destino
import com.pedia.movil.datos.ErrorPedia
import com.pedia.movil.datos.ItemPedido
import com.pedia.movil.datos.LineaCarrito
import com.pedia.movil.datos.Pedido
import com.pedia.movil.datos.Producto
import com.pedia.movil.datos.anadir
import com.pedia.movil.datos.cambiarCantidad
import com.pedia.movil.datos.codigoMesa
import com.pedia.movil.datos.mensajeUsuario
import com.pedia.movil.datos.sustituir
import kotlinx.coroutines.launch
import java.util.UUID

/** La ventana que hay que enseñar antes de poder mandar el pedido. */
enum class Ventana { CLIENTE, AVISADOR, CUMPLE, MINIMO, MESA_OCUPADA }

class CamareroVM(private val ajustes: Ajustes) : ViewModel() {
    /** La carta del local (canal «barra» de PedIA), ya cargada al arrancar la app; ver Cartas. */
    val carta get() = Cartas.local.carta
    val errorCarta get() = Cartas.local.error

    /** Pedido abierto de cada mesa ocupada (el más reciente, como hace PedIA). */
    /** Todos los pedidos vivos de cada mesa, del más antiguo al más reciente. */
    private var pedidosDeCadaMesa by mutableStateOf<Map<String, List<Pedido>>>(emptyMap())

    /** El que se ha elegido ver en la mesa abierta cuando tiene varios (null: el más reciente). */
    var pedidoElegido by mutableStateOf<Long?>(null)

    /** El pedido que se enseña de cada mesa. */
    val pedidosPorMesa: Map<String, Pedido>
        get() = pedidosDeCadaMesa.mapValues { (mesa, pedidos) -> pedidos.firstOrNull { mesa == mesaAbierta && it.id == pedidoElegido } ?: pedidos.last() }

    fun pedidosDe(mesa: String?) = mesa?.let { pedidosDeCadaMesa[it] }.orEmpty()
    var conectado by mutableStateOf<Boolean?>(null)
        private set
    var errorConexion by mutableStateOf<String?>(null)
        private set

    var mesaAbierta by mutableStateOf<String?>(null)
        private set

    /** Zona que se está viendo en la pantalla de mesas (por su nombre: si PedIA quita una zona, no se salta a otra). */
    var zonaElegida by mutableStateOf<String?>(null)

    /** Lo que se está apuntando para la mesa abierta y aún no se ha mandado a cocina. */
    val nuevas = mutableStateListOf<LineaCarrito>()
    var enviando by mutableStateOf(false)
        private set
    var ocupado by mutableStateOf(false)
        private set

    /** Camareros de PedIA (Ajustes > Personal). Vacía si PedIA no tiene ninguno: se usa el nombre fijo de Ajustes. */
    var camareros by mutableStateOf<List<Camarero>>(emptyList())
        private set
    var errorCamareros by mutableStateOf<String?>(null)
        private set

    /** El fallo de la lista de camareros es que PedIA pide token de dispositivo. */
    var faltaToken by mutableStateOf(false)
        private set

    /** Quién está usando ahora el dispositivo (null: nadie elegido o PedIA sin lista de camareros). */
    var camarero by mutableStateOf<Camarero?>(null)
        private set

    /** Se enseña «¿Quién eres?» al entrar en el modo camarero y al pulsar «Cambiar de camarero». */
    var eligiendoCamarero by mutableStateOf(true)
        private set

    /** Enseñar solo las mesas de este camarero (y las libres). */
    var soloMias by mutableStateOf(false)

    /** Mensaje corto para la barra inferior ("Comanda enviada"...). */
    var aviso by mutableStateOf<String?>(null)

    private val api get() = ajustes.api()

    // ---------- «Nuevo pedido»: las cuatro pestañas de PedIA ----------

    var destino by mutableStateOf(Destino.NORMAL)
        private set
    /** Costes extra apuntados (van con el envío). */
    val extras = mutableStateListOf<CosteExtra>()
    var alergias by mutableStateOf<List<String>>(emptyList())
    var avisador by mutableStateOf<Int?>(null)
    /** «Sin avisador» también es una respuesta: no se vuelve a preguntar. */
    private var avisadorDecidido = false
    var datosCliente by mutableStateOf(DatosCliente())
    var cumple by mutableStateOf<Cumple?>(null)
        private set
    var ventana by mutableStateOf<Ventana?>(null)

    /** Dónde se está en la carta (se conserva al pasar de «Carta» a «Comanda»). */
    var familia by mutableStateOf<Long?>(null)
    var subfamilia by mutableStateOf<Long?>(null)
    var carpeta by mutableStateOf<String?>(null)

    /** La clave del último envío: mientras el pedido sea el mismo, repetirlo tras un corte no lo duplica. */
    private var envio: Pair<String, String>? = null
    private var siguienteExtra = 0L

    /** El pedido de la mesa al que se le añadirían cosas (solo en «Pedido normal»; los demás son pedidos nuevos). */
    fun pedidoAbierto() = if (destino == Destino.NORMAL) pedidoDe(mesaAbierta) else null

    val hayAlgo get() = nuevas.isNotEmpty() || extras.isNotEmpty() || cumple != null

    /** Lo que PedIA cobrará solo (bolsa, servicio a domicilio) según el destino. */
    fun cargosDelPedido(): List<Cargo> {
        if (!destino.paraLlevar || !hayAlgo) return emptyList()
        return carta?.cargos.orEmpty().filter { destino.tipo in it.tipos && it.importe > 0 }
    }

    /** Lo pedido sin los cargos (es lo que PedIA compara con el pedido mínimo a domicilio). */
    fun subtotal() = nuevas.sumOf { it.subtotal } + extras.sumOf { it.importe } + (cumple?.calculo?.total ?: 0L)

    fun totalNuevo() = subtotal() + cargosDelPedido().sumOf { it.importe }

    fun elegirDestino(nuevo: Destino) {
        if (nuevo == destino) {
            if (nuevo == Destino.CUMPLEANOS && cumple == null) ventana = Ventana.CUMPLE
            return
        }
        destino = nuevo
        // Como en PedIA: al cambiar de pestaña el cumpleaños se quita; el resto se conserva.
        cumple = null
        if (!nuevo.paraLlevar) datosCliente = DatosCliente()
        if (nuevo == Destino.CUMPLEANOS) ventana = Ventana.CUMPLE
    }

    fun ponerCumple(nuevo: Cumple?) {
        cumple = nuevo
        ventana = null
    }

    fun elegirAvisador(numero: Int?) {
        avisador = numero
        avisadorDecidido = true
    }

    fun anadirExtra(concepto: String, importe: Long) {
        extras.add(CosteExtra(++siguienteExtra, concepto.trim().take(80), importe))
    }

    /** «Cancelar»: se vacía lo que se estaba apuntando. */
    fun vaciarPedido() {
        nuevas.clear()
        extras.clear()
        alergias = emptyList()
        avisador = null
        avisadorDecidido = false
        datosCliente = DatosCliente()
        cumple = null
        destino = Destino.NORMAL
        ventana = null
        envio = null
    }

    private val porAntiguedad = compareBy<Pedido>({ it.creadoEn }, { it.id })

    private fun limpiarMesa() {
        vaciarPedido()
        pedidoElegido = null
        familia = null
        subfamilia = null
        carpeta = null
    }

    fun cargarCarta() = Cartas.cargarLocal(ajustes)

    /** Pide a PedIA los camareros. Sin ninguno (o sin la función), se sigue con el nombre fijo de Ajustes. */
    suspend fun cargarCamareros() {
        try {
            val lista = api.camareros()
            camareros = lista
            errorCamareros = null
            faltaToken = false
            if (lista.isEmpty()) {
                camarero = null
                eligiendoCamarero = false
            } else {
                // Si ya había uno elegido, se actualiza por si PedIA lo ha cambiado o dado de baja.
                camarero = camarero?.let { actual -> lista.firstOrNull { it.id == actual.id } }
            }
        } catch (e: Exception) {
            errorCamareros = e.mensajeUsuario()
            faltaToken = (e as? ErrorPedia)?.faltaToken == true
        }
    }

    fun elegirCamarero(elegido: Camarero) {
        camarero = elegido
        ajustes.camareroId = elegido.id
        ajustes.nombreCamarero = elegido.nombre
        soloMias = false
        eligiendoCamarero = false
    }

    fun cambiarDeCamarero() {
        mesaAbierta = null
        limpiarMesa()
        eligiendoCamarero = true
        soloMias = false
    }

    /** Sin camarero elegido (no hay conexión con PedIA para ver la lista): se sigue con el nombre fijo de Ajustes. */
    fun seguirSinElegir() {
        camarero = null
        eligiendoCamarero = false
    }

    fun esMia(pedido: Pedido) = camarero != null && pedido.camareroId == camarero?.id

    /** Esta comanda pasa a ser de este camarero (cualquiera puede coger la de otro). */
    fun cogerComanda(pedido: Pedido) {
        val yo = camarero ?: return
        pasarComanda(pedido, yo)
    }

    fun pasarComanda(pedido: Pedido, a: Camarero) =
        accion("✓ Comanda de la mesa ${codigoMesa(pedido.mesaNumero) ?: ""} para ${a.nombre}") { api.cambiarCamarero(pedido.id, a.id) }

    suspend fun refrescarMesas() {
        try {
            val lista = api.pedidosDeMesaActivos()
            pedidosDeCadaMesa = lista
                .mapNotNull { p -> codigoMesa(p.mesaNumero)?.let { it to p } }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, pedidos) -> pedidos.sortedWith(porAntiguedad) }
            conectado = true
            errorConexion = null
            if (carta == null) cargarCarta()
        } catch (e: Exception) {
            conectado = false
            errorConexion = e.mensajeUsuario()
        }
    }

    fun pedidoDe(mesa: String?) = mesa?.let { pedidosPorMesa[it] }

    fun abrirMesa(mesa: String) {
        limpiarMesa()
        mesaAbierta = mesa
        // Al ir a pedir se vuelve a leer la carta: una baja o un alta en PedIA se ve enseguida.
        cargarCarta()
    }

    fun cerrarMesa() {
        limpiarMesa()
        mesaAbierta = null
    }

    fun anadir(producto: Producto, cantidad: Int = 1, notas: String = "", selecciones: List<Long> = emptyList()) =
        nuevas.anadir(LineaCarrito(producto, cantidad, notas, selecciones))

    /** Añade la línea tal como sale de la ficha, con lo marcado, para poder volver a abrirla y editarla. */
    fun anadir(linea: LineaCarrito) = nuevas.anadir(linea)

    fun cambiarCantidad(clave: String, delta: Int) = nuevas.cambiarCantidad(clave, delta)

    /** Cambia una línea por enviar por su versión editada; con [soloUna], se separa una unidad con los cambios. */
    fun editarLinea(clave: String, nueva: LineaCarrito, soloUna: Boolean) {
        val linea = nuevas.firstOrNull { it.clave == clave } ?: return
        if (soloUna && linea.cantidad > 1) {
            nuevas.cambiarCantidad(clave, -1)
            nuevas.anadir(nueva.copy(cantidad = 1))
        } else {
            nuevas.sustituir(clave, nueva)
        }
    }

    /** Cambia lo que pide el cliente en una línea por enviar; con [soloUna], se separa una unidad con ese texto. */
    fun editarNota(clave: String, notas: String, soloUna: Boolean) {
        val linea = nuevas.firstOrNull { it.clave == clave } ?: return
        editarLinea(clave, linea.copy(notas = notas.trim()), soloUna)
    }

    private fun actualizarPedido(pedido: Pedido) {
        val mesa = codigoMesa(pedido.mesaNumero)
        val sinEste = pedidosDeCadaMesa.mapValues { (_, pedidos) -> pedidos.filter { it.id != pedido.id } }.filterValues { it.isNotEmpty() }
        pedidosDeCadaMesa = if (mesa != null && pedido.estado in listOf("pendiente", "aceptado", "en_preparacion", "listo"))
            sinEste + (mesa to (sinEste[mesa].orEmpty() + pedido).sortedWith(porAntiguedad)) else sinEste
    }

    /**
     * «Aceptar pedido»: primero lo que PedIA pregunta antes de crear un pedido (cumpleaños, cliente, avisador);
     * cuando no falta nada, se manda. Las ventanas vuelven a llamar a [seguir] al contestarse.
     */
    fun aceptarPedido() {
        val mesa = mesaAbierta ?: return
        if (enviando || !hayAlgo) return
        val c = carta
        when {
            destino == Destino.CUMPLEANOS && cumple == null -> ventana = Ventana.CUMPLE
            destino == Destino.CUMPLEANOS && c?.aceptaCumple != true ->
                aviso = "✗ Este PedIA todavía no acepta cumpleaños desde la app: actualiza PedIA o tómalo en el TPV"
            destino == Destino.CUMPLEANOS && pedidoDe(mesa) != null -> ventana = Ventana.MESA_OCUPADA
            destino.paraLlevar -> ventana = Ventana.CLIENTE
            faltaAvisador() -> ventana = Ventana.AVISADOR
            else -> enviar()
        }
    }

    /** PedIA pregunta el avisador en un pedido nuevo del local si se usan y aún no se ha dicho. */
    private fun faltaAvisador(): Boolean {
        val c = carta ?: return false
        return destino == Destino.NORMAL && pedidoAbierto() == null && c.mostrarAvisador && c.avisadores > 0 &&
            !avisadorDecidido && avisador == null
    }

    /** Contestada una ventana: se sigue con el envío. */
    fun seguir(desde: Ventana) {
        ventana = null
        val minimo = carta?.pedidoMinimo ?: 0L
        if (desde == Ventana.CLIENTE && destino == Destino.DOMICILIO && minimo > 0 && subtotal() < minimo) {
            ventana = Ventana.MINIMO
            return
        }
        enviar()
    }

    // Manda a PedIA lo apuntado: si es un «Pedido normal» de una mesa que ya tiene pedido se le añaden las
    // cosas; si no, se crea el pedido. Antes de crear uno de mesa se vuelve a mirar si otro camarero acaba de
    // abrir esa mesa, para no duplicar pedidos.
    private fun enviar() {
        val mesa = mesaAbierta ?: return
        if (!hayAlgo || enviando) return
        enviando = true
        val donde = destino
        // La línea que se está mandando cuando la mesa ya tiene pedido: si PedIA la rechaza por no disponible, es esa.
        var mandando: LineaCarrito? = null
        viewModelScope.launch {
            try {
                refrescarMesas()
                val existente = if (donde == Destino.NORMAL) pedidosPorMesa[mesa] else null
                if (existente == null) {
                    // Con camarero de PedIA, PedIA ya escribe su nombre en el ticket; si no, va como nota.
                    val notas = if (camarero != null) null
                    else ajustes.nombreCamarero.takeIf { it.isNotBlank() }?.let { "Camarero: $it" }
                    val datos = DatosNuevoPedido(
                        extras = extras.toList(),
                        alergias = alergias,
                        avisador = when {
                            donde == Destino.NORMAL -> avisador
                            donde == Destino.RECOGIDA && datosCliente.enBarra -> datosCliente.avisador
                            else -> null
                        },
                        cliente = datosCliente.takeIf { donde.paraLlevar },
                        cumple = cumple.takeIf { donde == Destino.CUMPLEANOS },
                    )
                    val mesaDelPedido = mesa.takeUnless { donde.paraLlevar }
                    val huella = listOf(donde, mesaDelPedido, nuevas.map { it.clave to it.cantidad }, datos).toString()
                    val clave = envio?.takeIf { it.first == huella }?.second ?: UUID.randomUUID().toString()
                    envio = huella to clave
                    val creado = api.crearPedido(
                        donde.tipo, mesaDelPedido, notas, nuevas.toList(),
                        origen = "camarero", camareroId = camarero?.id, nuevo = datos, claveEnvio = clave,
                    )
                    if (!donde.paraLlevar) actualizarPedido(creado)
                    aviso = when (donde) {
                        Destino.DOMICILIO -> "✓ Pedido a domicilio nº ${creado.numeroDia ?: creado.id} enviado"
                        Destino.RECOGIDA -> "✓ Pedido para recoger nº ${creado.numeroDia ?: creado.id} enviado"
                        Destino.CUMPLEANOS -> "✓ Cumpleaños de la mesa $mesa enviado"
                        Destino.NORMAL -> "✓ Comanda de la mesa $mesa enviada a cocina"
                    }
                } else {
                    // Una a una, quitando de la lista lo que ya ha llegado: si algo falla a
                    // medias, lo que queda en pantalla es justo lo que falta por enviar.
                    while (nuevas.isNotEmpty()) {
                        mandando = nuevas.first()
                        actualizarPedido(api.anadirItem(existente.id, nuevas.first()))
                        nuevas.removeAt(0)
                    }
                    mandando = null
                    while (extras.isNotEmpty()) {
                        actualizarPedido(api.anadirCosteExtra(existente.id, extras.first().concepto, extras.first().importe))
                        extras.removeAt(0)
                    }
                    aviso = "✓ Comanda de la mesa $mesa enviada a cocina"
                }
                limpiarMesa()
                mesaAbierta = null
            } catch (e: Exception) {
                if (e is ErrorPedia && e.productoNoDisponible) {
                    // Se ha dado de baja (o no es de esta carta) desde que se apuntó: se quita y se vuelve a leer la carta.
                    val fresca = Cartas.recargarLocal(ajustes)
                    val porId = fresca?.productos?.associateBy { it.id }.orEmpty()
                    val fuera = nuevas.filter { l -> l == mandando || (fresca != null && porId[l.producto.id]?.estaDisponible != true) }
                    nuevas.removeAll(fuera)
                    val motivo = e.mensajeUsuario().trimEnd().let { if (it.endsWith(".") || it.endsWith("!")) it else "$it." }
                    aviso = "✗ $motivo" + if (fuera.isNotEmpty()) " Se ha quitado de la comanda." else ""
                } else {
                    aviso = "✗ No se ha enviado: ${e.mensajeUsuario()}"
                }
            } finally {
                enviando = false
            }
        }
    }

    private fun accion(textoOk: String?, cerrar: Boolean = false, bloque: suspend () -> Pedido?) {
        if (ocupado) return
        ocupado = true
        viewModelScope.launch {
            try {
                bloque()?.let(::actualizarPedido)
                textoOk?.let { aviso = it }
                if (cerrar) cerrarMesa()
            } catch (e: Exception) {
                aviso = "✗ ${e.mensajeUsuario()}"
            } finally {
                ocupado = false
            }
        }
    }

    fun quitarUnaEnviada(pedido: Pedido, item: ItemPedido) = accion(null) {
        if (item.cantidad <= 1) api.eliminarItem(pedido.id, item.id)
        else api.cambiarCantidadItem(pedido.id, item.id, item.cantidad - 1)
    }

    fun eliminarEnviada(pedido: Pedido, item: ItemPedido) = accion(null) { api.eliminarItem(pedido.id, item.id) }

    fun editarNotaEnviada(pedido: Pedido, item: ItemPedido, notas: String) =
        accion("✓ Cambio guardado en PedIA. Avisa a cocina: no se vuelve a imprimir") {
            api.cambiarNotasItem(pedido.id, item.id, notas.trim())
        }

    fun cobrarEnEfectivo(pedido: Pedido) =
        accion("✓ Mesa ${pedido.mesaNumero} cobrada en efectivo") { api.marcarPagado(pedido.id) }

    fun cerrarComanda(pedido: Pedido) =
        accion("✓ Comanda de la mesa ${pedido.mesaNumero} cerrada: ticket impreso en PedIA", cerrar = true) {
            api.cerrarComanda(pedido.id)
            null
        }

    fun liberarMesa(pedido: Pedido) =
        accion("✓ Mesa ${pedido.mesaNumero} libre", cerrar = true) { api.liberarMesa(pedido.id) }

    fun cambiarDeMesa(pedido: Pedido, nueva: String) = accion("✓ Pedido pasado a la mesa $nueva", cerrar = true) {
        api.cambiarMesa(pedido.id, nueva)
    }
}
