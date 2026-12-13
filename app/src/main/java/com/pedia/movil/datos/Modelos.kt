package com.pedia.movil.datos

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Mismos datos (y nombres de campo) que devuelve la API de PedIA. Los precios van en
// céntimos, como en PedIA.

@Serializable
data class Categoria(
    val id: Long,
    val nombre: String,
    val orden: Int = 0,
    @Serializable(with = IntFlexible::class) val activo: Int = 1,
    /** 1 si la familia está de baja temporal: sus productos vienen con de_baja = 1. */
    @SerialName("de_baja") @Serializable(with = IntFlexible::class) val deBaja: Int = 0,
    /** Color de la ficha en PedIA («#rrggbb» o null). */
    val color: String? = null,
    /** Subfamilias (solo se usan en el local), en su orden. */
    val subfamilias: List<Subfamilia> = emptyList(),
)

@Serializable
data class Subfamilia(val id: Long, val nombre: String, val icono: String? = null, val color: String? = null)

@Serializable
data class Producto(
    val id: Long,
    @SerialName("categoria_id") val categoriaId: Long,
    val nombre: String,
    val descripcion: String? = null,
    val precio: Long,
    @SerialName("foto_path") val fotoPath: String? = null,
    @Serializable(with = IntFlexible::class) val disponible: Int = 1,
    /** 1 si está de baja temporal en PedIA (él o su familia): se enseña en gris, «No disponible hoy». */
    @SerialName("de_baja") @Serializable(with = IntFlexible::class) val deBaja: Int = 0,
    val orden: Int = 0,
    val opciones: List<String> = emptyList(),
    /** Menús: grupos de opciones que hay que elegir al pedirlo ("Bebida", "Patatas"...). */
    val grupos: List<GrupoProducto> = emptyList(),
    /** Lo que lleva (se puede quitar al pedirlo: "sin queso"). */
    val ingredientes: List<String> = emptyList(),
    /** Claves de los alérgenos que contiene (los 14 de la UE). */
    val alergenos: List<String> = emptyList(),
    /** 1 = el dueño ha revisado los alérgenos de este producto; 0 = lo cargado es, como mucho, un borrador. */
    @SerialName("alergenos_revisados") @Serializable(with = IntFlexible::class) val alergenosRevisados: Int = 0,
    /** Extras con suplemento que se pueden añadir ("extra de bacón +1,40 €"), de su grupo «Ingredientes extra» o de su familia. */
    @SerialName("extras_disponibles") val extrasDisponibles: List<ExtraProducto> = emptyList(),
    /** Nombres propios y orden de los pasos fijos del carrusel de pedido (los configura el dueño en PedIA). */
    @SerialName("titulos_pasos") val titulosPasos: TitulosPasos = TitulosPasos(),
    @SerialName("subfamilia_id") val subfamiliaId: Long? = null,
    /** Los productos de una familia con el mismo «grupo_barra» salen juntos en una carpeta. */
    @SerialName("grupo_barra") val grupoBarra: String? = null,
    val color: String? = null,
    /** Artículo de precio libre: se escribe qué es y cuánto cuesta. */
    @SerialName("precio_libre") @Serializable(with = BoolFlexible::class) val precioLibre: Boolean = false,
) {
    val estaDisponible get() = disponible == 1 && deBaja == 0

    /** Por qué no se puede pedir: de baja hoy o agotado. */
    val textoNoDisponible get() = if (deBaja == 1) "No disponible hoy" else "Agotado"
    val esMenu get() = grupos.isNotEmpty()

    /**
     * Grupos que son un paso del carrusel. El grupo «Ingredientes extra» opcional no lo es cuando el producto tiene
     * sus extras en el paso «Añadir extra» (así lo hace PedIA).
     */
    val gruposVisibles
        get() = grupos.filterNot { g -> extrasDisponibles.isNotEmpty() && !g.obligatorio && claveTexto(g.nombre) == "ingredientes extra" }

    /** ¿Hay algo que elegir, quitar o añadir? Si no, se pide con un toque, sin abrir el carrusel. */
    val tieneAsistente
        get() = gruposVisibles.isNotEmpty() || opciones.isNotEmpty() || ingredientesQuitables.isNotEmpty() || extrasDisponibles.isNotEmpty()
}

