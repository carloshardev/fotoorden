# FotoOrden (Android · Kotlin + Jetpack Compose)

App 100% local y privada para analizar todas las fotos de tu móvil Android y clasificarlas automáticamente en:

- **Personas (misma cara):** detección y alineación facial con **Google ML Kit**, extracción de vector facial (*embedding*) con motor híbrido (**TensorFlow Lite** + descriptor facial local integrado) y agrupación por similitud coseno. Permite **nombrar personas**, **fusionar grupos** y ajustar la sensibilidad.
- **Fechas:** organización por **Año / Mes** leyendo `MediaStore.DATE_TAKEN` con respaldo EXIF (`TAG_DATETIME_ORIGINAL`).
- **Mascotas y animales:** detección automática de perros, gatos, aves y otros animales con **ML Kit Image Labeling** para proteger esas fotos fuera de la bandeja de limpieza.
- **Revisa y borra (sin personas ni animales):** detecta fotos sin caras ni animales y las subdivide en **Capturas de pantalla**, **Documentos/tickets**, **Borrosas** (varianza Laplaciana) y **Otras**, con:
  - **Modo Swipe rápido** (deslizar ← borrar / → conservar + deshacer).
  - **Modo Cuadrícula** con selección múltiple y selección en bloque.
  - **Papelera segura de Android** (`MediaStore.createTrashRequest`, recuperable 30 días).

## Carpetas físicas vs álbumes virtuales

Al pulsar **Mover a carpeta física** en una persona, un mes o en la bandeja de revisión:
1. En **Android 11+ (API 30+)** la app solicita **una sola confirmación nativa del sistema** (`MediaStore.createWriteRequest`) y mueve las fotos físicamente modificando `RELATIVE_PATH` hacia:
   - `Pictures/FotoOrden/Personas/<Nombre>/`
   - `Pictures/FotoOrden/Fechas/<YYYY-MM>/`
   - `Pictures/FotoOrden/Revisar_y_Borrar/`
2. Si rechazas el permiso o el sistema restringe el movimiento físico (por ejemplo en Android 10), la app mantiene automáticamente los **álbumes virtuales** sin perder ningún dato.

## Motor facial incluido (`mobilefacenet.tflite`)

La app incluye de serie el modelo **`app/src/main/assets/mobilefacenet.tflite`** (entrada `[1, 112, 112, 3]` float32 → vector facial de **192 dimensiones**), ejecutado 100% en local mediante TensorFlow Lite con umbral recomendado del 64% (ajustable en la pestaña **Ajustes**).

## Compilación y tests

```bash
./gradlew testDebugUnitTest assembleDebug
```

Los APKs generados (con split para móviles modernos `arm64-v8a`):
- Móviles Android modernos: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`
- Universal (incluye emuladores x86_64): `app/build/outputs/apk/debug/app-universal-debug.apk`
