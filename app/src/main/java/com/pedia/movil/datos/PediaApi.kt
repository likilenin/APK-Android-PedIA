package com.pedia.movil.datos

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class ErrorPedia(mensaje: String, val codigoHttp: Int = 0, val codigo: String? = null) : Exception(mensaje) {
    /** PedIA tiene activado el token de dispositivos (Ajustes > Red local) y falta o no vale el de esta app. */
    val faltaToken get() = codigo == "DISPOSITIVO_NO_AUTORIZADO"

    /** Al pedir: un producto se ha dado de baja o no se puede pedir por este canal desde que se leyó la carta. */
    val productoNoDisponible get() = codigo == "PRODUCTO_DE_BAJA" || codigo == "NO_DISPONIBLE_EN_CANAL"
}

/** Mensaje para enseñar al usuario a partir de cualquier error. */
fun Throwable.mensajeUsuario(): String = when (this) {
    is ErrorPedia -> message ?: "Error al hablar con PedIA"
    else -> "Respuesta inesperada de PedIA (${this::class.simpleName}). ¿Está PedIA actualizada?"
}

private const val NOMBRE_PRODUCTO_VOZ = "Pedido telefónico (automático)"
private val ESTADOS_ACTIVOS_MESA = listOf("pendiente", "aceptado", "en_preparacion", "listo")

