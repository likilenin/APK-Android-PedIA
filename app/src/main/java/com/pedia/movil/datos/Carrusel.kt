package com.pedia.movil.datos

// Lógica del carrusel de pedido de un producto, igual que la de PedIA (src/utils/ordenPasos.mjs, condicionPasos.mjs,
// ingredientes.js y screens/TomaPedidos/sinCambios.mjs): el orden de los pasos, los pasos que solo salen según lo elegido,
// los que se eligen debajo de una opción y «Continuar sin cambios».

val PASOS_FIJOS = listOf("ingredientes", "extras", "opciones")

/** Cuántas veces como mucho se puede pedir un mismo extra (doble, triple…). */
const val MAX_VECES_EXTRA = 10

/** Un paso del orden del producto: el grupo número [grupo] o uno de los tres pasos fijos ([fijo]). */
class ElementoPaso(val grupo: Int?, val fijo: String?)

/**
 * Orden de todos los pasos: `orden` es la lista de marcas de PedIA (`titulos_pasos.orden`: "#" = el siguiente grupo y
 * "ingredientes" | "extras" | "opciones" = ese paso fijo). Marcas raras o repetidas se ignoran, los grupos que sobran van
 * detrás y los pasos fijos que no aparezcan, al final en su orden de siempre.
 */
fun secuenciaDePasos(grupos: Int, orden: List<String>): List<ElementoPaso> {
    val salida = mutableListOf<ElementoPaso>()
    val usados = mutableSetOf<String>()
    var g = 0
    for (marca in orden) {
        if (marca == "#") {
            if (g < grupos) salida += ElementoPaso(g++, null)
        } else if (marca in PASOS_FIJOS && usados.add(marca)) {
            salida += ElementoPaso(null, marca)
        }
    }
    while (g < grupos) salida += ElementoPaso(g++, null)
    for (marca in PASOS_FIJOS) if (marca !in usados) salida += ElementoPaso(null, marca)
    return salida
}

/**
 * Índices de los grupos activos: los que no tienen condición y los que cumplen su `solo_si` (en el grupo que se llama así, el
 * primero ANTES de él y activo, está elegida esa opción).
 */
fun gruposActivos(grupos: List<GrupoProducto>, elegidas: Set<Long>): Set<Int> {
    val activos = mutableSetOf<Int>()
    grupos.forEachIndexed { i, g ->
        val condicion = g.soloSi
        if (condicion == null) {
            activos += i
        } else {
            val nombre = claveTexto(condicion.grupo)
            val opcion = claveTexto(condicion.opcion)
            val j = grupos.take(i).indexOfFirst { claveTexto(it.nombre) == nombre }
            if (j >= 0 && j in activos && grupos[j].opciones.any { it.id in elegidas && claveTexto(it.texto) == opcion }) activos += i
        }
    }
    return activos
}

/**
 * Un paso OBLIGATORIO que solo sale al elegir una opción («Elige tu café» al pedir café) no es una pantalla aparte: se elige
 * debajo de esa opción, en el mismo paso. Devuelve el grupo bajo el que va (o null si es un paso normal).
 */
fun grupoPadre(grupos: List<GrupoProducto>, grupo: GrupoProducto): GrupoProducto? {
    val condicion = grupo.soloSi ?: return null
    if (!grupo.obligatorio) return null
    val nombre = claveTexto(condicion.grupo)
    val i = grupos.indexOf(grupo)
    if (i < 0) return null
    return grupos.take(i).firstOrNull { claveTexto(it.nombre) == nombre }
}

/** La pantalla del carrusel en la que se elige un grupo: él mismo o, si va debajo de una opción, la de su paso. */
fun grupoDePantalla(grupos: List<GrupoProducto>, grupo: GrupoProducto): GrupoProducto =
    grupoPadre(grupos, grupo)?.let { grupoDePantalla(grupos, it) } ?: grupo

/** Los grupos que van debajo de una opción (los que solo salen al elegirla). */
fun gruposDebajoDe(grupos: List<GrupoProducto>, grupo: GrupoProducto, opcion: OpcionGrupo): List<GrupoProducto> =
    grupos.filter { h -> grupoPadre(grupos, h) == grupo && claveTexto(h.soloSi!!.opcion) == claveTexto(opcion.texto) }

/** Quita de lo elegido las opciones de los grupos que ya no están activos (repite hasta que queda estable). */
fun podarElegidas(grupos: List<GrupoProducto>, elegidas: Set<Long>): Set<Long> {
    var actual = elegidas
    repeat(grupos.size + 1) {
        val activos = gruposActivos(grupos, actual)
        val sobran = grupos.flatMapIndexed { i, g -> if (i in activos) emptyList() else g.opciones.map { it.id } }.filter { it in actual }.toSet()
        if (sobran.isEmpty()) return actual
        actual = actual - sobran
    }
    return actual
}

/** El grupo «Ingredientes extra» de un producto (sus extras se eligen en «Añadir extra»). */
fun esGrupoExtras(nombre: String) = claveTexto(nombre) == "ingredientes extra"

/** Ingrediente quitado de una opción de menú que es un producto de la carta: «sin cebolla (Hamburguesa Simple)». */
fun textoSinOpcion(opcion: OpcionGrupo, ingrediente: String) = "${textoSin(ingrediente)} (${opcion.texto.trim()})"

/** Las partes de una nota se separan por comas, salvo la coma decimal de un importe («extra bacón +1,20 €»). */
fun partesDeNota(nota: String?): List<String> =
    nota.orEmpty().split(Regex(",(?!\\d)\\s*")).map { it.trim() }.filter { it.isNotEmpty() }

/** Resultado de «Continuar sin cambios». */
class SinCambios(
    /** Lo que se queda (solo de pasos obligatorios). */
    val ids: Set<Long>,
    /** El primer paso obligatorio que hay que elegir antes (o null: ya se puede añadir). */
    val falta: GrupoProducto?,
    /** El tamaño que se ha tomado solo (el que no tiene suplemento), o null. */
    val tamano: String?,
)

private val PASOS_TAMANO = setOf("tamano", "elige el tamano")

/**
 * «Continuar sin cambios»: el producto tal cual, sin extras, modificaciones ni ingredientes quitados. Lo obligatorio se respeta:
 * lo ya elegido se queda; el tamaño sin elegir es el normal (el único sin suplemento) y cualquier otra cosa obligatoria sin
 * elegir (las mitades, la bebida de un menú) hay que elegirla antes.
 */
fun sinCambios(grupos: List<GrupoProducto>, elegidas: Set<Long>): SinCambios {
    val ids = mutableSetOf<Long>()
    var tamano: String? = null
    grupos.forEachIndexed { i, g ->
        if (!g.obligatorio || i !in gruposActivos(grupos, ids)) return@forEachIndexed
        val ya = g.opciones.filter { it.id in elegidas }
        if (ya.isNotEmpty()) {
            ids += ya.map { it.id }
            return@forEachIndexed
        }
        val normales = if (claveTexto(g.nombre) in PASOS_TAMANO) g.opciones.filter { it.suplemento == 0L && !it.agotada } else emptyList()
        if (normales.size != 1) return SinCambios(ids, g, tamano)
        ids += normales[0].id
        tamano = normales[0].texto
    }
    return SinCambios(ids, null, tamano)
}
