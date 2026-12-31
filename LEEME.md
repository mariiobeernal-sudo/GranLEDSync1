# GranLED Sync BLE 0.6 — proyecto Android experimental

Proyecto para Mario y su GranBoard Dash. Nueva aplicación independiente, no oficial de GRAN DARTS. El Bluetooth de las luces es independiente del Bluetooth que usa GranDarts para su diana. No se modifica la app original de las luces ni la diana.

**IMPORTANTE: este ZIP es código fuente, no un APK.** Esta revisión no se ha compilado con Android SDK en el entorno de creación. El hardware tampoco se ha probado. Se han ejecutado pruebas Java del detector, de los paquetes y de los colores; la sintaxis de los fuentes y los XML se ha comprobado. Hay que compilar el proyecto y hacer pruebas físicas antes de considerar que funciona. La anterior versión de GranLED puede conservarse: esta usa el identificador de instalación nuevo `es.kelele.granled.ble` para reducir conflictos por firma.

## Qué añade

- Bluetooth Low Energy (BLE) y WLED por Wi-Fi como alternativas.
- Búsqueda BLE de 10 segundos, listado con nombre y señal y selección explícita del controlador LED.
- Inspección GATT de servicios y características escribibles, con 12 perfiles **candidatos**: ELK-BLEDOM (dos formatos), Lotus Lantern, ELK-BLEDOB, LED BLE/MELK, MELK-Ox, BJ_LED, Triones/Magic Blue/Zengge clásico, DAYBETTER, KeepSmile KS03~ y dos formatos Govee RGB. Los perfiles no son una garantía de compatibilidad; los modelos cambian.
- Selección y prueba de tres colores del mismo perfil antes de poder guardar el controlador. El usuario tiene que confirmar que la tira real responde correctamente; un envío Bluetooth aceptado por Android no prueba el resultado físico.
- Guarda la dirección, el protocolo y los UUID confirmados, y reconecta con ese mismo dispositivo al abrir GranLED o durante la detección del juego. No envía nada a otros dispositivos, no escanea silenciosamente para emparejar otro controlador y no reenvía eventos perdidos.
- Copia de diagnóstico con servicios y características para identificar modelos no compatibles.
- Ocho tipos de jugadas: triple 20, diana, 180, cambio de turno, victoria, BUST, doble y otros triples. Los dobles y triples ambiguos no se adivinan cuando solo aparece una puntuación numérica.
- Ajustes originales de ambiente, color, brillo, velocidad, duración y las 40 animaciones WLED. En BLE RGB común se proporcionan transiciones globales simplificadas; no son 40 efectos nativos distintos ni efectos por píxel. Los presets y Alexa siguen siendo funciones WLED.

## Compilación automática desde un repositorio GitHub privado

El proyecto ya incluye `.github/workflows/build-apk.yml`. Sube el contenido de esta carpeta raíz (incluidos `.github`, `app`, `gradle` y `gradlew`) a la rama `main` de un repositorio **privado**. En Actions, la ejecución "Compilar beta Android" se iniciará con cada cambio en main o manualmente con Run workflow. Cuando esté verde, abre la ejecución y descarga el artefacto `GranLED-Sync-BLE-0.6-debug` (descomprime ese archivo y obtén `app-debug.apk`). No es necesario Android Studio. El APK se verifica con apksigner al final del proceso; si falla una etapa, revisa el registro y no instales un archivo incompleto.

Los controles no abarcan todos los dispositivos existentes. LEDnetWF/FF01 e iStrip+/AC5x se reconocen de forma diagnóstica, pero requieren identificar el modelo y dialecto antes de enviar comandos. XROCKER 7B, Tuya BLE/Mesh, Philips Hue, SwitchBot y dispositivos cifrados o no documentados requieren perfiles específicos; no se prueban a ciegas.

## Compilación (PC)

1. Abre esta carpeta `GranLEDSync` en Android Studio.
2. Instala el SDK Android 35, Build Tools 35.0.0 y utiliza JDK 17. El proyecto emplea Android Gradle Plugin 8.7.3 y el wrapper de Gradle 8.9.
3. Desde el menú Build genera el APK de depuración, o ejecuta `./gradlew :app:assembleDebug` (Windows: `gradlew.bat :app:assembleDebug`).
4. El APK debe aparecer en `app/build/outputs/apk/debug/app-debug.apk`. Verifica la firma del APK mediante apksigner del SDK antes de distribuirlo. No renombres este ZIP a APK.
5. Se puede instalar esa compilación de prueba desde una fuente que el usuario autorice, sin desactivar Play Protect. La compatibilidad con el Samsung y la firma/instalación se verificarán cuando haya APK. Si Android impide la instalación, comunica el texto exacto del error.

## Primer uso de Bluetooth

