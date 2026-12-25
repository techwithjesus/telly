# Fondo «Mirada» con tu propia imagen

Convierte un dibujo en un fondo cuyos ojos siguen a la app seleccionada. Puede llevar lluvia y un remolino que mete las apps en un ojo al abrirlas.

Necesitas Python 3 y una imagen horizontal (ideal: 1920x1080 o más) donde los dos ojos se vean bien y estén en la mitad de arriba, porque las apps van abajo.

```sh
pip install pillow numpy
python preparar.py mi-config.json salida
```

1. Copia `ejemplo.json` como `mi-config.json`. Sus coordenadas son inventadas: cámbialas por las de tu imagen.
2. Abre la imagen en un editor que muestre la posición del cursor en píxeles (GIMP, Photopea, Paint) y anota los puntos de cada ojo.
3. Ejecuta el comando y revisa `salida/vista-previa.png`: los ojos mirando a la izquierda, al centro y a la derecha.
4. Ajusta y repite hasta que se vea natural.
5. Copia las capas a la TV:

```sh
adb shell mkdir -p /sdcard/Android/data/dev.telly.launcher/files/gaze
adb push salida/. /sdcard/Android/data/dev.telly.launcher/files/gaze/
```

6. En la TV: **Telly → Fondo de pantalla → Mirada (tu imagen)**. Si no aparece, sal a otra app y vuelve.

## Opciones

Todas las coordenadas y distancias van en píxeles de la imagen original.

| Campo | Qué es |
|---|---|
| `image` | Tu imagen, junto al archivo de configuración |
| `top` | Cuánto recortar por arriba si la imagen no es 16:9 |
| `rain` | `true` para que llueva |
| `glow` | Color del brillo tenue de los ojos; quítalo para no usarlo |
| `swirl` | `"apps"`: el remolino se lleva solo las apps. Sin este campo, se lleva toda la pantalla |
| `swirlEye` | Ojo que se traga las apps: `0` o `1`, en el orden de `eyes`. Quítalo para abrir sin animación |

Cada ojo de `eyes`:

| Campo | Qué es |
|---|---|
| `opening` | Contorno de la abertura del ojo, punto por punto |
| `hair` | Opcional: contornos de los mechones que pasan por delante |
| `center` | Centro del iris cuando mira al frente |
| `radius` | Radio del iris |
| `color` | Color del iris |
| `iris` | Opcional: tu propio iris en PNG transparente. La imagen debe medir 3 radios de alto, para dejar espacio al halo |
| `right`, `left` | Opcional: recorrido `[x, y]` al mirar a cada lado (en `left` también en positivo) |
| `down` | Opcional: recorrido hacia abajo |

Usa imágenes propias o con permiso. Si usas la de un personaje con derechos de autor, que sea solo para tu TV: no la publiques ni la incluyas en este repositorio.