// Cliente de la API REST que PedIA ya expone en la red local (puerto 4000 por defecto).
// PedIA es el master: todo lo que se pide aquí se guarda allí, y PedIA lo imprime en
// cocina y lo muestra en su tablero igual que un pedido hecho en el propio TPV.
class PediaApi(
    private val urlBase: String,
    private val token: String = "",
    /** Se llama cuando PedIA rechaza a este dispositivo por no estar emparejado (o haberlo quitado). */
    private val alNoAutorizado: (() -> Unit)? = null,
) {

    companion object {
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            explicitNulls = false
        }

        val http: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        /** Para buscar PedIA por la red: hay que probar 254 direcciones, así que se espera poco a cada una. */
        val httpRapido: OkHttpClient = http.newBuilder()
            .connectTimeout(700, TimeUnit.MILLISECONDS)
            .readTimeout(1500, TimeUnit.MILLISECONDS)
            .build()

        private val tipoJson = "application/json; charset=utf-8".toMediaType()
    }

    private suspend fun peticion(metodo: String, ruta: String, cuerpo: JsonObject? = null, claveEnvio: String? = null): String =
        withContext(Dispatchers.IO) {
            val body = when {
                cuerpo != null -> cuerpo.toString().toRequestBody(tipoJson)
                metodo == "POST" || metodo == "PATCH" || metodo == "PUT" -> "{}".toRequestBody(tipoJson)
                else -> null
            }
            // Con el token de dispositivos activado en PedIA (Ajustes > Red local), todo lo que no sea de su propio equipo lo lleva.
            val request = Request.Builder().url(urlBase + ruta).method(metodo, body)
                .apply { if (token.isNotBlank()) header("X-Dispositivo-Token", token.trim()) }
                // Con la misma clave, repetir un envío tras un corte no crea el pedido dos veces.
                .apply { if (claveEnvio != null) header("Idempotency-Key", claveEnvio) }
                .build()
            try {
                http.newCall(request).execute().use { respuesta ->
                    val texto = respuesta.body?.string().orEmpty()
                    if (!respuesta.isSuccessful) {
                        val cuerpoError = runCatching { json.parseToJsonElement(texto).jsonObject }.getOrNull()
                        val error = cuerpoError?.get("error")?.jsonPrimitive?.content
                        val codigo = cuerpoError?.get("codigo")?.jsonPrimitive?.content
                        if (codigo == "DISPOSITIVO_NO_AUTORIZADO") {
                            alNoAutorizado?.invoke()
                            throw ErrorPedia(
                                if (token.isBlank()) "Este dispositivo no está emparejado con PedIA. Introduce el código de 8 cifras que sale en PedIA, " +
                                    "en el ordenador (Ajustes > Red local > Emparejar un dispositivo)."
                                else "PedIA ya no reconoce este dispositivo (¿se ha quitado en PedIA?). Vuelve a emparejarlo con un código nuevo.",
                                respuesta.code,
                                codigo,
                            )
                        }
                        throw ErrorPedia(
                            error ?: when (respuesta.code) {
                                423 -> "PedIA está bloqueada (licencia). Revisa PedIA en el ordenador."
                                404 -> "PedIA no encuentra lo que se ha pedido (¿se ha borrado?)."
                                else -> "PedIA ha respondido con un error (${respuesta.code})."
                            },
                            respuesta.code,
                            codigo,
                        )
                    }
                    texto
                }
            } catch (e: IOException) {
                throw ErrorPedia(
                    "No hay conexión con PedIA ($urlBase). Comprueba que el ordenador está encendido, " +
                        "PedIA abierta y que estáis en la misma wifi."
                )
            }
        }

    /**
     * Empareja este dispositivo con el código de 8 cifras que PedIA enseña en Ajustes > Red local. Devuelve el token que
     * PedIA da a este dispositivo (solo se entrega una vez); a partir de ahí se manda en cada petición.
     */
    suspend fun emparejar(codigo: String, nombre: String): String =
        json.parseToJsonElement(
            peticion("POST", "/api/dispositivos/emparejar", buildJsonObject { put("codigo", codigo); put("nombre", nombre) })
        ).jsonObject["token"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: throw ErrorPedia("PedIA no ha devuelto el emparejado. ¿Está PedIA actualizada?")

    suspend fun salud(): Boolean = peticion("GET", "/api/health").contains("ok")

    // Con canal ("kiosco"), PedIA solo devuelve lo que ese canal puede pedir. Con con_bajas=1 manda también lo que está de
    // baja temporal (de_baja = 1), para enseñarlo en gris en vez de que desaparezca.
    private fun consultaCarta(canal: String?) = "?" + listOfNotNull(canal?.let { "canal=$it" }, "con_bajas=1").joinToString("&")

    suspend fun categorias(canal: String? = null): List<Categoria> =
        json.decodeFromString(peticion("GET", "/api/categorias" + consultaCarta(canal)))

    suspend fun productos(canal: String? = null): List<Producto> =
        json.decodeFromString(peticion("GET", "/api/productos" + consultaCarta(canal)))

    /**
     * Lo propio del kiosko en la carta de su canal (GET /api/canales/kiosco/carta): las ofertas activas y el salvapantallas.
     * Sin nada (o con una PedIA que aún no lo tiene), vacío.
     */
    suspend fun canalKiosco(): Pair<List<Oferta>, Salvapantallas?> = try {
        val cuerpo = json.parseToJsonElement(peticion("GET", "/api/canales/kiosco/carta")).jsonObject
        val ofertas = cuerpo["ofertas"]?.let { runCatching { json.decodeFromJsonElement<List<Oferta>>(it) }.getOrNull() }.orEmpty().filter { it.vigente() }
        val salvapantallas = cuerpo["salvapantallas"]?.let { runCatching { json.decodeFromJsonElement<Salvapantallas>(it) }.getOrNull() }
        ofertas to salvapantallas
    } catch (e: ErrorPedia) {
        if (e.codigoHttp == 404) emptyList<Oferta>() to null else throw e
    }

    suspend fun configuracion(): Map<String, String> =
        json.decodeFromString<List<EntradaConfig>>(peticion("GET", "/api/config"))
            .associate { it.clave to (it.valor ?: "") }

    suspend fun cargarCarta(canal: String? = null): Carta = coroutineScope {
        val cats = async { categorias(canal) }
        val prods = async { productos(canal) }
        val config = async { runCatching { configuracion() }.getOrDefault(emptyMap()) }
        val delKiosco = async { if (canal == Cartas.CANAL_KIOSCO) runCatching { canalKiosco() }.getOrDefault(emptyList<Oferta>() to null) else emptyList<Oferta>() to null }

        val activas = cats.await().filter { it.activo == 1 || it.deBaja == 1 }.sortedWith(compareBy({ it.orden }, { it.id }))
        val idsActivas = activas.map { it.id }.toSet()
        val productos = prods.await()
            .filter { it.categoriaId in idsActivas && it.nombre != NOMBRE_PRODUCTO_VOZ }
            .sortedWith(compareBy({ it.orden }, { it.id }))
        val conProductos = productos.map { it.categoriaId }.toSet()
        val cfg = config.await()
        val delLocal = canal == Cartas.CANAL_LOCAL

        Carta(
            categorias = activas.filter { it.id in conProductos },
            productos = productos,
            nombreLocal = cfg["local_nombre"]?.takeIf { it.isNotBlank() } ?: "PedIA",
            zonas = zonasDeMesas(cfg),
            ivaGeneral = cfg["iva_porcentaje"]?.replace(',', '.')?.toDoubleOrNull() ?: 10.0,
            ofertas = delKiosco.await().first,
            salvapantallas = delKiosco.await().second,
            cargos = if (delLocal) runCatching { cargos() }.getOrDefault(emptyList()) else emptyList(),
            avisadores = if (delLocal) runCatching { avisadores() }.getOrDefault(0) else 0,
            mostrarAvisador = cfg["app_mostrar_avisador"] != "no",
            pedidoMinimo = minimoEnCentimos(cfg["pedido_minimo_domicilio"]),
            aceptaCumple = delLocal && runCatching { aceptaCumple() }.getOrDefault(false),
        )
    }

    /**
     * Zonas de mesas de PedIA (Ajustes > mesas de terraza, salón y barra). Una PedIA anterior a las zonas
     * tiene una sola, "Mesas", numerada 1, 2, 3...
     */
    private fun zonasDeMesas(cfg: Map<String, String>): List<ZonaMesas> {
        fun cantidad(clave: String) = cfg[clave]?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val zonas = listOf(
            ZonaMesas("Terraza", "T", cantidad("mesas_terraza")),
            ZonaMesas("Salón", "S", cantidad("mesas_salon")),
            ZonaMesas("Barra", "B", cantidad("mesas_barra")),
        ).filter { it.cantidad > 0 }
        return zonas.ifEmpty { listOf(ZonaMesas("Mesas", "", cfg["mesas_cantidad"]?.toIntOrNull()?.takeIf { it > 0 } ?: 20)) }
    }

    suspend fun pedido(id: Long): Pedido = json.decodeFromString(peticion("GET", "/api/pedidos/$id"))

    /** El cliente de un pedido retenido elige pagar en caja: la comanda ya puede ir a cocina. */
    suspend fun liberarCocina(pedidoId: Long, pagoPrevisto: String) {
        try {
            peticion("POST", "/api/pedidos/$pedidoId/liberar-cocina", buildJsonObject { put("pago_previsto", pagoPrevisto) })
        } catch (e: ErrorPedia) {
            // Una PedIA sin esta ruta ya imprimió la comanda al crear el pedido: no hay nada que liberar.
            if (e.codigoHttp != 404) throw e
        }
    }

    suspend fun eliminarPedido(pedidoId: Long) {
        peticion("DELETE", "/api/pedidos/$pedidoId")
    }

    /**
     * Enlace de cobro de PedIA (el mismo del QR del ticket): abre la página de PedIA que lleva a
     * Redsys. Falla si PedIA no puede cobrar online.
     */
    suspend fun urlPago(pedidoId: Long): String =
        json.parseToJsonElement(peticion("GET", "/api/pedidos/$pedidoId/pago-qr"))
            .jsonObject["url"]?.jsonPrimitive?.content
            ?: throw ErrorPedia("PedIA no ha dado el enlace de pago.")

    /**
     * Ticket del cliente tal como lo imprime PedIA (con su plantilla editada). Solo existe si PedIA
     * tiene GET /api/pedidos/:id/ticket (ver PROMPT-PEDIA.md); si no, devuelve null y la app usa su
     * copia de la plantilla por defecto de PedIA.
     */
    suspend fun ticketDePedia(pedidoId: Long): TicketRemoto? = try {
        json.decodeFromString<TicketRemoto>(peticion("GET", "/api/pedidos/$pedidoId/ticket"))
    } catch (e: ErrorPedia) {
        if (e.codigoHttp == 404) null else throw e
    }

    /**
     * Camareros dados de alta en PedIA. Lista vacía si PedIA no tiene ninguno o aún no tiene esta función
     * (entonces la app sigue con el nombre fijo de Ajustes).
     */
    suspend fun camareros(): List<Camarero> = try {
        json.parseToJsonElement(peticion("GET", "/api/camareros")).jsonObject["camareros"]
            ?.let { json.decodeFromJsonElement<List<Camarero>>(it) }
            .orEmpty()
            .filter { it.activo != 0 }
    } catch (e: ErrorPedia) {
        if (e.codigoHttp == 404) emptyList() else throw e
    }

    /** Pone (o, con null, quita) el camarero de una comanda. */
    suspend fun cambiarCamarero(pedidoId: Long, camareroId: Long?): Pedido =
        json.decodeFromString(
            peticion("PATCH", "/api/pedidos/$pedidoId/camarero", buildJsonObject {
                if (camareroId != null) put("camarero_id", camareroId) else put("camarero_id", JsonNull)
            })
        )

    /** Pedidos de mesa abiertos (los mismos que PedIA marca como mesa ocupada). */
    suspend fun pedidosDeMesaActivos(): List<Pedido> =
        json.decodeFromString<List<Pedido>>(
            peticion("GET", "/api/pedidos?estados=${ESTADOS_ACTIVOS_MESA.joinToString(",")}")
        ).filter { it.tipo == "mesa" }

    /** PedIA lo anuncia en /api/health («app_camarero»: 1) cuando guarda el cumpleaños y «Llevar en barra» de la app. */
    private suspend fun aceptaCumple(): Boolean =
        (json.parseToJsonElement(peticion("GET", "/api/health")).jsonObject["app_camarero"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0) >= 1

    suspend fun cargos(): List<Cargo> = json.decodeFromString(peticion("GET", "/api/cargos"))

    /** Cuántos avisadores (zumbadores) tiene el local. */
    suspend fun avisadores(): Int =
        json.parseToJsonElement(peticion("GET", "/api/pedidos/avisadores")).jsonObject["cantidad"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0

    suspend fun clientes(): List<Cliente> = json.decodeFromString(peticion("GET", "/api/clientes"))

    suspend fun cumpleanos(): ConfigCumple = json.decodeFromString(peticion("GET", "/api/cumpleanos"))

    /** La cuenta de un cumpleaños la hace PedIA (no escribe nada). */
    suspend fun calcularCumpleanos(ninos: Int, adultos: Int, conTarta: Boolean, tramoId: String?, articulos: Map<String, Int>): CalculoCumple {
        val consulta = listOfNotNull(
            "ninos=$ninos",
            "adultos=$adultos",
            "tarta=${if (conTarta) "pizzeria" else "cliente"}",
            tramoId?.let { "tramo=$it" },
            articulos.filterValues { it > 0 }.entries.joinToString(",") { "${it.key}:${it.value}" }.takeIf { it.isNotEmpty() }?.let { "articulos=$it" },
        ).joinToString("&")
        return json.decodeFromString(peticion("GET", "/api/cumpleanos/calcular?$consulta"))
    }

    /** Coste extra en un pedido que ya existe. */
    suspend fun anadirCosteExtra(pedidoId: Long, concepto: String, importe: Long): Pedido =
        json.decodeFromString(
            peticion("POST", "/api/pedidos/$pedidoId/extras", buildJsonObject { put("concepto", concepto); put("importe", importe) })
        )

    private fun lineaJson(linea: LineaCarrito) = buildJsonObject {
        put("producto_id", linea.producto.id)
        put("cantidad", linea.cantidad)
        if (linea.notas.isNotBlank()) put("notas", linea.notas)
        linea.precioEscrito?.let { put("precio_libre", it) }
        // Menús: PedIA calcula el precio y el texto de la línea a partir de las opciones elegidas.
        if (linea.selecciones.isNotEmpty()) putJsonArray("selecciones") { linea.selecciones.forEach { add(it) } }
        // Extras con suplemento: una vez por cada vez que se piden; PedIA suma el precio y escribe la nota ("doble extra bacón").
        if (linea.extras.isNotEmpty()) putJsonArray("extras") { linea.extras.forEach { (texto, veces) -> repeat(veces) { add(texto) } } }
    }

    /**
     * [origen]: "kiosko" o "camarero". [pagoPrevisto]: "efectivo" o "tarjeta" (se ve en el tablero de PedIA).
     * [retenerCocina]: pedido pendiente de cobro online: la comanda no se imprime hasta que se pague o se
     * llame a [liberarCocina] (ver PROMPT-PEDIA.md; si PedIA aún no lo tiene, la imprime al crearlo).
     */
    suspend fun crearPedido(
        tipo: String,
        mesa: String?,
        notas: String?,
        lineas: List<LineaCarrito>,
        origen: String,
        pagoPrevisto: String? = null,
        retenerCocina: Boolean = false,
        camareroId: Long? = null,
        nuevo: DatosNuevoPedido = DatosNuevoPedido(),
        claveEnvio: String? = null,
    ): Pedido {
        val cuerpo = buildJsonObject {
            put("tipo", tipo)
            put("origen", origen)
            if (pagoPrevisto != null) put("pago_previsto", pagoPrevisto)
            if (retenerCocina) put("retener_cocina", true)
            if (mesa != null) put("mesa_numero", mesa)
            if (camareroId != null) put("camarero_id", camareroId)
            if (!notas.isNullOrBlank()) put("notas", notas)
            putJsonArray("items") { lineas.forEach { add(lineaJson(it)) } }
            nuevo.ponerEn(this)
        }
        return json.decodeFromString(peticion("POST", "/api/pedidos", cuerpo, claveEnvio))
    }

    suspend fun anadirItem(pedidoId: Long, linea: LineaCarrito): Pedido =
        json.decodeFromString(peticion("POST", "/api/pedidos/$pedidoId/items", lineaJson(linea)))

    suspend fun cambiarCantidadItem(pedidoId: Long, itemId: Long, cantidad: Int): Pedido =
        json.decodeFromString(
            peticion("PATCH", "/api/pedidos/$pedidoId/items/$itemId", buildJsonObject { put("cantidad", cantidad) })
        )

    suspend fun cambiarNotasItem(pedidoId: Long, itemId: Long, notas: String): Pedido =
        json.decodeFromString(
            peticion("PATCH", "/api/pedidos/$pedidoId/items/$itemId", buildJsonObject { put("notas", notas) })
        )

    suspend fun eliminarItem(pedidoId: Long, itemId: Long): Pedido =
        json.decodeFromString(peticion("DELETE", "/api/pedidos/$pedidoId/items/$itemId"))

    suspend fun cambiarMesa(pedidoId: Long, mesa: String): Pedido =
        json.decodeFromString(
            peticion("PATCH", "/api/pedidos/$pedidoId/mesa", buildJsonObject { put("mesa_numero", mesa) })
        )

    /** Cobro en efectivo confirmado a mano (lo mismo que "Abrir caja" en PedIA). */
    suspend fun marcarPagado(pedidoId: Long): Pedido =
        json.decodeFromString(peticion("POST", "/api/pedidos/$pedidoId/marcar-pagado"))

    suspend fun liberarMesa(pedidoId: Long): Pedido =
        json.decodeFromString(peticion("POST", "/api/pedidos/$pedidoId/liberar-mesa"))

    /**
     * El camarero cierra la comanda: PedIA imprime la comanda principal con todos los artículos, lo mismo que
     * su botón "Imprimir comanda" (en cocina no sale nada). PedIA contesta bien aunque falle la impresora: el
     * resultado queda anotado en el pedido.
     */
    suspend fun cerrarComanda(pedidoId: Long) {
        peticion("POST", "/api/pedidos/$pedidoId/reimprimir", buildJsonObject { put("solo_principal", true) })
        val impresion = pedido(pedidoId).impresion
        if (impresion?.estado == "error") {
            throw ErrorPedia("No se ha impreso el ticket en PedIA: ${impresion.ultimoError ?: "revisa la impresora"}")
        }
    }


    fun urlFoto(ruta: String?): String? = when {
        ruta.isNullOrBlank() -> null
        ruta.startsWith("http") -> ruta
        else -> urlBase + (if (ruta.startsWith("/")) ruta else "/$ruta")
    }
}
