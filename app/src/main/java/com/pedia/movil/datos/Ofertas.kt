package com.pedia.movil.datos

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import java.time.LocalDate

/**
 * Oferta del kiosko (campo «ofertas» de GET /api/canales/kiosco/carta de PedIA): con su foto y su texto, y un regalo
 * cuando el pedido cumple la condición. Importes en céntimos.
 */
@Serializable
data class Oferta(
    val id: Long,
    val nombre: String,
    val texto: String? = null,
    @SerialName("foto_path") val fotoPath: String? = null,
    val desde: String? = null,
    val hasta: String? = null,
    val condicion: CondicionOferta = CondicionOferta(),
    val regalo: RegaloOferta? = null,
) {
    /** PedIA ya manda las vigentes; por si acaso, no se enseña una que ya ha terminado o aún no ha empezado. */
    fun vigente(hoy: LocalDate = LocalDate.now()): Boolean {
        val d = desde?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val h = hasta?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return (d == null || !hoy.isBefore(d)) && (h == null || !hoy.isAfter(h))
    }
}

@Serializable
data class CondicionOferta(
    /** "importe" (pedido de al menos [importeMinimo]) o "cantidad" ([cantidad] unidades de [familias], con [opcion] si la hay). */
    val tipo: String = "importe",
    @SerialName("importe_minimo") val importeMinimo: Long = 0,
    val cantidad: Int = 0,
    val familias: List<FamiliaOferta> = emptyList(),
    val opcion: String? = null,
    /** Un regalo por cada [cantidad] completa (PedIA lo puede mandar como true/false o 1/0). */
    val repetir: JsonElement? = null,
) {
    val repite get() = (repetir as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.intOrNull?.let { n -> n != 0 }) } ?: false
}

@Serializable
data class FamiliaOferta(val id: Long, val nombre: String = "")

@Serializable
data class RegaloOferta(
    val nombre: String,
    val cantidad: Int = 1,
    /** Producto del regalo; null si es un regalo escrito (un cortapizzas): entonces PedIA lo añade solo. */
    @SerialName("producto_id") val productoId: Long? = null,
    /** Lo que hay que elegir del regalo (como los grupos de un menú). */
    val pasos: List<GrupoProducto> = emptyList(),
) {
    /** Hay que preguntar cómo lo quiere y mandarlo como una línea más (PedIA lo pone a 0 €). */
    val seElige get() = productoId != null && pasos.isNotEmpty()
}

/** Cómo va una oferta con lo que hay en el pedido: cuántos regalos lleva y, si aún no, qué le falta. */
data class EstadoOferta(val oferta: Oferta, val regalos: Int, val mensaje: String)

private fun eur(centimos: Long) = String.format(java.util.Locale("es", "ES"), "%.2f €", centimos / 100.0).replace('.', ',')

/** Lo que se paga del pedido (sin los regalos) y las unidades que cuentan para la oferta. */
fun Oferta.evaluar(lineas: List<LineaCarrito>): EstadoOferta {
    val pagadas = lineas.filter { it.regaloDe == null }
    val regalo = regalo
    val nombreRegalo = regalo?.nombre ?: nombre
    val porVez = (regalo?.cantidad ?: 1).coerceAtLeast(1)
    val textoRegalo = { n: Int -> (if (n > 1) "$n × " else "") + nombreRegalo }
    return when (condicion.tipo) {
        "cantidad" -> {
            val familias = condicion.familias.map { it.id }.toSet()
            val opcion = condicion.opcion?.takeIf { it.isNotBlank() }?.let(::claveTexto)
            val unidades = pagadas.filter { l ->
                l.producto.categoriaId in familias && (opcion == null || l.textosElegidos().any { claveTexto(it) == opcion })
            }.sumOf { it.cantidad }
            val necesarias = condicion.cantidad.coerceAtLeast(1)
            val veces = if (condicion.repite) unidades / necesarias else if (unidades >= necesarias) 1 else 0
            val regalos = veces * porVez
            val mensaje = if (regalos > 0) "¡Llevas de regalo: ${textoRegalo(regalos)}!"
            else {
                val faltan = necesarias - unidades
                val queCosa = condicion.familias.joinToString(" o ") { it.nombre.lowercase() }.ifBlank { "productos" } +
                    (condicion.opcion?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
                "Añade $faltan de $queCosa y llévate de regalo: ${textoRegalo(porVez)}"
            }
            EstadoOferta(this, regalos, mensaje)
        }
        else -> {
            val importe = pagadas.sumOf { it.subtotal }
            val regalos = if (importe >= condicion.importeMinimo) porVez else 0
            val mensaje = if (regalos > 0) "¡Llevas de regalo: ${textoRegalo(regalos)}!"
            else "Te faltan ${eur(condicion.importeMinimo - importe)} para llevarte de regalo: ${textoRegalo(porVez)}"
            EstadoOferta(this, regalos, mensaje)
        }
    }
}

/** Textos de lo elegido en la línea (opciones de menú y modificaciones), para comparar con la opción de una oferta. */
private fun LineaCarrito.textosElegidos(): List<String> =
    producto.grupos.flatMap { it.opciones }.filter { it.id in selecciones }.map { it.texto } + opcionesMarcadas

/** El producto del regalo, para preguntar sus pasos con el mismo carrusel que un menú. */
fun RegaloOferta.comoProducto(): Producto? = productoId?.let { id ->
    Producto(id = id, categoriaId = -1, nombre = nombre, precio = 0, grupos = pasos)
}
