package com.pedia.movil.datos

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.os.Build

sealed interface EstadoConexion {
    data class Buscando(val texto: String, val progreso: Float? = null) : EstadoConexion
    data class Conectado(val nombre: String?, val ip: String, val puerto: Int) : EstadoConexion

    /** PedIA exige emparejar este dispositivo y aún no lo está (o lo han quitado): hay que escribir el código de 8 cifras. */
    data class NecesitaCodigo(
        val local: PediaEncontrada,
        val error: String? = null,
        val comprobando: Boolean = false,
        /** PedIA aún no tiene el emparejado por código: se escribe (o pega) el token de dispositivos. */
        val pedirToken: Boolean = false,
    ) : EstadoConexion

    /** Hay que elegir: se han encontrado varios locales (o no está el que se guardó). */
    data class ElegirLocal(val locales: List<PediaEncontrada>, val guardado: String?) : EstadoConexion
    data class Sin(val mensaje: String) : EstadoConexion
}

private const val SEGUNDOS_ENTRE_INTENTOS = 20L
private const val PUERTO_HABITUAL = 4000

/**
 * Conexión con el PedIA del local, al arrancar la app:
 *  1. Si ya hay un local guardado y responde en la wifi, se conecta a él sin preguntar nada.
 *  2. Si no responde (o en esa dirección hay otro local), se busca PedIA por la red. Si está el guardado con otra
 *     dirección, se usa; si no hay ninguno guardado y solo hay uno, se conecta; si hay varios, se pregunta con
 *     cuál (el elegido se guarda); si no hay ninguno, se sigue buscando cada pocos segundos.
 * Al conectar se cargan las cartas (kiosko y local).
 */
object Conexion {
    var estado by mutableStateOf<EstadoConexion>(EstadoConexion.Buscando("Conectando con PedIA…"))
        private set

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var trabajo: Job? = null

    /** (Re)inicia la conexión. Con la app ya conectada solo vuelve a comprobarla y a pedir las cartas. */
    fun arrancar(contexto: Context, ajustes: Ajustes) {
        trabajo?.cancel()
        val aplicacion = contexto.applicationContext
        trabajo = alcance.launch {
            while (isActive) {
                if (intentar(aplicacion, ajustes)) break
                delay(SEGUNDOS_ENTRE_INTENTOS * 1000)
            }
        }
    }

    /** El usuario ha elegido uno de los locales encontrados. */
    fun elegir(local: PediaEncontrada, ajustes: Ajustes) {
        trabajo?.cancel()
        conectar(local, ajustes)
    }

    /**
     * True si ya se ha resuelto (conectado, pidiendo el código o a la espera de que se elija); false para volver a intentarlo.
     *  - Primera vez (ningún local elegido): se busca PedIA en la wifi y se enseña la lista para elegir el local, aunque solo
     *    haya uno. Si PedIA exige emparejar, después se pide el código.
     *  - Con un local ya elegido: SIEMPRE ese, sin preguntar nada. Si ha cambiado de dirección se le busca en la wifi y se le
     *    reconoce por su identificador (o su nombre); si no está, se sigue buscando cada pocos segundos.
     */
    private suspend fun intentar(contexto: Context, ajustes: Ajustes): Boolean {
        val nombre = ajustes.servidorNombre.takeIf { it.isNotBlank() }
        val id = ajustes.servidorId.takeIf { it.isNotBlank() }
        val hayLocal = ajustes.servidorIp.isNotBlank()
        estado = EstadoConexion.Buscando(if (hayLocal) "Conectando con ${nombre ?: "PedIA"}…" else "Buscando PedIA en la wifi…")

        fun esElGuardado(p: PediaEncontrada) = when {
            id != null && p.id != null -> p.id == id
            nombre != null && p.nombreLocal != null -> mismoNombre(p.nombreLocal, nombre)
            else -> true // no hay con qué distinguirlo: es el que hay en la dirección guardada
        }

        // 1. El local elegido, en su dirección.
        if (hayLocal) {
            val propio = sondear(ajustes.servidorIp, ajustes.servidorPuerto, rapido = false, token = ajustes.servidorToken)
            if (propio != null && esElGuardado(propio)) {
                conectar(propio, ajustes)
                return true
            }
        }

        // 2. Buscar en la wifi.
        val texto = if (hayLocal) "Buscando ${nombre ?: "PedIA"} en la wifi…" else "Buscando PedIA en la wifi…"
        estado = EstadoConexion.Buscando(texto, 0f)
        val puertos = listOf(ajustes.servidorPuerto, PUERTO_HABITUAL).distinct()
        val halladas = buscarPedia(contexto, puertos, ajustes.servidorToken) { estado = EstadoConexion.Buscando(texto, it) }

        if (!hayLocal) {
            if (halladas.isEmpty()) {
                estado = EstadoConexion.Sin("No se encuentra PedIA en la wifi. Comprueba que el ordenador está encendido, PedIA abierta y que estáis en la misma wifi.")
                return false
            }
            estado = EstadoConexion.ElegirLocal(halladas, null)
            return true
        }

        val suyo = halladas.firstOrNull { id != null && it.id == id }
            ?: halladas.firstOrNull { nombre != null && mismoNombre(it.nombreLocal, nombre) }
            // Un solo PedIA en la wifi y nada con qué distinguirlo (PedIA antigua sin identificador): es ese.
            ?: halladas.singleOrNull()?.takeIf { (id == null || it.id == null) && (nombre == null || it.nombreLocal == null) }
        if (suyo != null) {
            conectar(suyo, ajustes)
            return true
        }
        estado = EstadoConexion.Sin(
            "No se encuentra ${nombre?.let { "«$it»" } ?: "tu PedIA"} en la wifi. Comprueba que el ordenador está encendido y PedIA abierta; se sigue buscando.",
        )
        return false
    }

