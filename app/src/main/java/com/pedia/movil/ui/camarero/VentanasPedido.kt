package com.pedia.movil.ui.camarero

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedia.movil.datos.ALERGENOS
import com.pedia.movil.datos.ATAJOS_HORA
import com.pedia.movil.datos.Ajustes
import com.pedia.movil.datos.CalculoCumple
import com.pedia.movil.datos.Cliente
import com.pedia.movil.datos.ConfigCumple
import com.pedia.movil.datos.Cumple
import com.pedia.movil.datos.DatosCliente
import com.pedia.movil.datos.Destino
import com.pedia.movil.datos.LineaCumple
import com.pedia.movil.datos.Producto
import com.pedia.movil.datos.cifras
import com.pedia.movil.datos.eurosACentimos
import com.pedia.movil.datos.filtrarClientes
import com.pedia.movil.datos.horaDentroDe
import com.pedia.movil.datos.horaValida
import com.pedia.movil.datos.mensajeUsuario
import com.pedia.movil.datos.mismoTelefono
import com.pedia.movil.datos.tartasElegibles
import com.pedia.movil.datos.tramoQueCorresponde
import com.pedia.movil.ui.AzulPedia
import com.pedia.movil.ui.AzulSuave
import com.pedia.movil.ui.BotonRedondo
import com.pedia.movil.ui.FondoOscuro
import com.pedia.movil.ui.Naranja
import com.pedia.movil.ui.NaranjaSuave
import com.pedia.movil.ui.Rojo
import com.pedia.movil.ui.SelectorCantidad
import com.pedia.movil.ui.VentanaCompleta
import com.pedia.movil.ui.euros
import kotlinx.coroutines.delay

// Las pestañas de «Nuevo pedido» de PedIA y sus ventanas: cliente (a domicilio y para recoger), cumpleaños,
// avisador, alergias, artículo de precio libre y aviso de pedido mínimo.

@Composable
fun BarraDestinos(vm: CamareroVM) {
    Surface(color = Color.White, shadowElevation = 1.dp) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Destino.entries.forEach { d ->
                FilterChip(
                    selected = vm.destino == d,
                    onClick = { vm.elegirDestino(d) },
                    label = { Text(d.corta, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp)) },
                )
            }
        }
    }
}

/** La ventana que toque antes de enviar. */
@Composable
fun VentanasPedido(vm: CamareroVM, ajustes: Ajustes, mesa: String) {
    val carta = vm.carta ?: return
    when (vm.ventana) {
        Ventana.CLIENTE -> VentanaCliente(
            vm, ajustes,
            textoAceptar = "Aceptar pedido",
            alAceptar = { vm.datosCliente = it; vm.seguir(Ventana.CLIENTE) },
            alCancelar = { vm.datosCliente = it; vm.ventana = null },
        )
        Ventana.CUMPLE -> VentanaCumple(vm, ajustes)
        Ventana.AVISADOR -> DialogoAvisador(
            cantidad = carta.avisadores,
            alElegir = { vm.elegirAvisador(it); vm.seguir(Ventana.AVISADOR) },
            alCancelar = { vm.ventana = null },
        )
        Ventana.MINIMO -> AlertDialog(
            onDismissRequest = { vm.ventana = null },
            title = { Text("El pedido no llega al mínimo") },
            text = {
                Text(
                    "El mínimo a domicilio es ${euros(carta.pedidoMinimo)} y este pedido suma ${euros(vm.subtotal())}.",
                    fontSize = 18.sp,
                )
            },
            confirmButton = { Button(onClick = { vm.ventana = null }) { Text("Volver al pedido") } },
            dismissButton = { OutlinedButton(onClick = { vm.seguir(Ventana.MINIMO) }) { Text("Aceptar igualmente") } },
        )
        Ventana.MESA_OCUPADA -> AlertDialog(
            onDismissRequest = { vm.ventana = null },
            title = { Text("La mesa $mesa ya tiene un pedido") },
            text = { Text("El cumpleaños saldrá como un pedido aparte en la misma mesa. Dentro de la mesa podrás cambiar de uno a otro.") },
            confirmButton = { Button(onClick = { vm.seguir(Ventana.MESA_OCUPADA) }) { Text("Crear el cumpleaños") } },
            dismissButton = { TextButton(onClick = { vm.ventana = null }) { Text("Cancelar") } },
        )
        null -> Unit
    }
}