1. Enciende la tira LED y cierra su aplicación habitual. No hace falta desvincular GranBoard de GranDarts.
2. En GranLED, abre **Luces → Bluetooth → Buscar dispositivos**. Acepta el permiso de dispositivos cercanos. En Android 11 el permiso de ubicación es un requisito de Android para buscar BLE; la aplicación no usa GPS.
3. Apaga y enciende tu tira para comprobar cuál es su nombre. Selecciona solo el controlador de tus luces, nunca la diana, auriculares u otro dispositivo.
4. Si hay perfiles candidatos, elige uno y pulsa Rojo, Verde y Azul por separado, esperando a que termine el envío previo. Si responden físicamente con los colores correctos, pulsa **Sí, funcionan mis luces**. Si no, pulsa **Elegir siguiente candidato**. Se ordenan por el nombre anunciado y se filtran por los servicios GATT; ningún envío se realiza sin autorización del usuario. No confirmes uno que no funciona.
5. Cuando esté confirmado, prueba Ambiente / Apagar y luego las jugadas de la pestaña Efectos. El brillo BLE se aproxima escalando los colores RGB: la luminosidad real depende del controlador.
6. Si no aparece ningún perfil o ningún color responde, pulsa **Copiar diagnóstico Bluetooth** y envía el texto al desarrollador junto con el nombre de la app original o una foto del controlador. No insistas en escribir comandos a dispositivos desconocidos. Si el dispositivo es Bluetooth clásico, Wi-Fi cerrado, infrarrojo o requiere un protocolo propietario, esta beta no lo controla directamente.
7. Tras confirmar, la misma dirección queda guardada. Si desconectas las luces, GranLED vuelve a intentarlo cuando la app está activa o GranDarts está en uso y el servicio de detección funciona. Algunos controladores cambian su dirección; en ese caso tendrás que buscarlos y probarlos otra vez.

## Sincronización automática con GranDarts

1. En Android 14 o superior puedes activar **Automático** desde Inicio. Android requiere conceder expresamente el permiso de accesibilidad de GranLED. Solo se identifica y analiza la ventana de los paquetes oficiales de GranDarts/GranBoard cuando está visible.
2. En una partida local de X01 (por ejemplo 501), muestra los tres números de los lanzamientos. Pulsa **Preparar referencia (solo calibración)** y vuelve al juego. Después vuelve a GranLED.
3. En **Calibrar zonas**, marca los tres números de cada lanzamiento. Añade avisos de victoria o BUST solo si la ventana los presenta en una posición constante. Si solo existe marcador restante, calibra el alternativo, que distingue menos eventos.
4. Mantén activado **Solo lectura** y prueba varias tiradas antes de activar las luces reales. Examina la lectura OCR. Cuando reconozca correctamente las tiradas, conecta las luces y desactiva Solo lectura.
5. GranLED detectará la ventana del juego cuando la abras, sin tener que pulsar captura cada vez. Si el modo automático no funciona en tu teléfono, usa **Captura manual (alternativa)** con consentimiento del sistema. Android puede imponer límites a la captura de ventanas o a servicios en segundo plano.
6. Para parar, pulsa Pausar o revoca el permiso de accesibilidad desde Ajustes.

No existe una integración oficial directa con los datos internos de la GranBoard. El reconocimiento por OCR requiere una calibración inicial y puede perder los avisos breves, confundir puntuaciones o no funcionar si la pantalla no permite capturas. No se ha validado Cricket ni juegos distintos de X01. Los servicios no inyectan gestos ni eluden restricciones del sistema. Los cuadros de referencia se procesan en memoria; las imágenes no se envían a ningún servidor ni se guardan en disco por GranLED. ML Kit puede enviar datos de diagnóstico según su política. La aplicación no controla una cuenta de Amazon.

## Fuentes de protocolo

Implementación original, basada en especificaciones públicas de varios mandos BLE RGB:
- https://github.com/muntahics/ELK-BLEDOM (ELK y BJ_LED).
- https://github.com/arduino12/ble_rgb_led_strip_controller (familia 7E y RGB).
- https://github.com/dave-code-ruiz/elkbledom/blob/main/sniffing_ble_device.md (variantes LED BLE).
- https://www.home-assistant.io/integrations/led_ble (familias y nombres comerciales).
- https://github-wiki-see.page/m/akashcraft/LED-Controller/wiki/6-%E2%80%90-Custom-Operation-Codes-%F0%9F%92%BB (formato 56/RGB).
- https://developer.android.com/develop/connectivity/bluetooth/bt-permissions (permisos BLE de Android).
- https://github.com/Rxflex/LotusLantern/blob/main/docs/PROTOCOL.md (Lotus Lantern).
- https://blog.wirelab.pl/en/cheap-led-strip-undocumented-protocol (ELK clásico, MELK y MELK-Ox).
- https://github.com/madhead/saberlight/blob/master/protocols/Triones/protocol.md (Triones, FFD5/FFD9).
- https://github.com/grimsteel/daybetter-led-strip (Daybetter, CRC16).
- https://hackmd.io/N3OhS-0FRNa22KIGbcceHA (KeepSmile AFD0/AFD1).
- https://github.com/damient/govee-toolkit/blob/main/docs/protocol/ble.md (Govee, submodos y XOR).
- https://github.com/8none1/lednetwf_ble (familia LEDnetWF, diagnóstico pendiente).


## Pruebas Java independientes

Desde la carpeta del proyecto, con un JDK instalado:

```sh
mkdir -p test-classes
javac -d test-classes app/src/main/java/es/kelele/granled/Detector.java app/src/main/java/es/kelele/granled/BleProfiles.java app/src/main/java/es/kelele/granled/BleEffects.java tests/DetectorTest.java tests/BleProtocolTest.java
java -cp test-classes es.kelele.granled.DetectorTest
java -cp test-classes es.kelele.granled.BleProtocolTest
```

Estas pruebas no son una validación de la conexión real ni de una compilación completa de Android.
