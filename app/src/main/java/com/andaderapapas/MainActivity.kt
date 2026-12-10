package com.andaderapapas

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale

// Colores de la app
private val Azul = Color(0xFF1565C0)
private val Verde = Color(0xFF2E7D32)
private val Rojo = Color(0xFFC62828)
private val Naranja = Color(0xFFEF6C00)
private val Gris = Color(0xFF757575)
private val Fondo = Color(0xFFF2F4F7)

// Paletas para modo claro y modo oscuro.
// Los colores de estado (verde, naranja, rojo) son iguales en los dos porque llevan texto blanco encima.
private val TemaClaro = lightColorScheme(
    primary = Azul,
    background = Fondo,
    surface = Color.White,
    onSurfaceVariant = Gris,                 // textos secundarios
    tertiaryContainer = Color(0xFFFFF3E0),   // fondo de los avisos
    onTertiaryContainer = Color(0xFF3E2723)
)
private val TemaOscuro = darkColorScheme(
    primary = Color(0xFF90CAF9),             // azul mas claro para que se lea sobre fondo oscuro
    onPrimary = Color(0xFF0D2A4A),
    background = Color(0xFF121417),
    surface = Color(0xFF1E2227),
    onSurfaceVariant = Color(0xFFB0B4BA),
    tertiaryContainer = Color(0xFF4A3216),
    onTertiaryContainer = Color(0xFFFFE0B2)
)

// Gris para textos secundarios: cambia segun el tema
private val GrisTexto: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

// Modo del tema que eligio el usuario (se guarda en el celular)
enum class ModoTema(val etiqueta: String) { AUTO("🌓 Auto"), CLARO("☀️ Claro"), OSCURO("🌙 Oscuro") }

class MainActivity : ComponentActivity() {
    private val vm: AndaderaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)   // la pantalla no se apaga mientras se vigila
        val ajustes = getSharedPreferences("ajustes", MODE_PRIVATE)
        setContent {
            var modo by remember {
                mutableStateOf(ModoTema.entries.getOrElse(ajustes.getInt("tema", 0)) { ModoTema.AUTO })
            }
            val oscuro = when (modo) {
                ModoTema.AUTO -> isSystemInDarkTheme()   // sigue el modo del celular
                ModoTema.CLARO -> false
                ModoTema.OSCURO -> true
            }
            // Iconos de la barra de estado claros u oscuros segun el tema elegido
            DisposableEffect(oscuro) {
                val transparente = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(transparente, transparente) { oscuro },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF),
                        android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)
                    ) { oscuro }
                )
                onDispose {}
            }
            MaterialTheme(colorScheme = if (oscuro) TemaOscuro else TemaClaro) {
                PantallaPrincipal(vm, modo) {
                    modo = ModoTema.entries[(modo.ordinal + 1) % ModoTema.entries.size]
                    ajustes.edit().putInt("tema", modo.ordinal).apply()
                }
            }
        }
    }
}

@Composable
fun PantallaPrincipal(vm: AndaderaViewModel, modo: ModoTema, cambiarTema: () -> Unit) {
    var pestana by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { margen ->
        Column(
            Modifier
                .padding(margen)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Encabezado(vm, modo, cambiarTema)
            vm.aviso?.let { Aviso(it) { vm.aviso = null } }
            if (vm.conexion != Conexion.CONECTADO) PanelConexion(vm)
            Selector(pestana) { pestana = it }
            if (pestana == 0) PanelPapas(vm) else PanelTecnico(vm)
        }
    }
}

// ---------------- Encabezado y conexion ----------------

@Composable
fun Encabezado(vm: AndaderaViewModel, modo: ModoTema, cambiarTema: () -> Unit) {
    val (color, texto) = when (vm.conexion) {
        Conexion.CONECTADO -> Verde to "Conectado"
        Conexion.CONECTANDO -> Naranja to "Conectando..."
        Conexion.DESCONECTADO -> Rojo to "Sin conexión"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Andadera inteligente", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(color, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (vm.conexion == Conexion.CONECTADO) "$texto a ${vm.nombreDispositivo}" else texto,
                    fontSize = 14.sp, color = GrisTexto
                )
            }
        }
        TextButton(onClick = cambiarTema) { Text(modo.etiqueta) }
        if (vm.conexion == Conexion.CONECTADO) {
            TextButton(onClick = { vm.desconectar() }) { Text("Desconectar") }
        }
    }
}

@Composable
fun Aviso(texto: String, cerrar: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(texto, Modifier.weight(1f), fontSize = 14.sp)
            TextButton(onClick = cerrar) { Text("OK") }
        }
    }
}

