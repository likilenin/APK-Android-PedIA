package com.pedia.movil.datos

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.Inet4Address

/** [autorizado] es false si PedIA rechaza a este dispositivo (exige emparejarlo con un código y aún no lo está). */
data class PediaEncontrada(
    val ip: String,
    val puerto: Int,
    val nombreLocal: String?,
    val autorizado: Boolean = true,
    /** Identificador único de esa instalación de PedIA (pedia_id de /api/health), si lo da. */
    val id: String? = null,
)

/** IPv4 de este dispositivo en la red actual (la wifi), o null si no hay red. */
fun ipLocal(contexto: Context): String? {
    val cm = contexto.getSystemService(ConnectivityManager::class.java) ?: return null
    val enlace = cm.getLinkProperties(cm.activeNetwork) ?: return null
    return enlace.linkAddresses.map { it.address }.filterIsInstance<Inet4Address>()
        .firstOrNull { !it.isLoopbackAddress }?.hostAddress
}

suspend fun buscarPedia(contexto: Context, puerto: Int, token: String = "", alAvanzar: (Float) -> Unit): List<PediaEncontrada> =
    buscarPedia(contexto, listOf(puerto, 4000).distinct(), token, alAvanzar)

// Busca PedIA en la wifi: prueba /api/health en los puertos indicados de todas las
// direcciones de la red (x.x.x.1 a x.x.x.254). No hace falta configurar nada en PedIA.
suspend fun buscarPedia(contexto: Context, puertos: List<Int>, token: String = "", alAvanzar: (Float) -> Unit): List<PediaEncontrada> {
    val propia = ipLocal(contexto) ?: return emptyList()
    val prefijo = propia.substringBeforeLast('.')
    val limite = Semaphore(48)
    val total = 254 * puertos.size
    var hechas = 0
    return withContext(Dispatchers.IO) {
        coroutineScope {
            (1..254).flatMap { n -> puertos.map { puerto -> n to puerto } }.map { (n, puerto) ->
                async {
                    val ip = "$prefijo.$n"
                    val encontrada = limite.withPermit { if (ip == propia) null else sondear(ip, puerto, token = token) }
                    synchronized(limite) { hechas++; alAvanzar(hechas / total.toFloat()) }
                    encontrada
                }
            }.awaitAll().filterNotNull()
        }
    }
}

/**
 * ¿Hay un PedIA en esta dirección y puerto? Con el nombre de su local, si lo dice. [rapido]: esperar poco (al buscar
 * por toda la red); con una sola dirección que probar, como la del local guardado, se espera lo normal.
 */
suspend fun sondear(ip: String, puerto: Int, rapido: Boolean = true, token: String = ""): PediaEncontrada? = withContext(Dispatchers.IO) {
    val cliente = if (rapido) PediaApi.httpRapido else PediaApi.http
    // /api/health es pública: dice que es PedIA y, en las versiones que lo tienen, el nombre del local y su identificador.
    val salud = runCatching {
        cliente.newCall(Request.Builder().url("http://$ip:$puerto/api/health").build()).execute().use {
            val cuerpo = it.body?.string().orEmpty()
            if (it.isSuccessful && cuerpo.contains("\"ok\"")) cuerpo else null
        }
    }.getOrNull() ?: return@withContext null
    val datosSalud = runCatching { PediaApi.json.parseToJsonElement(salud).jsonObject }.getOrNull()
    val nombreSalud = datosSalud?.get("local_nombre")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    val id = datosSalud?.get("pedia_id")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    // La configuración no es pública: si PedIA exige emparejar los dispositivos y este no lo está, la rechaza.
    var autorizado = true
    val nombre = try {
        PediaApi("http://$ip:$puerto", token).configuracion()["local_nombre"]
    } catch (e: ErrorPedia) {
        if (e.faltaToken) autorizado = false
        null
    } catch (e: Exception) {
        null
    }
    PediaEncontrada(ip, puerto, nombre?.takeIf { it.isNotBlank() } ?: nombreSalud, autorizado, id)
}
