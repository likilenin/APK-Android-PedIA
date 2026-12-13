package com.pedia.movil.datos

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.text.Normalizer
import java.time.LocalTime

// Las cuatro «pestañas» de «Nuevo pedido» de PedIA y lo que lleva cada una. Las reglas son las mismas que en PedIA
// (PedidoPanel, ClienteDelPedidoModal y CumpleanosModal); los importes definitivos los vuelve a calcular PedIA al crear el pedido.

enum class Destino(val etiqueta: String, val corta: String, val tipo: String) {
    NORMAL("Pedido normal", "Normal", "mesa"),
    DOMICILIO("Pedido a domicilio", "Domicilio", "delivery"),
    RECOGIDA("Pedido para recoger en el local", "Recoger", "recogida"),
    CUMPLEANOS("Cumpleaños", "Cumpleaños", "mesa");

    val paraLlevar get() = this == DOMICILIO || this == RECOGIDA
}

/** Cargo automático de PedIA (bolsa, servicio a domicilio): lo añade PedIA solo; aquí se enseña y entra en el total. */
@Serializable
data class Cargo(
    val id: String,
    val concepto: String,
    val importe: Long = 0,
    val tipos: List<String> = emptyList(),
)

/** «Coste extra»: algo que no está en la carta y se suma al precio. */
data class CosteExtra(val clave: Long, val concepto: String, val importe: Long)

@Serializable
data class Cliente(
    val id: Long,
    val nombre: String? = null,
    val telefono: String? = null,
    val direccion: String? = null,
    @SerialName("razon_social") val razonSocial: String? = null,
    val nif: String? = null,
    val email: String? = null,
)

/** Lo aceptado en la ventana del cliente (a domicilio o para recoger). */
data class DatosCliente(
    val id: Long? = null,
    val nombre: String = "",
    val telefono: String = "",
    val direccion: String = "",
    /** «HH:MM» o vacío; solo para recoger. */
    val horaRecogida: String = "",
    /** «Llevar en barra»: recogida que se entrega en la barra, con avisador si el local los usa. */
    val enBarra: Boolean = false,
    val avisador: Int? = null,
) {
    val hayDatos get() = nombre.isNotBlank() || telefono.isNotBlank()
}

// ---------- Buscar clientes (igual que PedIA) ----------

fun cifras(texto: String?): String = texto.orEmpty().filter { it.isDigit() }

/** «+34 600 11 22 33» y «600112233» son el mismo número. Con menos de 9 cifras no se compara. */
fun mismoTelefono(a: String?, b: String?): Boolean {
    val x = cifras(a)
    val y = cifras(b)
    return x.length >= 9 && y.length >= 9 && x.takeLast(9) == y.takeLast(9)
}

private val SOLO_TELEFONO = Regex("^[\\d\\s+().-]+$")

fun pareceTelefono(texto: String) = SOLO_TELEFONO.matches(texto.trim()) && cifras(texto).length >= 3

private fun plano(texto: String) = Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

fun filtrarClientes(clientes: List<Cliente>, texto: String): List<Cliente> {
    val buscado = plano(texto).trim()
    if (buscado.isEmpty()) return clientes
    fun datos(c: Cliente) = plano(listOfNotNull(c.nombre, c.direccion, c.razonSocial, c.nif, c.email).joinToString(" "))
    if (SOLO_TELEFONO.matches(buscado)) {
        val n = cifras(buscado)
        return clientes.filter { c ->
            (n.length >= 3 && (cifras(c.telefono).contains(n) || (n.length >= 9 && mismoTelefono(c.telefono, n)))) || datos(c).contains(buscado)
        }
    }
    val palabras = buscado.split(Regex("\\s+"))
    return clientes.filter { c ->
        val d = datos(c)
        val tel = cifras(c.telefono)
        palabras.all { p -> d.contains(p) || (p.length >= 3 && p.all { it.isDigit() } && tel.contains(p)) }
    }
}

// ---------- Hora de recogida ----------

/** Atajos de la ventana: minutos y su texto. */
val ATAJOS_HORA = listOf(15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "1 h")

/** «HH:MM» de dentro de [minutos], redondeada hacia arriba a múltiplos de 5. */
fun horaDentroDe(minutos: Int, ahora: LocalTime = LocalTime.now()): String {
    val total = (ahora.hour * 60 + ahora.minute + minutos + 4) / 5 * 5
    val m = total % 1440
    return "%02d:%02d".format(m / 60, m % 60)
}

fun horaValida(hora: String) = Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(hora)

// ---------- Pedido mínimo a domicilio ----------

/** «10», «10,50», «10.5» → céntimos; vacío o no válido: sin mínimo. */
fun minimoEnCentimos(valor: String?): Long {
    val n = valor.orEmpty().trim().replace(',', '.').toDoubleOrNull() ?: return 0
    return if (n > 0) Math.round(n * 100) else 0
}

