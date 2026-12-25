# Telly

Launcher libre y de código abierto para **Android TV / Google TV**. Pantalla de inicio limpia, sin anuncios ni recomendaciones: solo tus apps.

**Estado:** en desarrollo (v0.2.1). Probado en una Hisense 43A7K con Google TV (Android 11); puede tener errores en otros modelos.

![Pantalla de inicio de Telly](docs/capturas/inicio.png)

## Funciones

- **Favoritos** en una fila arriba, reordenables (mover izquierda/derecha).
- **Todas las apps** en cuadrícula, con el banner de TV de cada app (o icono + nombre si no tiene).
- **Opciones por app:** mantén pulsado OK o pulsa *Menú* para abrir, favorito, renombrar, ocultar, información, desinstalar.
- **Apps ocultas** que se pueden volver a mostrar desde los ajustes de Telly.
- **Fondos de pantalla** gratis: degradados incluidos o tu propia imagen.
- **Fondos de mirada:** un rostro cuyos ojos siguen a la app seleccionada. Con tu propia imagen también puede llover, y las apps se van en un remolino hacia un ojo al abrirlas. [Cómo preparar la tuya](herramientas/mirada/README.md).
- Reloj y fecha, accesos directos a **Wi‑Fi** y **Ajustes**.
- Detecta al momento apps instaladas o desinstaladas.
- Interfaz en español e inglés.

Requiere Android 8.0 (API 26) o superior.

| Opciones por app | Ajustes de Telly |
|---|---|
| ![Menú de opciones de una app](docs/capturas/opciones.png) | ![Ajustes de Telly](docs/capturas/ajustes.png) |

## Privacidad

Telly no recopila datos y no tiene permiso de internet, así que no puede enviar información a ningún lado. Tus favoritos, nombres y apps ocultas se guardan solo en la TV.

El único permiso que pide es abrir la ventana del sistema para desinstalar apps, y Android siempre te pide confirmación antes de borrar algo.

Lo que Telly no cambia:

- Las apps que abres desde Telly (Netflix, YouTube, etc.) siguen funcionando igual y recopilan lo que indiquen sus propias políticas de privacidad.
- La Play Store y los servicios de Google siguen activos, así que tus apps se actualizan normalmente y Google recibe la información habitual de cualquier dispositivo Android.
- La telemetría del fabricante de tu TV sigue activa. Para desactivarla puedes usar una herramienta como [CleanYourTV](https://github.com/Gathin23/cleanyourtv). Si lo haces, no desactives la Play Store ni los servicios de Google Play, o tus apps dejarán de actualizarse.

## Instalación

Descarga el APK de [Releases](../../releases) (o compílalo, ver abajo) e instálalo por adb:

```sh
adb connect <IP-de-la-TV>:5555
adb install telly.apk
```

### Hacer de Telly la pantalla de inicio

En muchas TV basta con pulsar *Inicio* y elegir Telly, o ir a **Ajustes de Telly → Usar como launcher predeterminado**.

**Google TV** no deja cambiar el launcher desde los ajustes. La forma más fiable es desactivar el launcher de Google para el usuario actual (reversible, no borra nada):

```sh
adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith
```

Para volver atrás:

```sh
adb shell pm enable com.google.android.apps.tv.launcherx
adb shell pm enable com.google.android.tungsten.setupwraith
```

> **Advertencia:** hazlo bajo tu responsabilidad. Con el launcher de Google desactivado algunas funciones del sistema (recomendaciones, perfiles) no estarán disponibles.

### Fondo de pantalla propio

**Ajustes de Telly → Elegir imagen…** si tu TV tiene selector de archivos. Si no, cópiala por adb:

```sh
adb push foto.jpg /sdcard/Android/data/dev.telly.launcher/files/wallpaper.jpg
```

y elige **Imagen personalizada** en los ajustes de Telly.

### Fondo con ojos que siguen a las apps

**Ajustes de Telly → Mirada** funciona sin preparar nada. Para usar tu propio dibujo, con lluvia y remolino, sigue la [guía](herramientas/mirada/README.md).

## Compilar

Necesitas JDK 17 y el Android SDK (plataforma 35, build-tools 35.0.0).

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug         # instala en la TV conectada por adb
```

La versión *debug* se instala aparte (`dev.telly.launcher.debug`), sin reemplazar la publicada.

Hecho con Kotlin, Jetpack Compose y [Compose for TV](https://developer.android.com/jetpack/androidx/releases/tv).

## Licencia

[MIT](LICENSE)