@Composable
fun PanelConexion(vm: AndaderaViewModel) {
    val ctx = LocalContext.current
    val permisos = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyArray()
    var tienePermiso by remember {
        mutableStateOf(permisos.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED })
    }
    var refrescar by remember { mutableIntStateOf(0) }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        tienePermiso = r.values.all { it }
    }
    val encenderBt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refrescar++
    }

    Tarjeta("Conectar a la andadera") {
        when {
            !vm.hayBluetooth -> Text("Este celular no tiene Bluetooth.")
            !tienePermiso -> {
                Text("La app necesita permiso para usar el Bluetooth (dispositivos cercanos).")
                Button(onClick = { pedirPermiso.launch(permisos) }, Modifier.fillMaxWidth()) { Text("Dar permiso") }
            }
            vm.conexion == Conexion.CONECTANDO -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text("Conectando a ${vm.nombreDispositivo}...")
            }
            refrescar >= 0 && !vm.bluetoothEncendido -> {
                Text("El Bluetooth está apagado.")
                Button(
                    onClick = { encenderBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                    Modifier.fillMaxWidth()
                ) { Text("Encender Bluetooth") }
            }
            else -> {
                val lista = remember(refrescar, tienePermiso) { vm.dispositivosEmparejados() }
                if (lista.isEmpty()) {
                    Text("No hay dispositivos emparejados. Empareja el HC-06 en los ajustes de Bluetooth (PIN 1234 o 0000).")
                } else {
                    Text("Elige el módulo de la andadera (normalmente HC-06):", fontSize = 14.sp, color = GrisTexto)
                    lista.forEach { d ->
                        OutlinedButton(onClick = { vm.conectar(d) }, Modifier.fillMaxWidth()) {
                            Text("${vm.nombreDe(d)}  (${d.address})")
                        }
                    }
                }
                Row {
                    TextButton(onClick = { refrescar++ }) { Text("Actualizar lista") }
                    TextButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) {
                        Text("Ajustes de Bluetooth")
                    }
                }
            }
        }
    }
}

@Composable
fun Selector(actual: Int, elegir: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Papás", "Técnico").forEachIndexed { i, nombre ->
            if (i == actual) {
                Button(onClick = { elegir(i) }, Modifier.weight(1f)) { Text(nombre) }
            } else {
                OutlinedButton(onClick = { elegir(i) }, Modifier.weight(1f)) { Text(nombre) }
            }
        }
    }
}

// ---------------- Pantalla de papas ----------------

private data class Estado(val color: Color, val titulo: String, val detalle: String)