// ---------- Cumpleaños ----------

@Serializable
data class ServicioCumple(val precio: Long = 0)

@Serializable
data class TramoCumple(val id: String, val precio: Long = 0, val min: Int = 0, val max: Int = 0)

@Serializable
data class ArticuloCumple(val id: String, val nombre: String, val precio: Long = 0)

/** Lo definido en PedIA (Productos > Cumpleaños): GET /api/cumpleanos. */
@Serializable
data class ConfigCumple(
    val servicio: ServicioCumple = ServicioCumple(),
    val tramos: List<TramoCumple> = emptyList(),
    val articulos: List<ArticuloCumple> = emptyList(),
)

@Serializable
data class LineaCumple(val clave: String, val concepto: String, val importe: Long = 0)

/** La cuenta que hace PedIA: GET /api/cumpleanos/calcular. */
@Serializable
data class CalculoCumple(
    val lineas: List<LineaCumple> = emptyList(),
    val total: Long = 0,
    val avisos: List<String> = emptyList(),
    val elegida: String? = null,
    val corresponde: String? = null,
)

/** El cumpleaños del pedido: lo que se manda a PedIA y la cuenta que devolvió. */
data class Cumple(
    val ninos: Int,
    val adultos: Int,
    val conTartaPizzeria: Boolean,
    /** null = la tarta que corresponde por el número de niños. */
    val tramoId: String?,
    /** Id de artículo → cantidad. */
    val articulos: Map<String, Int>,
    val calculo: CalculoCumple,
) {
    val personas get() = ninos + adultos
    val texto get() = "Cumpleaños · $ninos ${if (ninos == 1) "niño" else "niños"} y $adultos ${if (adultos == 1) "adulto" else "adultos"}"
}

/** La tarta que corresponde a esos niños: la primera cuyo máximo llega (si son más que la última, la última). */
fun tramoQueCorresponde(tramos: List<TramoCumple>, ninos: Int): TramoCumple? {
    val ordenados = tramos.sortedBy { it.min }
    if (ordenados.isEmpty() || ninos < 1) return null
    return ordenados.firstOrNull { it.max >= ninos } ?: ordenados.last()
}

/** Las que se pueden elegir: la que corresponde y las más grandes. */
fun tartasElegibles(tramos: List<TramoCumple>, ninos: Int): List<TramoCumple> {
    val ordenados = tramos.sortedBy { it.min }
    val corresponde = tramoQueCorresponde(ordenados, ninos) ?: return emptyList()
    return ordenados.drop(ordenados.indexOf(corresponde))
}

// ---------- Lo que se manda al crear el pedido además de las líneas ----------

/** Los campos propios de cada pestaña, con los mismos nombres que manda «Nuevo pedido» de PedIA. */
data class DatosNuevoPedido(
    val extras: List<CosteExtra> = emptyList(),
    val alergias: List<String> = emptyList(),
    val avisador: Int? = null,
    val cliente: DatosCliente? = null,
    val cumple: Cumple? = null,
) {
    fun ponerEn(cuerpo: JsonObjectBuilder) = with(cuerpo) {
        if (extras.isNotEmpty()) putJsonArray("extras") {
            extras.forEach { e -> addJsonObject { put("concepto", e.concepto); put("importe", e.importe) } }
        }
        if (alergias.isNotEmpty()) putJsonArray("alergias") { alergias.forEach { add(it) } }
        if (avisador != null) put("avisador", avisador)
        cliente?.let { c ->
            if (c.enBarra) put("llevar_barra", true)
            if (c.horaRecogida.isNotBlank()) put("hora_recogida", c.horaRecogida)
            if (c.direccion.isNotBlank()) put("direccion", c.direccion)
            if (c.hayDatos) putJsonObject("cliente") {
                c.id?.let { put("id", it) }
                put("nombre", c.nombre)
                put("telefono", c.telefono)
                put("guardar", true)
            }
        }
        cumple?.let { c ->
            putJsonObject("cumple") {
                put("personas", c.personas)
                put("ninos", c.ninos)
                put("adultos", c.adultos)
                if (!c.conTartaPizzeria) put("tarta", "cliente")
                c.tramoId?.let { put("tramo_id", it) }
                putJsonArray("articulos") {
                    c.articulos.filterValues { it > 0 }.forEach { (id, cantidad) -> addJsonObject { put("id", id); put("cantidad", cantidad) } }
                }
            }
        }
    }
}

/** «12,50» o «12.50» → céntimos; null si no es un importe válido. */
fun eurosACentimos(texto: String?): Long? {
    val n = texto.orEmpty().trim().replace(',', '.').toDoubleOrNull() ?: return null
    return if (n in 0.0..1_000_000.0) Math.round(n * 100) else null
}