@Serializable
data class ExtraProducto(
    val texto: String,
    val suplemento: Long = 0,
    /** Es el extra de uno de los ingredientes del producto: se pide en el paso de ingredientes («Sin» / «Extra»). */
    @Serializable(with = BoolFlexible::class) val ingrediente: Boolean = false,
)

/** Los pasos fijos del carrusel de un producto: nombre propio de cada uno y orden de todos los pasos ("#" = el siguiente grupo). */
@Serializable
data class TitulosPasos(
    val ingredientes: String? = null,
    val extras: String? = null,
    val opciones: String? = null,
    val orden: List<String> = emptyList(),
)

/** Un grupo que solo sale si en otro grupo (anterior) se ha elegido cierta opción (por nombres). */
@Serializable
data class SoloSi(val grupo: String, val opcion: String)

/** "Bacón" x2 -> "doble extra bacón"; x1 -> "extra bacón". Es el texto que PedIA escribe en la nota de la línea (sin el importe). */
fun textoExtra(texto: String, veces: Int): String {
    val base = (if (Regex("^extra\\b", RegexOption.IGNORE_CASE).containsMatchIn(texto)) texto else "extra $texto").lowercase()
    val prefijo = when {
        veces <= 1 -> ""
        veces == 2 -> "doble "
        veces == 3 -> "triple "
        else -> "${veces}x "
    }
    return prefijo + base
}

@Serializable
data class GrupoProducto(
    val id: Long,
    val nombre: String,
    @Serializable(with = BoolFlexible::class) val obligatorio: Boolean = true,
    @SerialName("max_selecciones") val maxSelecciones: Int = 1,
    val opciones: List<OpcionGrupo> = emptyList(),
    @SerialName("solo_si") val soloSi: SoloSi? = null,
)

@Serializable
data class OpcionGrupo(
    val id: Long,
    val texto: String,
    /** Céntimos que suma al precio del menú (puede ser 0). */
    val suplemento: Long = 0,
    @Serializable(with = BoolFlexible::class) val agotada: Boolean = false,
    /** Producto de la carta al que corresponde la opción, si está enlazado en PedIA. */
    @SerialName("producto_id") val productoId: Long? = null,
    /** Ingredientes de esa opción (si es un producto de la carta): se pueden quitar al elegirla. */
    val ingredientes: List<String> = emptyList(),
)

@Serializable
data class ItemPedido(
    val id: Long,
    @SerialName("producto_id") val productoId: Long,
    val cantidad: Int = 1,
    @SerialName("precio_unitario") val precioUnitario: Long = 0,
    val notas: String? = null,
    @SerialName("producto_nombre") val productoNombre: String? = null,
    @SerialName("producto_iva_porcentaje") val productoIvaPorcentaje: Double? = null,
)

@Serializable
data class Pedido(
    val id: Long,
    val tipo: String,
    @SerialName("mesa_numero") val mesaNumero: String? = null,
    val estado: String = "pendiente",
    @SerialName("estado_pago") val estadoPago: String = "pendiente",
    val total: Long = 0,
    val notas: String? = null,
    @SerialName("numero_dia") val numeroDia: Int? = null,
    @SerialName("created_at") val creadoEn: String = "",
    /** 1 si PedIA tiene la comanda retenida hasta que se cobre. */
    @SerialName("cocina_retenida") @Serializable(with = IntFlexible::class) val cocinaRetenida: Int = 0,
    val impresion: ImpresionPedido? = null,
    val items: List<ItemPedido> = emptyList(),
    /** Camarero que cogió la comanda (lista de Ajustes > Personal de PedIA); null si no tiene. */
    @SerialName("camarero_id") val camareroId: Long? = null,
    @SerialName("camarero_nombre") val camareroNombre: String? = null,
    /** «cumpleanos» en una cuenta de cumpleaños. */
    val evento: String? = null,
) {
    val pagado get() = estadoPago == "pagado"
    val unidades get() = items.sumOf { it.cantidad }
}

