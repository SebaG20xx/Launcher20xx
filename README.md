# launcher20xx

Launcher en modo kiosco para TV boxes con Android TV. Reemplaza la pantalla de inicio del fabricante y no deja volver a ella: si el sistema o un botón del control abre el launcher de fábrica, launcher20xx lo tapa y vuelve a su propio inicio.

Es un fork de [CleanYourTV](https://github.com/Gathin23/cleanyourtv), de Gathin. launcher20xx es un proyecto independiente y no oficial: no lo hace ni lo revisa el equipo de CleanYourTV, y los problemas de este fork no van a su repositorio.

## Descarga

El APK firmado está en [Releases](https://github.com/SebaG20xx/launcher20xx/releases). Se instala como su propia app (`com.sebag20xx.launcher20xx`), así que puede convivir con el launcher original de CleanYourTV.

Huella SHA-256 del certificado con que se firman los releases:

```
1B:78:60:98:66:B4:B3:08:70:C6:64:2C:9D:EB:21:BF:DD:C8:36:AC:2C:A2:1B:C8:FF:28:B5:FB:AD:AD:BF:62
```

Los APK anteriores al primer release estaban firmados con una llave de desarrollo. Si tienes uno de esos instalado, desinstálalo antes de instalar el release.

## Qué cambia respecto del original

Todo el launcher de CleanYourTV sigue ahí. Lo que agrega este fork:

- **Vigilante del inicio (`kiosk_guard`).** Un servicio en primer plano revisa cada 350 ms qué app está al frente, usando el acceso a datos de uso. Si es un launcher de fábrica, pone una cortina negra encima ("Volviendo al inicio, espere...") y abre launcher20xx. Después de cada detección revisa cada 150 ms durante 30 segundos.
- **El vigilante se levanta solo.** Un segundo servicio, en otro proceso, lo reinicia si deja de responder. Una alarma lo revisa cada 90 segundos y al encender el equipo, y si el servicio se cae por un error, deja programado su reinicio.
- **Redirección de cualquier inicio.** `stock_home_redirect` acepta varios paquetes separados por coma, o `*` para todos los launchers instalados menos este. Sirve en boxes sin ADB, donde el launcher de fábrica no se puede desactivar.
- **Botones del control bloqueados.** Recientes, TV, Guía, DVR y Ajustes no hacen nada. Home siempre abre launcher20xx, aunque se mantenga presionado.
- **Biblioteca de apps activada,** con su botón en la barra superior, para agregar y quitar apps del inicio sin tocar la configuración.
- **Panel de permisos.** Al abrir el launcher se muestra qué permisos faltan y lleva a la pantalla de ajustes de cada uno. Si el TV no tiene alguna de esas pantallas, lo indica y sigue con las demás. Al cerrarlo no vuelve a aparecer hasta que cambie algún permiso.
- **Servicio de accesibilidad declarado como el del launcher Guardian.** Algunos boxes solo listan en Ajustes los servicios de accesibilidad declarados de esa forma.

## Instalación

1. Instala el APK, desde un pendrive con un explorador de archivos o por ADB:

   ```
   adb install launcher20xx-3.5-20xx.1.apk
   ```

2. Abre launcher20xx y, cuando Android pregunte, elígelo como pantalla de inicio predeterminada.
3. En el panel de permisos, concede los tres:
   - **Acceso a datos de uso:** con este el vigilante sabe qué app está al frente.
   - **Mostrar sobre otras apps:** para la cortina que tapa el launcher de fábrica.
   - **Servicio de accesibilidad de launcher20xx:** toma el botón Home y bloquea los demás botones del control.

   El vigilante funciona con los dos primeros aunque el box esconda los servicios de accesibilidad.

4. Si tienes ADB, puedes además desactivar el launcher de fábrica. El [README original](README.original.md#doing-it-by-hand) explica cómo hacerlo y cómo revertirlo.

## Cómo salir del modo kiosco

Con los botones bloqueados no hay forma de llegar a Ajustes desde el control. Para sacar el launcher usa ADB:

```
adb uninstall com.sebag20xx.launcher20xx
```

Si desactivaste el launcher de fábrica, vuelve a activarlo con los pasos de restauración del [README original](README.original.md#restoring-your-tv).

## Configuración

El modo kiosco se ajusta antes de compilar:

| Archivo | Qué controla |
|---|---|
| `launcher/app/src/main/res/values/kiosk.xml` | `kiosk_guard` prende o apaga todo el vigilante. También están los textos de la cortina y de la notificación. |
| `launcher/app/src/main/res/values/config.xml` | `stock_home_redirect`, `app_keys` (botones bloqueados), `home_long_press_home`, `app_library` y el resto de las opciones del launcher original. |
| `launcher/gradle.properties` | `launcherApplicationId`, el nombre de paquete con que se instala. |

La documentación del launcher original sigue en [`docs/`](docs/launcher.md) y vale para todo lo que este fork no cambió.

## Compilar

Hace falta un JDK entre 17 y 21 (Gradle no corre con JDK 25) y el SDK de Android.

```
cd launcher
./gradlew assembleRelease
```

El APK queda en `launcher/app/build/outputs/apk/release/app-release.apk`.

Para firmar con tu propia llave, agrega a `~/.gradle/gradle.properties` la ruta a un archivo con los datos del keystore:

```
launcher20xxSigning=C:/ruta/a/keystore.properties
```

Ese archivo lleva `storeFile`, `storePassword`, `keyAlias` y `keyPassword`. Sin él, el release se firma con la llave debug, igual que en el original. Ni la llave ni sus contraseñas van en el repositorio.

## Licencia

MIT, la misma del proyecto original. El copyright de CleanYourTV es de Gathin, y los cambios de este fork son de SebaG20xx. Ver [LICENSE](LICENSE).

La fuente Outfit usa la SIL Open Font License 1.1 ([`launcher/FONT-LICENSE-OFL.txt`](launcher/FONT-LICENSE-OFL.txt)). Las imágenes de Halloween vienen de Fluent Emoji de Microsoft, con licencia MIT ([`launcher/ICONS-LICENSE-FLUENT-EMOJI.txt`](launcher/ICONS-LICENSE-FLUENT-EMOJI.txt)).

CleanYourTV es un nombre del proyecto original. Este fork lo menciona solo para decir de dónde viene.
