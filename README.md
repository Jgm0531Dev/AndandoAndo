# AndaderaPapas

App Android para monitorear una **andadera inteligente** desde el celular mediante Bluetooth (módulo HC-06 / Bluetooth SPP).

La app se conecta al módulo Bluetooth de la andadera y muestra en tiempo real el estado del niño: emergencias, caídas, obstáculos, temperatura, pulso y luz. Está pensada para dos públicos: los papás (pantalla simple de estado) y el técnico (datos crudos, gráfica de la señal de pulso y registro de eventos).

## Funciones

- **Conexión Bluetooth** a dispositivos emparejados (con intento alternativo por el canal RFCOMM 1, común en el HC-06).
- **Panel "Papás"** con semáforo de estado:
  - Emergencia (botón de ayuda presionado)
  - Caída / andadera inclinada
  - Obstáculo cercano (sensor ultrasónico)
  - Temperatura, pulso instantáneo y promedio, e iluminación
- **Alarma** con sonido y vibración, con botón para "Ya lo atendí" desde el celular.
- **Panel "Técnico"**:
  - Último dato recibido y formato del protocolo
  - Gráfica en vivo de la señal cruda del pulso (KY-039 + LM358), 50 muestras por segundo
  - Registro de eventos y datos crudos
  - Compartir el registro como texto
- La pantalla permanece encendida mientras se vigila.

## Protocolo de datos

El Arduino de la andadera envía líneas de texto separadas por saltos de línea con el formato:

```
temp*10,dist,bpm,inclinado,emergencia,caida,luz,bpm_prom
```

La app envía comandos de un solo carácter:

| Comando | Significado |
| ------- | ----------- |
| `H` | Latido (cada 2 s) |
| `L` | Iniciar envío de muestras para la gráfica |
| `N` | Detener envío de muestras |
| `S` | Alarma atendida desde la app |

## Requisitos

- Android Studio (versión reciente)
- JDK compatible con el Android Gradle Plugin del proyecto
- Android 8.0 (API 26) o superior
- Permiso de Bluetooth / dispositivos cercanos
- El módulo HC-06 debe estar emparejado en los ajustes de Bluetooth del celular (PIN `1234` o `0000`)

## Compilar

1. Clona el repositorio y ábrelo en Android Studio.
2. Crea el archivo `local.properties` en la raíz con la ruta de tu SDK de Android:

   ```properties
   sdk.dir=C\:\\Users\\TU_USUARIO\\AppData\\Local\\Android\\Sdk
   ```

   Android Studio también lo genera automáticamente al abrir el proyecto.

3. Compila e instala:

   ```bash
   ./gradlew assembleDebug
   ```

## Estructura

```
app/src/main/java/com/andadera/papas/
├── MainActivity.kt         # Interfaz Jetpack Compose (paneles Papás y Técnico)
├── AndaderaViewModel.kt    # Conexión Bluetooth, estado y alarmas
└── Protocolo.kt            # Interpretación de los mensajes de la andadera
```

## Notas

- `local.properties` no se sube al repositorio (contiene rutas locales).
- Los directorios de build (`.gradle/`, `build/`, `.kotlin/`) están ignorados.
