# Synk Ventas — app de ventas para Android

App propia para llevar inventario y registrar ventas. Sin anuncios, sin cobros, sin internet, sin facturas.
Paquete: `com.ventas.synkapp` · Funciona en Android 11 o superior.

## Qué hace

- **Inventario:** productos con nombre, precio, stock, descripción, foto (cámara o galería) y código de barras (se puede escanear al crear el producto). Buscador por nombre o código.
- **Vender:** la cámara detecta el código de barras automáticamente y agrega el producto a la venta. Eliges **Efectivo** o **Transferencia** y confirmas: el stock se descuenta solo.
- **Ventas:** historial por Hoy / 7 días / 30 días / Todo, con total en efectivo y total en transferencia. Si te equivocas, puedes **anular** una venta y los productos vuelven al inventario.
- Todo se guarda en el teléfono. Los precios son en pesos, sin decimales.

## Cómo crear el APK (la forma fácil)

1. Instala **Android Studio** desde developer.android.com/studio (gratis).
2. Descomprime este proyecto, en Android Studio elige **Open** y abre la carpeta `SynkApp`.
3. Espera a que termine la sincronización (la primera vez descarga cosas de internet y puede tardar varios minutos). Si pide instalar el SDK de Android, acepta.
4. Menú **Build > Select Build Variant** y deja `release`.
5. Menú **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
6. Al terminar, pulsa **locate** en el aviso. El archivo es `app/build/outputs/apk/release/app-release.apk` y ya sale firmado con tu clave propia.
7. Pásalo al teléfono (cable, Drive, WhatsApp a ti mismo) y ábrelo. Android pedirá permitir "instalar apps de esta fuente".

Si al instalar aparece un aviso de Play Protect, es normal en apps que no vienen de Play Store: elige "Instalar de todos modos".

## Tu clave de firma (MUY IMPORTANTE)

- Está en `keystore/synkapp-release.jks`, y sus datos en `keystore.properties`.
- **Haz una copia de ambos en un lugar seguro** (Drive personal, pendrive). Si los pierdes, no podrás instalar actualizaciones encima de la app: tendrías que desinstalarla y perderías los datos.
- No compartas esos archivos con nadie.

## Importante sobre tus datos

Los datos viven solo en el teléfono. Si desinstalas la app o pierdes el teléfono, se pierden. La app permite el respaldo automático de Android, pero no es una garantía.

## Notas técnicas

- Kotlin, Jetpack Compose, Room, CameraX y ML Kit (el lector de códigos viene incluido, no necesita internet).
- `minSdk 30` (Android 11), `targetSdk 35`.
- Este proyecto se escribió sin poder compilarlo en el entorno donde se creó. Si Android Studio muestra algún error al compilar, copia el mensaje completo y se corrige.
