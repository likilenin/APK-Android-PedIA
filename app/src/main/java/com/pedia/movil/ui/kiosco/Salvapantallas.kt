package com.pedia.movil.ui.kiosco

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.pedia.movil.datos.ImagenSalvapantallas
import com.pedia.movil.ui.AzulPedia
import com.pedia.movil.ui.FondoOscuro
import com.pedia.movil.ui.esMovil
import kotlinx.coroutines.delay

/**
 * Salvapantallas del kiosko: las imágenes que manda PedIA (y sus ofertas) a pantalla completa, una tras otra, con la
 * transición elegida en PedIA ("fundido", "deslizar" o "zoom"). Tocar en cualquier sitio lo cierra.
 */
@Composable
fun PantallaSalvapantallas(
    imagenes: List<ImagenSalvapantallas>,
    transicion: String,
    urlFoto: (String?) -> String?,
    alTocar: () -> Unit,
) {
    if (imagenes.isEmpty()) {
        LaunchedEffect(Unit) { alTocar() }
        return
    }
    val contexto = LocalContext.current
    var indice by remember(imagenes.map { it.clave }) { mutableIntStateOf(0) }
    val actual = imagenes[indice % imagenes.size]

    // Se cargan todas al empezar, para que no se vea ninguna a medio cargar al pasar.
    LaunchedEffect(imagenes.map { it.clave }) {
        imagenes.mapNotNull { urlFoto(it.imagenPath) }.forEach { url ->
            contexto.imageLoader.enqueue(ImageRequest.Builder(contexto).data(url).build())
        }
    }
    LaunchedEffect(indice, imagenes.size) {
        delay(actual.segundos * 1000L)
        indice = (indice + 1) % imagenes.size
    }
    BackHandler(onBack = alTocar)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = alTocar),
    ) {
        AnimatedContent(
            targetState = indice % imagenes.size,
            transitionSpec = {
                if (transicion == "deslizar") slideInHorizontally(tween(800)) { it } togetherWith slideOutHorizontally(tween(800)) { -it }
                else fadeIn(tween(1000)) togetherWith fadeOut(tween(1000))
            },
            label = "salvapantallas",
        ) { i ->
            val imagen = imagenes[i]
            VistaDiapositiva(imagen, urlFoto(imagen.imagenPath), zoom = transicion == "zoom")
        }
        AvisoTocar(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp))
    }
}

@Composable
private fun VistaDiapositiva(imagen: ImagenSalvapantallas, url: String?, zoom: Boolean) {
    val movil = esMovil()
    // «Zoom»: la imagen se acerca despacio mientras se ve (como en los autoservicios).
    val escala = if (zoom) {
        val acercar = rememberInfiniteTransition(label = "zoom")
        acercar.animateFloat(1f, 1.12f, infiniteRepeatable(tween(imagen.segundos * 1000, easing = LinearEasing), RepeatMode.Restart), label = "escala").value
    } else 1f
    Box(Modifier.fillMaxSize()) {
        if (url != null) {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = imagen.titulo,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = escala; scaleY = escala },
                error = { FondoSinFoto() },
            )
        } else {
            FondoSinFoto()
        }
        val hayTexto = !imagen.titulo.isNullOrBlank() || !imagen.texto.isNullOrBlank()
        if (hayTexto || imagen.esOferta) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                    .padding(start = 28.dp, end = 28.dp, top = 60.dp, bottom = 110.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (imagen.esOferta) {
                    Surface(color = Color(0xFFDC2626), shape = RoundedCornerShape(50)) {
                        Text("OFERTA", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    }
                }
                imagen.titulo?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Color.White, fontSize = if (movil) 30.sp else 44.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, lineHeight = if (movil) 34.sp else 50.sp)
                }
                imagen.texto?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Color.White.copy(alpha = 0.92f), fontSize = if (movil) 18.sp else 24.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Sin foto (una oferta sin imagen): fondo de la casa con un regalo. */
@Composable
private fun FondoSinFoto() {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(FondoOscuro, AzulPedia))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🎁", fontSize = 120.sp)
            Spacer(Modifier.height(140.dp))
        }
    }
}

/** «Toca la pantalla para pedir», latiendo suave. */
@Composable
private fun AvisoTocar(modifier: Modifier) {
    val latido = rememberInfiniteTransition(label = "latido")
    val escala by latido.animateFloat(1f, 1.06f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "escalaAviso")
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(50),
        shadowElevation = 10.dp,
        modifier = modifier.graphicsLayer { scaleX = escala; scaleY = escala },
    ) {
        Text(
            "Toca la pantalla para pedir",
            color = FondoOscuro,
            fontSize = if (esMovil()) 20.sp else 26.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp),
        )
    }
}