@Composable
fun PanelPapas(vm: AndaderaViewModel) {
    val l = vm.lectura
    val conectado = vm.conexion == Conexion.CONECTADO

    val estado = when {
        !conectado -> Estado(Gris, "Sin conexión", "Conecta la app a la andadera")
        l == null && vm.lineasNoEntendidas > 0 ->
            Estado(Naranja, "Datos no reconocidos", "Llegan datos pero no tienen el formato esperado (ver pestaña Técnico)")
        l == null -> Estado(Gris, "Esperando datos...", "Conectado, pero la andadera aún no manda nada")
        l.emergencia -> Estado(Rojo, "¡EMERGENCIA!", "El niño presionó el botón de ayuda")
        l.caida -> Estado(Rojo, "¡CAÍDA!", "La andadera está inclinada o en el piso")
        l.distCm in 1 until Protocolo.DIST_AVISO -> Estado(Naranja, "Cuidado", "Hay un obstáculo a ${l.distCm} cm")
        else -> Estado(Verde, "Todo bien", "El niño está seguro")
    }

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = estado.color),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(estado.titulo, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(estado.detalle, color = Color.White, fontSize = 17.sp, textAlign = TextAlign.Center)
        }
    }

    if (vm.alarmaActiva) {
        if (vm.silenciado) {
            Text("Alarma silenciada en el celular. La andadera sigue avisando hasta que se resuelva.",
                fontSize = 14.sp, color = GrisTexto, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        } else {
            Button(
                onClick = { vm.atender() },
                Modifier.fillMaxWidth().height(60.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Rojo)
            ) { Text("Ya lo atendí (apagar alarma)", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
    }

    val sin = "---"
    Fila(
        { Dato("Temperatura", l?.let { String.format(Locale.getDefault(), "%.1f °C", it.tempC) } ?: sin, "Ambiente (LM35)") },
        { Dato("Andadera", l?.let { if (it.inclinado) "Inclinada" else "Derecha" } ?: sin,
            if (l?.inclinado == true) "Revisar postura" else "Postura") }
    )
    Fila(
        { Dato("Pulso promedio", l?.bpmProm?.let { if (it == 0) sin else "$it lpm" } ?: sin, "Último minuto") },
        { Dato("Pulso ahora", l?.let { if (it.bpm == 0) sin else "${it.bpm} lpm" } ?: sin,
            if (l != null && l.bpm == 0) "Sin dedo en el sensor" else "Con cada latido") }
    )
    Fila(
        { Dato("Obstáculo", l?.let { if (it.distCm == 0) "Libre" else "${it.distCm} cm" } ?: sin,
            when {
                l == null || l.distCm == 0 -> "Nada enfrente"
                l.distCm < Protocolo.DIST_PELIGRO -> "¡Muy cerca!"
                l.distCm < Protocolo.DIST_AVISO -> "Cerca"
                else -> "Despejado"
            }) },
        { Dato("Luz", l?.let { if (it.luzEncendida) "Encendida" else "Apagada" } ?: sin,
            if (l?.luzEncendida == true) "Está oscuro" else "Hay luz") }
    )
    Text("Última lectura: ${vm.horaUltima}", fontSize = 13.sp, color = GrisTexto,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

@Composable
fun Fila(izq: @Composable () -> Unit, der: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) { izq() }
        Box(Modifier.weight(1f)) { der() }
    }
}

@Composable
fun Dato(titulo: String, valor: String, detalle: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp)) {
            Text(titulo, fontSize = 13.sp, color = GrisTexto)
            Text(valor, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(detalle, fontSize = 12.sp, color = GrisTexto)
        }
    }
}

// ---------------- Pantalla tecnica ----------------

@Composable
fun PanelTecnico(vm: AndaderaViewModel) {
    val ctx = LocalContext.current

    Tarjeta("Último dato recibido") {
        Text(vm.crudos.firstOrNull() ?: "---", fontFamily = FontFamily.Monospace, fontSize = 14.sp)
        Text("Formato: temp*10, dist, bpm, inclinado, emergencia, caida, luz, bpm_prom",
            fontSize = 12.sp, color = GrisTexto)
        Text("Bytes recibidos: ${vm.bytesRecibidos}   Líneas no reconocidas: ${vm.lineasNoEntendidas}",
            fontSize = 12.sp, color = GrisTexto)
        if (vm.ultimaNoEntendida.isNotEmpty()) {
            Text("Última no reconocida: ${vm.ultimaNoEntendida}", fontFamily = FontFamily.Monospace,
                fontSize = 12.sp, color = Naranja)
        }
        vm.lectura?.let {
            Text("BPM instantáneo: ${it.bpm}   BPM promedio: ${it.bpmProm ?: "(código viejo)"}", fontSize = 14.sp)
        }
    }

    Tarjeta("Señal cruda del pulso (KY-039 + LM358)") {
        Button(onClick = { vm.alternarGrafica() }, Modifier.fillMaxWidth()) {
            Text(if (vm.graficando) "Detener gráfica" else "Iniciar gráfica")
        }
        val datos = vm.muestras.toList()
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .background(Color.Black, RoundedCornerShape(8.dp))
        ) {
            if (datos.size > 1) {
                val mn = datos.min()
                val mx = datos.max()
                val rango = maxOf(mx - mn, 10).toFloat()
                val dx = size.width / (AndaderaViewModel.MAX_MUESTRAS - 1)
                val trazo = Path()
                datos.forEachIndexed { i, v ->
                    val x = i * dx
                    val y = size.height - 8f - (v - mn) / rango * (size.height - 16f)
                    if (i == 0) trazo.moveTo(x, y) else trazo.lineTo(x, y)
                }
                drawPath(trazo, Color(0xFF00E676), style = Stroke(width = 4f))
            }
        }
        Text(
            if (datos.isEmpty()) "ADC de 0 a 1023, 50 muestras por segundo"
            else "ADC actual ${datos.last()}   min ${datos.min()}   max ${datos.max()}   (últimos 5 s)",
            fontSize = 12.sp, color = GrisTexto
        )
    }

    Tarjeta("Eventos") {
        if (vm.eventos.isEmpty()) Text("Sin eventos todavía", color = GrisTexto)
        vm.eventos.forEach { Text(it, fontSize = 14.sp) }
        OutlinedButton(onClick = {
            val enviar = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Registro de la andadera")
                putExtra(Intent.EXTRA_TEXT, vm.textoRegistro())
            }
            ctx.startActivity(Intent.createChooser(enviar, "Compartir registro"))
        }, Modifier.fillMaxWidth()) { Text("Compartir registro") }
    }

    Tarjeta("Últimos datos crudos") {
        if (vm.crudos.isEmpty()) Text("---", color = GrisTexto)
        vm.crudos.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
    }
}

@Composable
fun Tarjeta(titulo: String, contenido: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            contenido()
        }
    }
}
