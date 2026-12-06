package com.pedia.movil.ui.kiosco

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import com.pedia.movil.datos.Carta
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
import androidx.compose.ui.text.style.TextAlign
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

/** La familia «Ofertas» en la columna de familias del kiosko (la primera). */
@Composable
fun TileOfertas(marcada: Boolean, alPulsar: () -> Unit) {
    val movil = esMovil()
    Surface(
        onClick = alPulsar,
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(if (marcada) 3.dp else 1.dp, if (marcada) Acento else Color(0xFFE5E7EB)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(if (movil) 64.dp else 84.dp).background(Color(0xFFFFF1E6)), contentAlignment = Alignment.Center) {
                Text("🎁", fontSize = if (movil) 30.sp else 40.sp)
            }
            Text(
                "Ofertas",
                fontSize = if (movil) 12.sp else 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (marcada) Color.White else Tinta,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().background(if (marcada) Acento else Color.White).padding(vertical = 6.dp, horizontal = 4.dp),
            )
        }
    }
}

/**
 * Lo que se ve al elegir la familia «Ofertas»: cada oferta en grande, con su foto, su texto y cómo va con lo que lleva
 * el pedido, y un botón para ir a los productos con los que se consigue.
 */
@Composable
fun GridOfertas(vm: KioscoVM, carta: Carta, alIrAFamilia: (Long) -> Unit) {
    val movil = esMovil()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (movil) 240.dp else 320.dp),
        contentPadding = PaddingValues(if (movil) 12.dp else 18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        gridItems(vm.estadosOfertas(), key = { it.oferta.id }) { e ->
            // Con qué productos se consigue: las familias de la oferta (si son de esta carta) o, por importe, cualquiera.
            val familias = e.oferta.condicion.familias.mapNotNull { f -> carta.categorias.firstOrNull { it.id == f.id } }
            Surface(color = Color.White, shape = RoundedCornerShape(20.dp), shadowElevation = 2.dp) {
                Column {
                    val url = vm.urlFoto(e.oferta.fotoPath)
                    Box(Modifier.fillMaxWidth().aspectRatio(1.8f)) {
                        if (url == null) {
                            Box(Modifier.fillMaxSize().background(Color(0xFFFFF1E6)), contentAlignment = Alignment.Center) { Text("🎁", fontSize = 64.sp) }
                        } else {
                            SubcomposeAsyncImage(
                                model = url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                error = { Box(Modifier.fillMaxSize().background(Color(0xFFFFF1E6)), contentAlignment = Alignment.Center) { Text("🎁", fontSize = 64.sp) } },
                            )
                        }
                    }
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(e.oferta.nombre, fontSize = 20.sp, fontWeight = FontWeight.Black, color = Tinta)
                        e.oferta.texto?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 15.sp, color = GrisTexto, lineHeight = 19.sp) }
                        Surface(color = if (e.regalos > 0) FondoRegalo else Color(0xFFF3F4F6), shape = RoundedCornerShape(12.dp)) {
                            Text(
                                e.mensaje,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (e.regalos > 0) VerdeRegalo else Tinta,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        if (familias.isNotEmpty()) {
                            familias.forEach { f ->
                                Button(
                                    onClick = { alIrAFamilia(f.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Acento),
                                    modifier = Modifier.fillMaxWidth().height(50.dp),
                                ) { Text("Ver ${f.nombre}", fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                            }
                        } else carta.categorias.firstOrNull()?.let { primera ->
                            Button(
                                onClick = { alIrAFamilia(primera.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = Acento),
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                            ) { Text("Ver la carta", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }
    }
}
