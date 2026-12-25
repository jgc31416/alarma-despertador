# Despertador ⏰

[English](README.md) | **Español**

Aplicación de despertador nativa para Android, fiable y de código abierto, desarrollada con Kotlin moderno, Jetpack Compose, Material 3 y AndroidX Media3.

## Funciones

- **Hasta 5 alarmas configurables**: crea y gestiona hasta 5 alarmas, cada una con su nombre y los días de la semana en que se repite.
- **Tus propias pistas MP3**: elige archivos MP3 locales mediante el Storage Access Framework de Android. Las pistas se copian de forma segura al almacenamiento interno privado de la aplicación (`context.filesDir`) para garantizar que siempre se puedan reproducir.
- **Vibración opcional**: activa o desactiva la vibración en cada alarma.
- **Pantalla completa y activación desde la pantalla de bloqueo**: al sonar, la alarma ocupa de inmediato toda la pantalla, incluso con el dispositivo bloqueado, con controles bien visibles para descartarla o posponerla.
- **Reproducción de audio a prueba de fallos**: reproduce el sonido en bucle por el canal de alarma del dispositivo (`USAGE_ALARM`) con AndroidX Media3 ExoPlayer, de modo que suena aunque estén activados el modo No molestar o el interruptor de silencio.
- **Resistente a reinicios y cambios de zona horaria**: restaura automáticamente las alarmas programadas al reiniciar el dispositivo y se adapta a los cambios de zona horaria del sistema.

## Tecnologías

- **Lenguaje**: Kotlin 2.0+
- **Interfaz de usuario**: Jetpack Compose + Material Design 3
- **Base de datos**: biblioteca de persistencia Room
- **Motor de audio**: AndroidX Media3 ExoPlayer
- **Programación de alarmas**: `AlarmManager.setAlarmClock()` + servicio en primer plano (`systemExempted`)
- **Compatibilidad**: de Android 8.0 (API 26) a Android 16 (API 36)

## Arquitectura

Consulta la documentación en `docs/` y los documentos de planificación de Wayfinder en `.scratch/despertador/` (en inglés):
- [Especificación técnica](docs/spec.md)
- [Publicación en Google Play](docs/release.md)
- [Glosario del dominio](CONTEXT.md)
- [Mapa de Wayfinder](.scratch/despertador/map.md)
- [Investigación sobre servicios en primer plano y alarmas](docs/research/android-alarm-fgs.md)
- [Investigación sobre selección, validación y almacenamiento en caché del audio](docs/research/audio-playback-caching.md)

## Licencia

Este programa es software libre: puedes redistribuirlo y/o modificarlo según los términos de la **Licencia Pública General de GNU publicada por la Free Software Foundation, versión 3 (GPLv3)**.

Consulta el texto completo de la licencia en [LICENSE](LICENSE) (en inglés).
