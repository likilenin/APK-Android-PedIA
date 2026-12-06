package com.pedia.movil.datos

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * Salvapantallas del kiosko (campo «salvapantallas» de GET /api/canales/kiosco/carta de PedIA): imágenes que van pasando a
 * pantalla completa, como en los autoservicios, cuando el kiosko está en la pantalla de inicio y nadie lo toca.
 */
@Serializable
data class Salvapantallas(
    /** PedIA lo puede apagar para todos los kioskos. */
    @Serializable(with = BoolFlexible::class) val activo: Boolean = false,
    /** Segundos sin tocar la pantalla de inicio antes de que empiece. */
    @SerialName("espera_segundos") val esperaSegundos: Int = 45,
    /** Segundos que se ve cada imagen (si la imagen no trae los suyos). */
    @SerialName("segundos_por_imagen") val segundosPorImagen: Int = 6,
    /** "fundido", "deslizar" o "zoom". */
    val transicion: String = "fundido",
    /** Las ofertas activas también salen, cada una con su foto y su texto. */
    @SerialName("incluir_ofertas") @Serializable(with = BoolFlexible::class) val incluirOfertas: Boolean = true,
    val diapositivas: List<Diapositiva> = emptyList(),
)

@Serializable
data class Diapositiva(
    val id: Long = 0,
    /** Ruta de la imagen en PedIA (como foto_path de los productos). */
    @SerialName("imagen_path") val imagenPath: String? = null,
    val titulo: String? = null,
    val texto: String? = null,
    val orden: Int = 0,
    val desde: String? = null,
    val hasta: String? = null,
    /** Segundos de esta imagen (si no, los generales). */
    val segundos: Int? = null,
) {
    fun vigente(hoy: LocalDate = LocalDate.now()): Boolean {
        val d = desde?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val h = hasta?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return (d == null || !hoy.isBefore(d)) && (h == null || !hoy.isAfter(h))
    }
}

/** Lo que se enseña en una vuelta del salvapantallas: una imagen de PedIA o una oferta. */
data class ImagenSalvapantallas(
    val clave: String,
    val imagenPath: String?,
    val titulo: String?,
    val texto: String?,
    val segundos: Int,
    val esOferta: Boolean,
)

/** Todas las imágenes que se van a enseñar, en orden: las de PedIA vigentes y, si PedIA lo pide, las ofertas activas. */
fun Carta.imagenesSalvapantallas(): List<ImagenSalvapantallas> {
    val s = salvapantallas ?: return emptyList()
    val porImagen = s.segundosPorImagen.coerceIn(2, 60)
    val propias = s.diapositivas.filter { it.vigente() && !it.imagenPath.isNullOrBlank() }.sortedBy { it.orden }.map {
        ImagenSalvapantallas("d-${it.id}", it.imagenPath, it.titulo, it.texto, (it.segundos ?: porImagen).coerceIn(2, 60), esOferta = false)
    }
    val deOfertas = if (s.incluirOfertas) ofertas.map {
        ImagenSalvapantallas("o-${it.id}", it.fotoPath, it.nombre, it.texto, porImagen, esOferta = true)
    } else emptyList()
    return propias + deOfertas
}