// ---------- Avisador ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DialogoAvisador(cantidad: Int, alElegir: (Int?) -> Unit, alCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text("¿Qué avisador lleva el pedido?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { alElegir(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Sin avisador", fontSize = 17.sp)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..cantidad).forEach { n ->
                        OutlinedButton(onClick = { alElegir(n) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(56.dp).heightIn(min = 48.dp)) {
                            Text(n.toString(), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCancelar) { Text("Cancelar") } },
    )
}

// ---------- Alergias del cliente ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DialogoAlergias(valor: List<String>, alCambiar: (List<String>) -> Unit, alCerrar: () -> Unit) {
    var libre by remember { mutableStateOf("") }
    val claves = ALERGENOS.map { it.clave }.toSet()
    fun anadirLibre() {
        val nuevas = libre.split(',', ';').map { it.trim() }.filter { n -> n.isNotEmpty() && valor.none { it.equals(n, ignoreCase = true) } }
        if (nuevas.isNotEmpty()) alCambiar(valor + nuevas)
        libre = ""
    }
    AlertDialog(
        onDismissRequest = { anadirLibre(); alCerrar() },
        title = { Text("Alergias del cliente") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ALERGENOS.forEach { a ->
                        FilterChip(
                            selected = a.clave in valor,
                            onClick = { alCambiar(if (a.clave in valor) valor - a.clave else valor + a.clave) },
                            label = { Text("${a.icono} ${a.nombre}") },
                        )
                    }
                    valor.filter { it !in claves }.forEach { t ->
                        FilterChip(selected = true, onClick = { alCambiar(valor - t) }, label = { Text("$t ✕") })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = libre,
                        onValueChange = { libre = it.take(60) },
                        label = { Text("Otra alergia") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = ::anadirLibre, enabled = libre.isNotBlank()) { Text("Añadir") }
                }
            }
        },
        confirmButton = { Button(onClick = { anadirLibre(); alCerrar() }) { Text("Hecho") } },
    )
}

/** «Gluten, Lácteos, kiwi». */
fun textoAlergias(valor: List<String>) = valor.joinToString(", ") { c -> ALERGENOS.firstOrNull { it.clave == c }?.nombre ?: c }

// ---------- Artículo de precio libre ----------

@Composable
fun DialogoArticuloLibre(producto: Producto, alAceptar: (String, Long) -> Unit, alCancelar: () -> Unit) {
    var texto by remember { mutableStateOf("") }
    var precio by remember { mutableStateOf("") }
    val centimos = eurosACentimos(precio)
    val listo = texto.isNotBlank() && centimos != null
    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text(producto.nombre) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Escribe lo que quieras y el precio que quieras.")
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it.take(120) },
                    label = { Text("¿Qué es?") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = precio,
                    onValueChange = { precio = it.take(10) },
                    label = { Text("Precio (€)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { alAceptar(texto.trim(), centimos!!) }, enabled = listo) {
                Text(if (listo) "Añadir · ${euros(centimos!!)}" else "Añadir")
            }
        },
        dismissButton = { TextButton(onClick = alCancelar) { Text("Cancelar") } },
    )
}

// ---------- Cliente (a domicilio y para recoger) ----------

