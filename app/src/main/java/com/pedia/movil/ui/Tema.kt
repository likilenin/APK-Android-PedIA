package com.pedia.movil.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// Colores de PedIA (mismo azul que el TPV de escritorio).
val AzulPedia = Color(0xFF2F6FED)
val AzulPediaOscuro = Color(0xFF2557C4)
val AzulSuave = Color(0xFFEAF1FF)
val FondoOscuro = Color(0xFF0F172A)
val Verde = Color(0xFF16A34A)
val VerdeSuave = Color(0xFFDCFCE7)
val Naranja = Color(0xFFEA580C)
val NaranjaSuave = Color(0xFFFFEDD5)
val Rojo = Color(0xFFDC2626)

// Kiosko (estilo autoservicio de comida rápida): fondo crema, tarjetas blancas, acento azul PedIA.
val Acento = AzulPedia
val AcentoSuave = AzulSuave
val Tinta = Color(0xFF1C1C1E)
val Crema = Color(0xFFF6F2EA)
val GrisFoto = Color(0xFFF2F2F2)
val GrisTexto = Color(0xFF6B7280)

private val colores = lightColorScheme(
    primary = AzulPedia,
    onPrimary = Color.White,
    primaryContainer = AzulSuave,
    onPrimaryContainer = AzulPediaOscuro,
    secondary = Color(0xFF475569),
    background = Color(0xFFF8FAFC),
    surface = Color.White,
    surfaceVariant = Color(0xFFF1F5F9),
    error = Rojo,
)

/** La app está pensada para tablet: en un móvil se reduce todo (letras y botones) en esta proporción. */
private const val ESCALA_MOVIL = 0.8f

@Composable
fun esMovil() = LocalConfiguration.current.smallestScreenWidthDp < 600

@Composable
fun TemaPedia(contenido: @Composable () -> Unit) {
    val base = LocalDensity.current
    // Las pantallas tienen tamaños medidos: la letra grande del sistema no debe descuadrarlas.
    val densidad = Density(base.density * (if (esMovil()) ESCALA_MOVIL else 1f), minOf(base.fontScale, 1f))
    CompositionLocalProvider(LocalDensity provides densidad) {
        MaterialTheme(colorScheme = colores, content = contenido)
    }
}

/**
 * Ventana a pantalla completa (el carrusel de un producto en el camarero): el fondo cubre toda la pantalla, también
 * bajo la barra de estado, y el contenido deja el margen de las barras del sistema y del teclado.
 */
@Composable
fun VentanaCompleta(alCerrar: () -> Unit, contenido: @Composable () -> Unit) {
    // No es una ventana de Android aparte (un Dialog): en algunos móviles no se le descuentan las barras del sistema y los
    // botones de abajo quedaban tapados por la barra de navegación. Se pinta en la capa de encima de la propia pantalla
    // (CapasPedia, en MainActivity), que ya deja libres las barras como el resto de la app.
    val clave = remember { Any() }
    val actual by rememberUpdatedState(contenido)
    val cerrar by rememberUpdatedState(alCerrar)
    DisposableEffect(clave) {
        CapasPedia.capas.add(clave to @Composable {
            BackHandler { cerrar() }
            Box(Modifier.fillMaxSize().background(Crema)) { actual() }
        })
        onDispose { CapasPedia.capas.removeAll { it.first === clave } }
    }
}

/** Lo que se pinta a pantalla completa encima de todo (ver VentanaCompleta). */
object CapasPedia {
    val capas = mutableStateListOf<Pair<Any, @Composable () -> Unit>>()
}

/** Se pone al final del contenido de la pantalla: pinta encima las capas abiertas, la última arriba. */
@Composable
fun CapasEncima() {
    CapasPedia.capas.forEach { (clave, capa) -> key(clave) { capa() } }
}

/**
 * Ventana de ficha a casi toda la pantalla. Android la abre sin la escala de TemaPedia: aquí se le vuelve a
 * poner. Ocupa la ventana entera y deja el margen de las barras del sistema y del teclado: si no, en un móvil
 * con botones de navegación lo de abajo de la ficha (el botón de añadir) queda cortado.
 */
@Composable
fun VentanaPedia(alCerrar: () -> Unit, alineacion: Alignment = Alignment.Center, contenido: @Composable () -> Unit) {
    val densidad = LocalDensity.current
    Dialog(onDismissRequest = alCerrar, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        CompositionLocalProvider(LocalDensity provides densidad) {
            Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = alCerrar),
                contentAlignment = alineacion,
            ) { contenido() }
        }
    }
}