/** Un camarero de la lista de PedIA (Ajustes > Personal): solo un nombre para saber quién coge cada comanda. */
@Serializable
data class Camarero(
    val id: Long,
    val nombre: String,
    @Serializable(with = IntFlexible::class) val activo: Int = 1,
)

/** Respuesta de GET /api/pedidos/:id/ticket de PedIA (cuando lo tenga). */
@Serializable
data class TicketRemoto(
    val texto: String,
    @SerialName("qr_url") val qrUrl: String? = null,
    @SerialName("escpos_base64") val escposBase64: String? = null,
)

@Serializable
data class EntradaConfig(
    val clave: String,
    val valor: String? = null,
)

/** Una zona del local (Terraza, Salón, Barra) con sus mesas: [prefijo] y número ("T1", "T2"...). */
data class ZonaMesas(val nombre: String, val prefijo: String, val cantidad: Int) {
    val mesas get() = (1..cantidad).map { "$prefijo$it" }
}

/** Código de una mesa tal como lo guarda PedIA: sin espacios y en mayúsculas ("t 3" → "T3"). */
fun codigoMesa(texto: String?): String? = texto?.filterNot { it.isWhitespace() }?.uppercase()?.ifEmpty { null }

/** Carta lista para mostrar: solo categorías activas con productos, en el orden de PedIA. */
data class Carta(
    val categorias: List<Categoria>,
    val productos: List<Producto>,
    val nombreLocal: String,
    /** Zonas del local con sus mesas, en el orden en que se enseñan. */
    val zonas: List<ZonaMesas>,
    /** IVA general de PedIA (%), el que se usa en el ticket para los productos sin IVA propio. */
    val ivaGeneral: Double = 10.0,
    /** Ofertas del kiosko (solo en la carta del kiosko). */
    val ofertas: List<Oferta> = emptyList(),
    /** Salvapantallas del kiosko, tal como lo manda PedIA (solo en la carta del kiosko). */
    val salvapantallas: Salvapantallas? = null,
    /** Lo de «Nuevo pedido» (solo en la carta del local): cargos automáticos, avisadores y mínimo a domicilio. */
    val cargos: List<Cargo> = emptyList(),
    val avisadores: Int = 0,
    val mostrarAvisador: Boolean = true,
    val pedidoMinimo: Long = 0,
    /** PedIA acepta desde esta app el cumpleaños y «Llevar en barra» (si no, los descartaría sin avisar). */
    val aceptaCumple: Boolean = false,
) {
    fun productosDe(categoriaId: Long?) = productos.filter { it.categoriaId == categoriaId }

    /**
     * Ingredientes que se pueden quitar a una opción de menú ("Sin queso"...): los del producto de la
     * carta enlazado o, si no está enlazado, los del producto que se llama igual.
     */
    fun ingredientesDe(opcion: OpcionGrupo): List<String> = productoDe(opcion)?.opciones.orEmpty()

    /** Producto de la carta que corresponde a una opción de menú: el enlazado en PedIA o el que se llama igual. */
    fun productoDe(opcion: OpcionGrupo): Producto? {
        val nombre = opcion.texto.trim().lowercase()
        return productos.firstOrNull { it.id == opcion.productoId }
            ?: productos.firstOrNull { it.nombre.trim().lowercase() == nombre }
    }
}

/** Cómo fue la última impresión del ticket del pedido en la impresora de PedIA. */
@Serializable
data class ImpresionPedido(
    val estado: String? = null,
    @SerialName("ultimo_error") val ultimoError: String? = null,
)