private const val CLIENTES_A_LA_VISTA = 5

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VentanaCliente(
    vm: CamareroVM,
    ajustes: Ajustes,
    textoAceptar: String,
    alAceptar: (DatosCliente) -> Unit,
    alCancelar: (DatosCliente) -> Unit,
) {
    val carta = vm.carta ?: return
    val domicilio = vm.destino == Destino.DOMICILIO
    var datos by remember { mutableStateOf(vm.datosCliente) }
    var clientes by remember { mutableStateOf<List<Cliente>>(emptyList()) }
    var estado by remember { mutableStateOf("Cargando clientes…") }
    var buscar by remember { mutableStateOf("") }
    var avisadorElegido by remember { mutableStateOf(vm.datosCliente.avisador != null) }
    var elegirAvisador by remember { mutableStateOf(false) }
    var intentado by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            clientes = ajustes.api().clientes()
            estado = ""
        } catch (e: Exception) {
            estado = "No se han podido leer los clientes: ${e.mensajeUsuario()}"
        }
    }

    fun usar(c: Cliente) {
        datos = datos.copy(id = c.id, nombre = c.nombre.orEmpty(), telefono = c.telefono.orEmpty(), direccion = if (domicilio) c.direccion.orEmpty() else "")
        buscar = ""
    }

    val enBarra = !domicilio && datos.enBarra
    val pideAvisador = enBarra && carta.avisadores > 0
    val falta = when {
        domicilio && cifras(datos.telefono).length < 6 -> "Escribe el teléfono"
        domicilio && datos.direccion.isBlank() -> "Escribe la dirección"
        !domicilio && !enBarra && !datos.hayDatos -> "Escribe el nombre o el teléfono"
        !domicilio && datos.horaRecogida.isNotBlank() && !horaValida(datos.horaRecogida) -> "La hora se escribe así: 21:30"
        pideAvisador && !avisadorElegido -> "Elige el avisador (o «Sin avisador»)"
        else -> null
    }
    val limpios = datos.copy(
        nombre = datos.nombre.trim(),
        telefono = datos.telefono.trim(),
        direccion = if (domicilio) datos.direccion.trim() else "",
        horaRecogida = if (domicilio) "" else datos.horaRecogida.trim(),
        enBarra = enBarra,
        avisador = datos.avisador.takeIf { pideAvisador },
    )
    val delTelefono = clientes.firstOrNull { it.id != datos.id && mismoTelefono(it.telefono, datos.telefono) }

    VentanaCompleta(alCerrar = { alCancelar(datos) }) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = FondoOscuro, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(if (domicilio) "Pedido a domicilio" else "Pedido para recoger", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Total ${euros(vm.totalNuevo())}", color = Color.White.copy(alpha = 0.8f))
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = buscar,
                    onValueChange = { buscar = it },
                    label = { Text("Buscar cliente: nombre, teléfono o dirección") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (estado.isNotEmpty()) Text(estado, color = Color.Gray)
                if (buscar.isNotBlank()) {
                    val hallados = filtrarClientes(clientes, buscar)
                    hallados.take(CLIENTES_A_LA_VISTA).forEach { c ->
                        Surface(onClick = { usar(c) }, color = AzulSuave, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text(listOfNotNull(c.nombre, c.telefono).joinToString(" · ").ifBlank { "Sin nombre" }, fontWeight = FontWeight.Bold)
                                c.direccion?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                    }
                    if (hallados.isEmpty()) Text("Ningún cliente con eso: escribe sus datos abajo.", color = Color.Gray)
                    if (hallados.size > CLIENTES_A_LA_VISTA) Text("Hay ${hallados.size - CLIENTES_A_LA_VISTA} más: sigue escribiendo.", color = Color.Gray, fontSize = 13.sp)
                }
                HorizontalDivider()
                OutlinedTextField(
                    value = datos.telefono,
                    onValueChange = { datos = datos.copy(telefono = it.take(40)) },
                    label = { Text(if (domicilio) "Teléfono *" else "Teléfono") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                delTelefono?.let { c ->
                    Surface(color = NaranjaSuave, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Ese teléfono es de ${c.nombre ?: "un cliente sin nombre"}", modifier = Modifier.weight(1f))
                            TextButton(onClick = { usar(c) }) { Text("Usar sus datos") }
                        }
                    }
                }
                OutlinedTextField(
                    value = datos.nombre,
                    onValueChange = { datos = datos.copy(nombre = it.take(120)) },
                    label = { Text("Nombre") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (domicilio) OutlinedTextField(
                    value = datos.direccion,
                    onValueChange = { datos = datos.copy(direccion = it.take(250)) },
                    label = { Text("Dirección *") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { datos = DatosCliente(); avisadorElegido = false; buscar = "" }) { Text("Vaciar datos") }

                if (!domicilio) {
                    HorizontalDivider()
                    OutlinedTextField(
                        value = datos.horaRecogida,
                        onValueChange = { datos = datos.copy(horaRecogida = it.take(5)) },
                        label = { Text("Hora de recogida (opcional), p. ej. 21:30") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ATAJOS_HORA.forEach { (minutos, texto) ->
                            OutlinedButton(onClick = { datos = datos.copy(horaRecogida = horaDentroDe(minutos)) }) { Text(texto) }
                        }
                        if (datos.horaRecogida.isNotEmpty()) TextButton(onClick = { datos = datos.copy(horaRecogida = "") }) { Text("Sin hora") }
                    }
                    val puedeBarra = carta.aceptaCumple || datos.enBarra
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().toggleable(value = datos.enBarra, enabled = puedeBarra, role = Role.Switch) { datos = datos.copy(enBarra = it) },
                    ) {
                        Text("Llevar en barra", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Switch(checked = datos.enBarra, onCheckedChange = null, enabled = puedeBarra)
                    }
                    if (!carta.aceptaCumple) Text("Este PedIA todavía no acepta «Llevar en barra» desde la app.", color = Color.Gray, fontSize = 13.sp)
                    if (pideAvisador) OutlinedButton(onClick = { elegirAvisador = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(
                            when {
                                !avisadorElegido -> "¿Qué avisador lleva el pedido?"
                                datos.avisador == null -> "Sin avisador"
                                else -> "Avisador nº ${datos.avisador}"
                            },
                            fontSize = 17.sp,
                        )
                    }
                }
            }
            Surface(shadowElevation = 8.dp) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    if (intentado && falta != null) Text(falta, color = Rojo, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { alCancelar(datos) }, modifier = Modifier.heightIn(min = 56.dp)) { Text("Cancelar") }
                        Button(
                            onClick = { if (falta == null) alAceptar(limpios) else intentado = true },
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                        ) { Text(textoAceptar, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
    if (elegirAvisador) DialogoAvisador(
        cantidad = carta.avisadores,
        alElegir = { datos = datos.copy(avisador = it); avisadorElegido = true; elegirAvisador = false },
        alCancelar = { elegirAvisador = false },
    )
}

// ---------- Cumpleaños ----------

/** Con una tarta más grande los dos suplementos se enseñan por separado, aunque el de personas salga a 0. */
fun lineasDeCumple(calculo: CalculoCumple, config: ConfigCumple?): List<LineaCumple> {
    val incluida = config?.tramos?.firstOrNull { it.id == calculo.corresponde } ?: return calculo.lineas
    if (calculo.elegida == calculo.corresponde || calculo.lineas.any { it.clave == "de_mas" }) return calculo.lineas
    val i = calculo.lineas.indexOfFirst { it.clave == "diferencia" } + 1
    return calculo.lineas.take(i) + LineaCumple("de_mas", "Personas de más (no pasan de ${incluida.max})", 0) + calculo.lineas.drop(i)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VentanaCumple(vm: CamareroVM, ajustes: Ajustes) {
    val inicial = vm.cumple
    var config by remember { mutableStateOf<ConfigCumple?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var ninos by remember { mutableStateOf(inicial?.ninos ?: 0) }
    var adultos by remember { mutableStateOf(inicial?.adultos ?: 0) }
    var conTarta by remember { mutableStateOf(inicial?.conTartaPizzeria ?: true) }
    var tramoElegido by remember { mutableStateOf(inicial?.tramoId) }
    var articulos by remember { mutableStateOf(inicial?.articulos ?: emptyMap()) }
    var calculo by remember { mutableStateOf<CalculoCumple?>(null) }
    var preguntarAsistentes by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            config = ajustes.api().cumpleanos()
        } catch (e: Exception) {
            error = e.mensajeUsuario()
        }
    }

    val personas = ninos + adultos
    val validas = personas in 1..500 && (!conTarta || ninos >= 1)
    val tramos = config?.tramos.orEmpty()
    val elegibles = if (conTarta && ninos >= 1) tartasElegibles(tramos, ninos) else emptyList()
    val corresponde = if (conTarta) tramoQueCorresponde(tramos, ninos) else null
    // Si al cambiar los niños la tarta elegida queda más pequeña que la que toca, vuelve a «la que corresponde».
    val tramo = tramoElegido?.takeIf { t -> elegibles.any { it.id == t } }

    // La cuenta la hace PedIA cada vez que cambia algo (con un respiro para no preguntar en cada toque).
    LaunchedEffect(config, ninos, adultos, conTarta, tramo, articulos) {
        calculo = null
        if (config == null || !validas) return@LaunchedEffect
        delay(200)
        try {
            calculo = ajustes.api().calcularCumpleanos(ninos, adultos, conTarta, tramo, articulos)
            error = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.mensajeUsuario()
        }
    }

    val cerrar = { vm.ventana = null }
    VentanaCompleta(alCerrar = cerrar) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = FondoOscuro, modifier = Modifier.fillMaxWidth()) {
                Text("🎂 Cumpleaños", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (vm.carta?.aceptaCumple != true) {
                    Surface(color = NaranjaSuave, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Este PedIA todavía no acepta cumpleaños desde la app: puedes ver la cuenta, pero para enviarlo hay que actualizar PedIA o tomarlo en el TPV.",
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
                error?.let { Text(it, color = Rojo) }
                Contador("Niños", ninos) { ninos = it }
                Contador("Adultos", adultos) { adultos = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(conTarta, { conTarta = true }, { Text("Tarta de la pizzería", modifier = Modifier.padding(vertical = 10.dp)) })
                    FilterChip(!conTarta, { conTarta = false }, { Text("La traen ellos", modifier = Modifier.padding(vertical = 10.dp)) })
                }
                config?.let { c ->
                    Text(
                        when {
                            !conTarta -> "Cada persona cuenta ${euros(c.servicio.precio)}. Lo que pidan va a precio de carta (no uses los productos de la familia Cumpleaños)."
                            corresponde != null -> "Incluida en el menú de los niños: Tarta de ${euros(corresponde.precio)} (de ${corresponde.min} a ${corresponde.max} niños)."
                            c.tramos.isEmpty() -> "No hay tartas definidas en Productos > Cumpleaños."
                            else -> "Pon cuántos niños son: la tarta va según los niños."
                        },
                        color = Color.DarkGray,
                    )
                }
                if (elegibles.size > 1) {
                    Text("¿Quieren una tarta más grande?", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        elegibles.forEachIndexed { i, t ->
                            FilterChip(
                                selected = (tramo ?: corresponde?.id) == t.id,
                                onClick = { if (i == 0) tramoElegido = null else preguntarAsistentes = t.id },
                                label = {
                                    Column(Modifier.padding(vertical = 6.dp)) {
                                        Text(euros(t.precio), fontWeight = FontWeight.Bold)
                                        Text(if (i == 0) "Incluida" else "${t.min} a ${t.max} niños", fontSize = 12.sp)
                                    }
                                },
                            )
                        }
                    }
                }
                config?.articulos?.takeIf { it.isNotEmpty() }?.let { lista ->
                    Text("Artículos", fontWeight = FontWeight.Bold)
                    lista.forEach { a ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(a.nombre)
                                Text(euros(a.precio), fontSize = 13.sp, color = Color.Gray)
                            }
                            SelectorCantidad(articulos[a.id] ?: 0, { n -> articulos = articulos + (a.id to n.coerceIn(0, 99)) }, minimo = 0, tamano = 40.dp)
                        }
                    }
                }
                HorizontalDivider()
                val hecha = calculo
                if (hecha == null) {
                    Text(if (validas) "Calculando…" else "La cuenta sale aquí cuando pongas cuántos son.", color = Color.Gray)
                } else {
                    lineasDeCumple(hecha, config).forEach { l -> FilaImporte(l.concepto, l.importe) }
                    hecha.avisos.forEach { Text(it, color = Naranja) }
                    FilaImporte("Total del cumpleaños", hecha.total, destacada = true)
                }
            }
            Surface(shadowElevation = 8.dp) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = cerrar, modifier = Modifier.heightIn(min = 56.dp)) { Text("Cancelar") }
                    Button(
                        onClick = { calculo?.let { vm.ponerCumple(Cumple(ninos, adultos, conTarta, tramo, articulos.filterValues { n -> n > 0 }, it)) } },
                        enabled = validas && calculo != null,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    ) { Text(if (inicial != null) "Guardar" else "Añadir al pedido", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    preguntarAsistentes?.let { tramoPedido ->
        var total by remember(tramoPedido) { mutableStateOf(if (adultos > 0) personas else ninos) }
        AlertDialog(
            onDismissRequest = { preguntarAsistentes = null },
            title = { Text("¿Cuántas personas han asistido en total al cumpleaños?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Contador("Total", total) { total = it }
                    Text(
                        if (total < ninos) "De $ninos (los niños) a 500." else "Niños y adultos juntos ($ninos ${if (ninos == 1) "niño" else "niños"}).",
                        color = Color.DarkGray,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { adultos = total - ninos; tramoElegido = tramoPedido; preguntarAsistentes = null },
                    enabled = total in ninos..500,
                ) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { preguntarAsistentes = null }) { Text("Cancelar") } },
        )
    }
}

/** − [número que también se puede escribir] + */
@Composable
private fun Contador(etiqueta: String, valor: Int, alCambiar: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(etiqueta, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        BotonRedondo("−", 48.dp, activo = valor > 0) { alCambiar(valor - 1) }
        OutlinedTextField(
            value = if (valor == 0) "" else valor.toString(),
            onValueChange = { t -> alCambiar((t.filter { it.isDigit() }.take(3).toIntOrNull() ?: 0).coerceAtMost(500)) },
            placeholder = { Text("0") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.width(86.dp),
        )
        BotonRedondo("+", 48.dp) { alCambiar((valor + 1).coerceAtMost(500)) }
    }
}

@Composable
fun FilaImporte(concepto: String, importe: Long, destacada: Boolean = false) {
    Row(Modifier.fillMaxWidth().background(Color.Transparent)) {
        Text(concepto, fontWeight = if (destacada) FontWeight.Bold else FontWeight.Normal, fontSize = if (destacada) 18.sp else 15.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(euros(importe), fontWeight = if (destacada) FontWeight.Black else FontWeight.Medium, fontSize = if (destacada) 18.sp else 15.sp, color = if (destacada) AzulPedia else Color.DarkGray)
    }
}
