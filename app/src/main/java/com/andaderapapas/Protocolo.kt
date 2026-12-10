package com.andaderapapas

/**
 * Protocolo con el PIC16F887 (HC-06, 9600 baudios).
 *
 * PIC -> app, cada 1 s:   temp*10,dist,bpm,inclinado,emergencia,caida,luz,bpm_prom\n
 * PIC -> app, modo log:   P<adc 0-1023>\n  cada 20 ms (senal cruda del pulso)
 * app -> PIC:             'H' cada 2 s (app conectada, LED azul)
 *                         'S' apagar emergencia
 *                         'L' / 'N' iniciar / detener la senal cruda del pulso
 */
data class Lectura(
    val temp10: Int,          // temperatura en decimas de grado
    val distCm: Int,          // 0 = sin obstaculo / sin lectura
    val bpm: Int,             // pulso al momento, 0 = sin dedo
    val inclinado: Boolean,
    val emergencia: Boolean,
    val caida: Boolean,
    val luzEncendida: Boolean,
    val bpmProm: Int?         // promedio del ultimo minuto (null si el PIC trae el codigo viejo de 7 datos)
) {
    val tempC: Double get() = temp10 / 10.0
}

sealed class Mensaje {
    data class Datos(val lectura: Lectura, val crudo: String) : Mensaje()
    data class Muestra(val adc: Int) : Mensaje()
}

object Protocolo {
    const val DIST_AVISO = 30     // igual que en el PIC
    const val DIST_PELIGRO = 15

    /** Convierte una linea recibida en un mensaje; regresa null si la linea viene incompleta o con basura. */
    fun interpretar(linea: String): Mensaje? {
        val l = linea.trim()
        if (l.isEmpty()) return null
        if (l[0] == 'P') {
            val v = l.substring(1).toIntOrNull() ?: return null
            return if (v in 0..1023) Mensaje.Muestra(v) else null
        }
        val p = l.split(',')
            .dropLastWhile { it.isBlank() }               // tolera una coma al final de la linea
            .map { it.trim().toIntOrNull() ?: return null }
        if (p.size < 7 || p.size > 8) return null
        return Mensaje.Datos(
            Lectura(
                temp10 = p[0], distCm = p[1], bpm = p[2],
                inclinado = p[3] == 1, emergencia = p[4] == 1, caida = p[5] == 1,
                luzEncendida = p[6] == 1, bpmProm = p.getOrNull(7)
            ),
            l
        )
    }
}

/** Junta los bytes que llegan por Bluetooth y los corta en lineas completas. */
class Separador(private val maximo: Int = 200) {
    private val sb = StringBuilder()

    fun agregar(bytes: ByteArray, n: Int): List<String> {
        val lineas = ArrayList<String>()
        for (i in 0 until n) {
            val c = (bytes[i].toInt() and 0xFF).toChar()
            when {
                // \n o \r terminan la linea (sirve con "\n", "\r\n" o solo "\r")
                c == '\n' || c == '\r' -> if (sb.isNotEmpty()) { lineas.add(sb.toString()); sb.setLength(0) }
                c < ' ' -> Unit                                  // ignora otros caracteres de control, como \0
                else -> {
                    sb.append(c)
                    if (sb.length > maximo) sb.setLength(0)   // basura sin fin de linea
                }
            }
        }
        return lineas
    }
}
