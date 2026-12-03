package com.pedia.movil.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedia.movil.datos.EstadoConexion

private const val CIFRAS_CODIGO = 8

/**
 * PedIA exige emparejar este dispositivo: se escribe el código de 8 cifras que PedIA enseña en el ordenador
 * (Ajustes > Red local > Emparejar un dispositivo). Al completar las 8 cifras se envía solo.
 */
@Composable
fun PantallaEmparejar(
    estado: EstadoConexion.NecesitaCodigo,
    alEnviar: (String) -> Unit,
    alUsarToken: (String) -> Unit,
    alBuscarDeNuevo: () -> Unit,
    alAbrirAjustes: () -> Unit,
) {
    var codigo by remember { mutableStateOf("") }
    // Con un PedIA que aún no empareja con código (o si se prefiere), se escribe o pega el token de dispositivos.
    var conToken by remember { mutableStateOf(estado.pedirToken) }
    var token by remember { mutableStateOf("") }
    LaunchedEffect(estado.pedirToken) { if (estado.pedirToken) conToken = true }
    val foco = remember { FocusRequester() }
    // Un código mal puesto se borra para volver a escribirlo sin tener que quitar cifra a cifra.
    LaunchedEffect(estado.error) { if (estado.error != null) codigo = "" }
    // El teclado vuelve a salir al abrir la pantalla y después de cada intento (el campo se desactiva mientras se comprueba).
    LaunchedEffect(estado.comprobando) { if (!estado.comprobando) runCatching { foco.requestFocus() } }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(FondoOscuro, Color(0xFF1E3A8A))))) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 72.dp),
        ) {
            LogoPedia(tamano = if (esMovil()) 90 else 120, latido = false)
            Spacer(Modifier.height(20.dp))
            Text("Empareja este dispositivo", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                (estado.local.nombreLocal?.let { "$it · " } ?: "") + if (conToken) {
                    "En PedIA, en el ordenador: Ajustes > Conexiones > Red local > Token de dispositivos. Escríbelo o pégalo aquí."
                } else {
                    "En PedIA, en el ordenador: Ajustes > Red local > Emparejar un dispositivo. Escribe aquí el código de $CIFRAS_CODIGO cifras."
                },
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 460.dp),
            )
            Spacer(Modifier.height(24.dp))
            if (conToken) {
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it.trim() },
                    enabled = !estado.comprobando,
                    singleLine = true,
                    label = { Text("Token de dispositivos", color = Color.White.copy(alpha = 0.7f)) },
                    textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                        cursorColor = Color.White,
                    ),
                    modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { alUsarToken(token) },
                    enabled = token.isNotBlank() && !estado.comprobando,
                    modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().height(52.dp),
                ) { Text("Conectar", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            } else OutlinedTextField(
                value = codigo,
                onValueChange = { nuevo ->
                    val limpio = nuevo.filter(Char::isDigit).take(CIFRAS_CODIGO)
                    codigo = limpio
                    if (limpio.length == CIFRAS_CODIGO && !estado.comprobando) alEnviar(limpio)
                },
                enabled = !estado.comprobando,
                singleLine = true,
                placeholder = { Text("00000000", color = Color.White.copy(alpha = 0.3f), fontSize = 30.sp, letterSpacing = 6.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                textStyle = TextStyle(color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp, textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                    disabledBorderColor = Color.White.copy(alpha = 0.3f),
                    cursorColor = Color.White,
                ),
                modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth().focusRequester(foco),
            )
            Spacer(Modifier.height(16.dp))
            when {
                estado.comprobando -> CircularProgressIndicator(color = Color.White, modifier = Modifier.size(32.dp))
                estado.error != null -> AvisoError(estado.error)
                else -> Text("El código vale 10 minutos y se usa una sola vez.", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { conToken = !conToken }) {
                Text(if (conToken) "Tengo un código de 8 cifras" else "Tengo un token de dispositivos", color = Color.White)
            }
            TextButton(onClick = alBuscarDeNuevo) { Text("Buscar PedIA de nuevo", color = Color.White) }
        }
        IconButton(onClick = alAbrirAjustes, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) {
            Icon(Icons.Filled.Settings, contentDescription = "Ajustes", tint = Color.White, modifier = Modifier.size(30.dp))
        }
    }
}
