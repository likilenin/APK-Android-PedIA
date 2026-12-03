package com.pedia.movil.ui.kiosco

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.pedia.movil.datos.EstadoOferta
import com.pedia.movil.datos.Oferta
import com.pedia.movil.ui.Acento
import com.pedia.movil.ui.GrisTexto
import com.pedia.movil.ui.Tinta
import com.pedia.movil.ui.esMovil
import kotlinx.coroutines.delay

private val VerdeRegalo = Color(0xFF15803D)
private val FondoRegalo = Color(0xFFDCFCE7)

/** Foto de la oferta (como las de los productos) o, sin foto, un regalo. */
@Composable
private fun FotoOferta(url: String?, tamano: Dp) {
    val sinFoto: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(Color(0xFFFFF1E6)), contentAlignment = Alignment.Center) {
            Text("🎁", fontSize = (tamano.value * 0.5f).sp)
        }
    }
    Box(Modifier.size(tamano).clip(RoundedCornerShape(14.dp))) {
        if (url == null) sinFoto()
        else SubcomposeAsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { sinFoto() },
            error = { sinFoto() },
        )
    }
}

/** Una oferta: foto, nombre y su texto (o, en el pedido, cómo va: «¡Llevas de regalo…!» / lo que falta). */
@Composable
private fun FilaOferta(oferta: Oferta, urlFoto: String?, linea2: String?, cumplida: Boolean, tamanoFoto: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FotoOferta(urlFoto, tamanoFoto)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(oferta.nombre, fontWeight = FontWeight.Black, fontSize = 17.sp, color = Tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            linea2?.let {
                Text(
                    it,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    color = if (cumplida) VerdeRegalo else GrisTexto,
                    fontWeight = if (cumplida) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** En la carta, bajo el nombre de la familia: las ofertas del kiosko y cómo va cada una con lo que lleva el pedido. */
@Composable
fun FranjaOfertas(vm: KioscoVM) {
    val estados = vm.estadosOfertas()
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(estados, key = { it.oferta.id }) { e ->
            Surface(
                color = if (e.regalos > 0) FondoRegalo else Color.White,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 1.dp,
                modifier = Modifier.widthIn(max = if (esMovil()) 300.dp else 380.dp),
            ) {
                Box(Modifier.padding(10.dp)) {
                    FilaOferta(
                        e.oferta,
                        vm.urlFoto(e.oferta.fotoPath),
                        if (vm.lineas.isEmpty()) e.oferta.texto else e.mensaje,
                        cumplida = e.regalos > 0,
                        tamanoFoto = 52.dp,
                    )
                }
            }
        }
    }
}

/** En «Revisa tu pedido»: cada oferta con lo que lleva o lo que le falta, y elegir el regalo si hay que elegirlo. */
@Composable
fun PanelOfertas(vm: KioscoVM, habilitado: Boolean, alElegirRegalo: (Oferta) -> Unit) {
    val estados: List<EstadoOferta> = vm.estadosOfertas()
    val porElegir = vm.regaloPorElegir()
    Surface(color = Color.White, shape = RoundedCornerShape(20.dp), shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(if (esMovil()) 12.dp else 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Ofertas", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Tinta)
            estados.forEach { e ->
                FilaOferta(e.oferta, vm.urlFoto(e.oferta.fotoPath), e.mensaje, cumplida = e.regalos > 0, tamanoFoto = 56.dp)
                if (porElegir?.id == e.oferta.id) {
                    Button(
                        onClick = { alElegirRegalo(e.oferta) },
                        enabled = habilitado,
                        colors = ButtonDefaults.buttonColors(containerColor = Acento),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Elige tu regalo", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/** En la bienvenida: las ofertas, una tras otra, con su foto y su texto. */
@Composable
fun OfertaBienvenida(vm: KioscoVM, modifier: Modifier = Modifier) {
    val ofertas = vm.ofertas
    if (ofertas.isEmpty()) return
    var indice by remember { mutableIntStateOf(0) }
    LaunchedEffect(ofertas.size) {
        while (ofertas.size > 1) {
            delay(5000)
            indice = (indice + 1) % ofertas.size
        }
    }
    Crossfade(targetState = ofertas[indice % ofertas.size], animationSpec = tween(500), label = "oferta", modifier = modifier) { oferta ->
        Surface(color = Color.White, shape = RoundedCornerShape(24.dp), shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.padding(14.dp)) {
                FilaOferta(oferta, vm.urlFoto(oferta.fotoPath), oferta.texto, cumplida = false, tamanoFoto = if (esMovil()) 64.dp else 84.dp)
            }
        }
    }
}
