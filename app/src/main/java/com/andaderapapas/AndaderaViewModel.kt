package com.andaderapapas

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

enum class Conexion { DESCONECTADO, CONECTANDO, CONECTADO }

/**
 * Guarda la conexion Bluetooth y el estado de la andadera.
 * Al ser un ViewModel, la conexion no se pierde si se gira el celular.
 */
class AndaderaViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        private val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        const val MAX_MUESTRAS = 250      // 5 s de senal a 50 muestras por segundo
        private const val MAX_EVENTOS = 50
        private const val MAX_CRUDOS = 20
    }

    // ---------- Estado que dibuja la pantalla ----------
    var conexion by mutableStateOf(Conexion.DESCONECTADO)
        private set
    var nombreDispositivo by mutableStateOf("")
        private set
    var lectura by mutableStateOf<Lectura?>(null)
        private set
    var horaUltima by mutableStateOf("---")
        private set
    var silenciado by mutableStateOf(false)
        private set
    var graficando by mutableStateOf(false)
        private set
    var aviso by mutableStateOf<String?>(null)
    var bytesRecibidos by mutableStateOf(0L)          // diagnostico: cuantos bytes han llegado
        private set
    var lineasNoEntendidas by mutableStateOf(0)       // diagnostico: lineas que no tienen el formato esperado
        private set
    var ultimaNoEntendida by mutableStateOf("")
        private set
    val muestras = mutableStateListOf<Int>()
    val eventos = mutableStateListOf<String>()
    val crudos = mutableStateListOf<String>()

    val alarmaActiva: Boolean
        get() = conexion == Conexion.CONECTADO && lectura?.let { it.emergencia || it.caida } == true

    // ---------- Bluetooth ----------
    private val adaptador: BluetoothAdapter? =
        (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private val principal = Handler(Looper.getMainLooper())
    private val envios = Executors.newSingleThreadExecutor()
    @Volatile private var socket: BluetoothSocket? = null
    private var emergAnt = false
    private var caidaAnt = false

    private val tono: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_ALARM, 100)
    } catch (e: RuntimeException) {
        null
    }

    private val latido = object : Runnable {           // 'H' cada 2 s
        override fun run() {
            if (conexion == Conexion.CONECTADO) {
                enviar('H')
                principal.postDelayed(this, 2000)
            }
        }
    }

    val hayBluetooth: Boolean get() = adaptador != null
    val bluetoothEncendido: Boolean get() = adaptador?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun dispositivosEmparejados(): List<BluetoothDevice> = try {
        adaptador?.bondedDevices?.toList().orEmpty()
            .sortedByDescending { (it.name ?: "").contains("HC", ignoreCase = true) }
    } catch (e: SecurityException) {
        emptyList()
    }

    @SuppressLint("MissingPermission")
    fun nombreDe(d: BluetoothDevice): String = try {
        d.name ?: d.address
    } catch (e: SecurityException) {
        d.address
    }

    @SuppressLint("MissingPermission")
    fun conectar(dispositivo: BluetoothDevice) {
        if (conexion != Conexion.DESCONECTADO) return
        conexion = Conexion.CONECTANDO
        nombreDispositivo = nombreDe(dispositivo)
        aviso = null
        Thread {
            val s = abrirSocket(dispositivo)
            principal.post {
                if (s == null) {
                    conexion = Conexion.DESCONECTADO
                    aviso = "No se pudo conectar con $nombreDispositivo. Revisa que la andadera esté encendida."
                } else {
                    socket = s
                    conexion = Conexion.CONECTADO
                    emergAnt = false; caidaAnt = false
                    bytesRecibidos = 0; lineasNoEntendidas = 0; ultimaNoEntendida = ""
                    evento("App conectada a $nombreDispositivo")
                    principal.post(latido)
                    if (graficando) enviar('L')
                }
            }
            if (s != null) leer(s)
        }.start()
    }

    @SuppressLint("MissingPermission")
    private fun abrirSocket(d: BluetoothDevice): BluetoothSocket? {
        try {
            val s = d.createRfcommSocketToServiceRecord(SPP)
            try {
                s.connect(); return s
            } catch (e: IOException) {
                try { s.close() } catch (e: IOException) { }
            }
            // Plan B que necesitan algunos celulares con el HC-06: canal 1 directo
            val m = d.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            val s2 = m.invoke(d, 1) as BluetoothSocket
            try {
                s2.connect(); return s2
            } catch (e: IOException) {
                try { s2.close() } catch (e: IOException) { }
            }
        } catch (e: Exception) {
            // permiso negado o metodo no disponible
        }
        return null
    }

    private fun leer(s: BluetoothSocket) {
        val buffer = ByteArray(256)
        val separador = Separador()
        try {
            val entrada = s.inputStream
            while (true) {
                val n = entrada.read(buffer)
                if (n < 0) break
                val lineas = separador.agregar(buffer, n)
                principal.post {
                    bytesRecibidos += n
                    lineas.forEach { procesar(it) }
                }
            }
        } catch (e: IOException) {
            // se cerro el socket o se perdio la conexion
        }
        principal.post { if (socket === s) cerrar("Se perdió la conexión") }
    }

    fun desconectar() {
        if (graficando) enviar('N')
        cerrar("Desconectado por el usuario")
    }

    private fun cerrar(motivo: String) {
        val s = socket
        socket = null
        principal.removeCallbacks(latido)
        envios.execute { try { s?.close() } catch (e: IOException) { } }
        if (conexion != Conexion.DESCONECTADO) evento(motivo)
        conexion = Conexion.DESCONECTADO
        lectura = null
    }

    private fun enviar(c: Char) {
        val s = socket ?: return
        envios.execute {
            try {
                s.outputStream.write(c.code); s.outputStream.flush()
            } catch (e: IOException) { }
        }
    }

    // ---------- Datos que llegan ----------
    private fun procesar(linea: String) {
        when (val m = Protocolo.interpretar(linea)) {
            is Mensaje.Muestra -> if (graficando) {
                muestras.add(m.adc)
                if (muestras.size > MAX_MUESTRAS) muestras.removeAt(0)
            }
            is Mensaje.Datos -> mostrar(m)
            null -> {
                lineasNoEntendidas++
                // se muestra con los caracteres raros visibles, para poder ver que manda el PIC
                ultimaNoEntendida = linea.take(60).map { if (it in ' '..'~') it else '·' }.joinToString("")
            }
        }
    }

    private fun mostrar(m: Mensaje.Datos) {
        val l = m.lectura
        lectura = l
        horaUltima = hora()
        crudos.add(0, "${horaUltima}  ${m.crudo}")
        if (crudos.size > MAX_CRUDOS) crudos.removeAt(crudos.size - 1)

        if (l.emergencia && !emergAnt) { evento("Botón de emergencia presionado"); silenciado = false }
        if (!l.emergencia && emergAnt) evento("Emergencia apagada")
        if (l.caida && !caidaAnt) { evento("Caída detectada"); silenciado = false }
        if (!l.caida && caidaAnt) evento("Andadera levantada")
        emergAnt = l.emergencia; caidaAnt = l.caida

        if (l.emergencia || l.caida) {
            if (!silenciado) {           // suena y vibra una vez por segundo
                tono?.startTone(ToneGenerator.TONE_CDMA_ABBR_ALERT, 600)
                vibrar(500)
            }
        } else {
            silenciado = false
        }
    }

    // ---------- Botones ----------
    fun atender() {
        silenciado = true
        tono?.stopTone()
        enviar('S')
        evento("Papás atendieron la alarma desde la app")
    }

    fun alternarGrafica() {
        if (graficando) {
            graficando = false
            enviar('N')
        } else if (conexion == Conexion.CONECTADO) {
            muestras.clear()
            graficando = true
            enviar('L')
        } else {
            aviso = "Primero conecta la andadera"
        }
    }

    fun textoRegistro(): String = buildString {
        appendLine("Andadera inteligente - registro (${fecha()})")
        appendLine()
        appendLine("Eventos:")
        eventos.forEach { appendLine(it) }
        appendLine()
        appendLine("Últimos datos (temp*10,dist,bpm,inclinado,emergencia,caida,luz,bpm_prom):")
        crudos.forEach { appendLine(it) }
    }

    // ---------- Utilidades ----------
    private fun evento(texto: String) {
        eventos.add(0, "${hora()}  $texto")
        if (eventos.size > MAX_EVENTOS) eventos.removeAt(eventos.size - 1)
    }

    private fun hora() = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    private fun fecha() = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())

    private fun vibrar(ms: Long) {
        val ctx = getApplication<Application>()
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (Build.VERSION.SDK_INT >= 26) {
            v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            v?.vibrate(ms)
        }
    }

    override fun onCleared() {
        principal.removeCallbacks(latido)
        try { socket?.close() } catch (e: IOException) { }
        socket = null
        tono?.release()
        envios.shutdown()
    }
}