    private fun conectar(local: PediaEncontrada, ajustes: Ajustes) {
        val cambia = local.ip != ajustes.servidorIp || local.puerto != ajustes.servidorPuerto || !mismoNombre(local.nombreLocal, ajustes.servidorNombre.ifBlank { null })
        ajustes.servidorIp = local.ip
        ajustes.servidorPuerto = local.puerto
        local.nombreLocal?.let { ajustes.servidorNombre = it }
        local.id?.let { ajustes.servidorId = it }
        if (cambia) Cartas.olvidar()
        // PedIA lo ha encontrado pero no deja entrar a este dispositivo: antes de nada, el código de emparejamiento.
        if (!local.autorizado) {
            estado = EstadoConexion.NecesitaCodigo(local)
            return
        }
        estado = EstadoConexion.Conectado(local.nombreLocal, local.ip, local.puerto)
        Cartas.cargarTodas(ajustes, forzar = true)
    }

    /** Escribe el código de 8 cifras: empareja este dispositivo con PedIA y, si sale bien, sigue con la conexión normal. */
    fun enviarCodigo(local: PediaEncontrada, codigo: String, ajustes: Ajustes) {
        trabajo?.cancel()
        estado = EstadoConexion.NecesitaCodigo(local, comprobando = true)
        trabajo = alcance.launch {
            try {
                val token = PediaApi("http://${local.ip}:${local.puerto}").emparejar(codigo, Build.MODEL ?: "Dispositivo")
                ajustes.servidorToken = token
                val ahora = sondear(local.ip, local.puerto, rapido = false, token = token) ?: local.copy(autorizado = true)
                conectar(ahora.copy(autorizado = true), ajustes)
            } catch (e: Exception) {
                // Una PedIA sin el emparejado por código contesta 404 (o 401, si esa ruta aún no es pública): entonces, el token.
                estado = if (e is ErrorPedia && (e.codigoHttp == 404 || e.faltaToken)) {
                    EstadoConexion.NecesitaCodigo(
                        local,
                        error = "Este PedIA aún no empareja con código. Escribe o pega el token de dispositivos " +
                            "(PedIA > Ajustes > Conexiones > Red local).",
                        pedirToken = true,
                    )
                } else {
                    EstadoConexion.NecesitaCodigo(local, error = e.mensajeUsuario())
                }
            }
        }
    }

    /** Token de dispositivos escrito a mano (PedIA > Ajustes > Conexiones > Red local): se prueba y, si vale, se guarda. */
    fun usarToken(local: PediaEncontrada, token: String, ajustes: Ajustes) {
        val limpio = token.trim()
        if (limpio.isEmpty()) return
        trabajo?.cancel()
        estado = EstadoConexion.NecesitaCodigo(local, comprobando = true, pedirToken = true)
        trabajo = alcance.launch {
            val probado = sondear(local.ip, local.puerto, rapido = false, token = limpio)
            when {
                probado == null -> estado = EstadoConexion.NecesitaCodigo(
                    local, error = "No hay conexión con PedIA (${local.ip}). Comprueba la wifi.", pedirToken = true,
                )
                !probado.autorizado -> estado = EstadoConexion.NecesitaCodigo(
                    local, error = "PedIA no acepta ese token. Cópialo otra vez de PedIA > Ajustes > Conexiones > Red local.", pedirToken = true,
                )
                else -> {
                    ajustes.servidorToken = limpio
                    conectar(probado, ajustes)
                }
            }
        }
    }

    /** Una petición ha sido rechazada porque este dispositivo no está (o ya no está) emparejado. */
    fun faltaAutorizacion(ip: String, puerto: Int, nombre: String) {
        if (estado !is EstadoConexion.Conectado) return
        estado = EstadoConexion.NecesitaCodigo(
            PediaEncontrada(ip, puerto, nombre.takeIf { it.isNotBlank() }, autorizado = false),
            error = "PedIA ya no reconoce este dispositivo. Escribe un código nuevo.",
        )
    }

    private fun mismoNombre(a: String?, b: String?) = a != null && b != null && claveTexto(a) == claveTexto(b)
}