/** Una línea del pedido que se está preparando en la tablet (aún sin enviar a PedIA). */
data class LineaCarrito(
    val producto: Producto,
    val cantidad: Int,
    val notas: String = "",
    /** Menús: ids de las opciones elegidas en cada grupo (PedIA calcula el precio con ellas). */
    val selecciones: List<Long> = emptyList(),
    /** Lo marcado en la ficha, para poder volver a abrirla: opciones del producto... */
    val opcionesMarcadas: Set<String> = emptySet(),
    /** ...e ingredientes quitados a cada opción de menú (id de la opción → "Sin queso"...). */
    val quitados: Map<Long, Set<String>> = emptyMap(),
    /** ...y lo que el camarero ha escrito con sus palabras ("sin pan"). Todo ello ya va dentro de [notas]. */
    val notaLibre: String = "",
    /** Extras con suplemento y cuántas veces (texto → veces). PedIA suma su precio y los escribe en la nota. */
    val extras: Map<String, Int> = emptyMap(),
    /** Regalo de una oferta del kiosko (id de la oferta): no se cobra (PedIA lo pone a 0 €) ni cuenta para la oferta. */
    val regaloDe: Long? = null,
    /** Precio escrito a mano en un artículo de precio libre (su texto va en [notas]). */
    val precioEscrito: Long? = null,
) {
    /** Se puede abrir su carrusel para cambiar lo elegido, quitar ingredientes o añadir extras. */
    val editable get() = producto.tieneAsistente
    private val porId get() = producto.grupos.flatMap { it.opciones }.associateBy { it.id }
    /** Lo elegido del menú; una opción pedida varias veces viene repetida en [selecciones] (2 de jamón). */
    private val opcionesElegidas get() = selecciones.distinct().mapNotNull { porId[it] }
    val suplemento get() = selecciones.sumOf { porId[it]?.suplemento ?: 0L }
    private val suplementoExtras
        get() = extras.entries.sumOf { (texto, veces) -> (producto.extrasDisponibles.firstOrNull { it.texto == texto }?.suplemento ?: 0L) * veces }
    val precioUnidad get() = if (regaloDe != null) 0L else precioEscrito ?: (producto.precio + suplemento + suplementoExtras)
    /** Lo elegido del menú, los extras y las notas, para enseñarlo en pantalla ("Cocacola, sin queso, extra bacón"). */
    val detalle
        get() = (opcionesElegidas.map { o -> selecciones.count { it == o.id }.let { n -> if (n > 1) "${o.texto} x$n" else o.texto } } + extras.map { (t, n) -> textoExtra(t, n) } + listOfNotNull(notas.ifBlank { null }))
            .joinToString(", ")
    val clave get() = "${regaloDe ?: ""}|${precioEscrito ?: ""}|${producto.id}|${selecciones.sorted().joinToString(",")}|$notas|${extras.entries.sortedBy { it.key }.joinToString(",") { "${it.key}x${it.value}" }}"
    val subtotal get() = precioUnidad * cantidad
}

/** Añade la línea al carrito, sumándola a otra igual (mismo producto y mismas notas) si ya existe. */
fun MutableList<LineaCarrito>.anadir(nueva: LineaCarrito) {
    val i = indexOfFirst { it.clave == nueva.clave }
    if (i >= 0) this[i] = this[i].copy(cantidad = this[i].cantidad + nueva.cantidad) else add(nueva)
}

/** Cambia una línea por su versión editada, en el mismo sitio; si ahora es igual a otra, se suman. */
fun MutableList<LineaCarrito>.sustituir(clave: String, nueva: LineaCarrito) {
    val i = indexOfFirst { it.clave == clave }
    if (i < 0) return
    val igual = indexOfFirst { it.clave == nueva.clave }
    if (igual >= 0 && igual != i) {
        this[igual] = this[igual].copy(cantidad = this[igual].cantidad + nueva.cantidad)
        removeAt(i)
    } else {
        this[i] = nueva
    }
}

/** Suma o resta unidades a una línea; si llega a cero, la quita. */
fun MutableList<LineaCarrito>.cambiarCantidad(clave: String, delta: Int) {
    val i = indexOfFirst { it.clave == clave }
    if (i < 0) return
    val cantidad = this[i].cantidad + delta
    if (cantidad <= 0) removeAt(i) else this[i] = this[i].copy(cantidad = cantidad)
}
