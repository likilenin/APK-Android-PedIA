package com.pedia.movil.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.pedia.movil.datos.Ajustes
import com.pedia.movil.datos.Cartas
import com.pedia.movil.datos.imagenesSalvapantallas
import com.pedia.movil.ui.kiosco.PantallaSalvapantallas

/**
 * En Ajustes > Modo kiosko: todo lo que manda PedIA para el salvapantallas (si está encendido en PedIA, cuándo empieza,
 * cuánto dura cada imagen, la transición y las imágenes y ofertas que salen) y un botón para verlo ya.
 */
@Composable
fun InfoSalvapantallas(ajustes: Ajustes) {
    val carta = Cartas.kiosco.carta
    val config = carta?.salvapantallas
    val imagenes = carta?.imagenesSalvapantallas().orEmpty()
    val api = remember(ajustes.urlBase, ajustes.servidorToken) { ajustes.api() }
    var ver by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            carta == null -> Text("Aún no se ha cargado la carta del kiosko.", style = MaterialTheme.typography.bodySmall)
            config == null -> Text(
                "PedIA aún no manda salvapantallas. Cuando lo tenga, aquí saldrá todo lo que manda.",
                style = MaterialTheme.typography.bodySmall,
            )
            else -> {
                val nombreTransicion = when (config.transicion) {
                    "deslizar" -> "deslizar"
                    "zoom" -> "zoom lento"
                    else -> "fundido"
                }
                val propias = imagenes.count { !it.esOferta }
                val deOfertas = imagenes.count { it.esOferta }
                Text(
                    (if (config.activo) "Encendido en PedIA" else "Apagado en PedIA (no saldrá aunque lo actives aquí)") +
                        " · $propias ${if (propias == 1) "imagen" else "imágenes"}" +
                        (if (config.incluirOfertas) " y $deOfertas ${if (deOfertas == 1) "oferta" else "ofertas"}" else "") +
                        " · empieza tras ${config.esperaSegundos} s sin tocar · cada imagen ${config.segundosPorImagen} s · transición: $nombreTransicion",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (imagenes.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(imagenes, key = { it.clave }) { imagen ->
                            Column(Modifier.width(96.dp)) {
                                val url = api.urlFoto(imagen.imagenPath)
                                Box(Modifier.size(96.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFFFF1E6)), contentAlignment = Alignment.Center) {
                                    if (url != null) {
                                        SubcomposeAsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    } else Text("🎁", fontSize = 36.sp)
                                }
                                Text(
                                    (if (imagen.esOferta) "Oferta: " else "") + (imagen.titulo ?: "Sin título"),
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
                OutlinedButton(onClick = { ver = true }, enabled = imagenes.isNotEmpty()) { Text("Ver el salvapantallas ahora") }
            }
        }
    }

    if (ver) {
        VentanaCompleta(alCerrar = { ver = false }) {
            PantallaSalvapantallas(imagenes, config?.transicion ?: "fundido", api::urlFoto) { ver = false }
        }
    }
}
