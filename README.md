# PedIA Móvil

App Android que trabaja como **esclava de PedIA** (el TPV de escritorio, que es el master) dentro
de la misma wifi. No usa internet para hablar con PedIA: llama directamente a la API que PedIA ya
abre en la red local (`http://<IP del ordenador>:4000`). Solo sale a internet para buscar
actualizaciones en GitHub.

Kotlin + Jetpack Compose. Android 8.0 o superior.

## Modos

**Kiosko** (autoservicio, tipo McDonald's / Burger King)
- Bienvenida → «Para tomar aquí» / «Para llevar» → carta con fotos por categorías → ficha del
  producto con opciones («sin queso»…) y cantidad → resumen → confirmar.
- El pedido entra en PedIA como pedido *para recoger*, con la nota `KIOSKO · Para llevar` o
  `KIOSKO · Para tomar aquí`, y PedIA lo imprime en cocina como cualquier otro.
- Pantalla final con el número de pedido en grande e impresión del ticket del cliente en una
  impresora térmica de red (ESC/POS, puerto 9100, 58 u 80 mm).
- Si nadie toca la pantalla durante un rato pregunta «¿Sigues ahí?» y vuelve al inicio.
- Las ofertas activas de PedIA son la primera familia, «Ofertas».
- Salvapantallas (Ajustes > Modo kiosko > «Salvapantallas», desactivado por defecto): con la
  bienvenida sin tocar, pasan a pantalla completa las imágenes y ofertas que manda PedIA
  (campo `salvapantallas` de `GET /api/canales/kiosco/carta`). Al tocar vuelve al inicio.
- Pantalla completa (sin barras de Android). Opcionalmente fijada (Ajustes > Modo kiosko >
  «Fijar la pantalla», desactivado por defecto) para que los clientes no puedan salir de la app.
- Menú del encargado (ajustes, salir del kiosko): **engranaje arriba a la izquierda** de la
  bienvenida + PIN.

**Camarero**
- Al abrir la app, **«¿Quién eres?»**: se elige el nombre de la lista de camareros de PedIA (*Ajustes > Personal*).
  Se recuerda hasta que se cierre la app o se cambie desde ella (tocando el nombre arriba o en el menú ⋮),
  también si se cambia de modo y se vuelve. Sin lista en PedIA, se usa el nombre fijo de Ajustes.
- Cada comanda nueva lleva el camarero (PedIA lo pone en el ticket) y su inicial y color salen en la mesa.
  El filtro **«Mis mesas»** oculta las de otros. Cualquiera puede tocar la comanda de otro: **«Coger esta
  comanda»** o **«Pasar a otro camarero»** en el menú de la mesa.
- Cuadrícula de mesas (el número de mesas sale de *Ajustes > Datos del local* de PedIA) que se
  refresca sola cada 4 s: libre, ocupada (importe, productos, minutos) o lista (verde).
- Al tocar una mesa: la carta como en «Nuevo pedido» de PedIA: **familias → subfamilias → productos**,
  con sus colores, carpetas de variantes y buscador. **Un toque añade 1**, pulsación larga abre
  opciones, nota y cantidad. El artículo de precio libre pide qué es y cuánto cuesta.
- Las cuatro pestañas de PedIA: **Normal**, **Domicilio** (cliente, dirección, pedido mínimo),
  **Recoger** (cliente, hora, «Llevar en barra» con avisador) y **Cumpleaños** (niños, adultos, tarta y
  artículos; la cuenta la hace PedIA). Avisador, alergias, costes extra, cargos automáticos y total.
- En «Normal», si la mesa está libre crea su pedido en PedIA (con el camarero elegido); si ya
  tiene uno abierto, le añade los productos. Las otras tres crean siempre un pedido nuevo.
- Si una mesa tiene varios pedidos, dentro de ella se cambia de uno a otro.
- Cumpleaños y «Llevar en barra» necesitan una PedIA que anuncie `app_camarero: 1` en `/api/health`
  (si no, la app avisa y no los envía, porque PedIA los descartaría).
- Opciones de la mesa: imprimir cuenta (en la impresora de PedIA), cobrar en efectivo, cambiar de
  mesa, liberar mesa, quitar productos ya enviados.

Ajustes abre directamente. El PIN (de fábrica: `1234`) solo se pide en el kiosko, tras los 5 toques en la esquina.

## Emparejado con PedIA

**La primera vez** la app busca PedIA en la wifi y enseña la lista de locales (aunque solo haya uno) para elegir el suyo; si PedIA exige
emparejar, pide después el código. **A partir de ahí se conecta siempre a ese local sin preguntar nada**: si el ordenador cambia de
dirección lo vuelve a encontrar por su identificador (`pedia_id` de `/api/health`) y nunca se conecta a otro PedIA. Para cambiar de
local: Ajustes > Conexión con PedIA.

Si PedIA exige emparejar los dispositivos (*Ajustes > Red local > Emparejar un dispositivo*, necesita el cambio de `PROMPT-EMPAREJADO.md` en PedIA),
al abrir la app sale **«Empareja este dispositivo»** y se escribe el código de 8 cifras que enseña PedIA (vale 10 minutos y se usa una vez).
El acceso queda guardado en el dispositivo; si se quita en PedIA, la app vuelve a pedir el código. Si PedIA no lo exige, no se pide nada.
En Ajustes se puede **desemparejar** el dispositivo o pegar un token manual (PedIA > Red local > Token de dispositivos).

## Puesta en marcha

1. Instalar el APK en la tablet o el móvil (permitir «instalar apps de origen desconocido»).
2. Abrir la app: se conecta sola con el local de la wifi y carga las cartas. Con un local ya guardado, se
   conecta a él directamente (aunque haya cambiado de dirección: lo reconoce por su nombre); si no hay
   ninguno guardado o no está, busca PedIA por la red y, si encuentra varios, pregunta con cuál conectarse.
   Después, elegir el modo. Por si hace falta a mano, Ajustes: **Buscar PedIA en la wifi** (o
   escribir la IP del ordenador de PedIA) y **Probar conexión**.
3. En el ordenador de PedIA, el cortafuegos de Windows tiene que permitir PedIA en *redes
   privadas* (Windows lo pregunta la primera vez que se abre PedIA). Si la búsqueda no la
   encuentra, es lo primero que hay que mirar.
4. Kiosko: poner la IP de la impresora de tickets y pulsar **Imprimir ticket de prueba**.

## Actualizaciones automáticas

Al abrirse, la app mira `https://github.com/<repo>/releases/latest/download/version.json`. Si
hay una versión más nueva, descarga `pedia-movil.apk` con una barra de progreso y la instala.

- La primera vez Android pide permiso para *instalar apps de esta fuente*: la app lleva a esa
  pantalla.
- Desde Android 12 se instala sin preguntar; en versiones anteriores Android muestra su diálogo
  «¿Actualizar esta app?».
- Para que vuelva a abrirse sola tras actualizar, dar el permiso «Mostrar sobre otras apps»
  (Ajustes > Actualizaciones). Sin él hay que abrirla a mano.
- El repositorio se configura en `gradle.properties` (`REPO_ACTUALIZACIONES`) y se puede cambiar
  desde Ajustes. **El repositorio tiene que ser público** (las tablets descargan sin usuario).

### Publicar una versión nueva

1. Cambiar el código.
2. En `gradle.properties`: subir `VERSION_CODE` en 1 y poner el nuevo `VERSION_NAME`.
3. Escribir las novedades en `novedades.txt` (salen en la pantalla de descarga).
4. Commit, etiqueta `v<VERSION_NAME>` y push con etiquetas:
   ```bash
   git tag v1.0.1
   git push origin main --tags
   ```
5. GitHub Actions (`.github/workflows/publicar.yml`) compila, firma y crea la release. Las tablets
   la instalan la próxima vez que se abra la app.

### Firma (importante)

Todas las versiones tienen que ir firmadas con **la misma clave**, o Android no deja instalar la
actualización encima. La clave está en `firma/` (fuera de git):

- `firma/pedia-movil.jks` y `firma/firma.properties`: para compilar en este PC.
- **Haz una copia de seguridad de la carpeta `firma/`** fuera de este ordenador. Si se pierde, las
  tablets ya instaladas no podrán actualizarse (habría que desinstalar e instalar de nuevo).
- En GitHub (Settings > Secrets and variables > Actions) hay que crear dos secretos con los valores
  de `firma/SECRETOS-GITHUB.txt`: `FIRMA_ALMACEN_BASE64` y `FIRMA_CLAVE`.

## Compilar en este PC

Herramientas en `C:\Users\antua\Android` (JDK 17, Android SDK). Desde la carpeta del proyecto:

```bash
JAVA_HOME=/c/Users/antua/Android/jdk-17 ./gradlew assembleRelease
```

El APK queda en `app/build/outputs/apk/release/app-release.apk`.

## Probar en este PC (tablet de pruebas)

Doble clic en **`Abrir tablet de pruebas.exe`**: arranca un PedIA simulado
(`herramientas/pedia-simulada`, puerto 4100, con carta, 12 mesas e impresora de tickets falsa en el
9100), abre el emulador Android (tablet 1280×800) e instala y abre la APK más reciente de la carpeta
(`PedIA-Movil-*.apk`), enseñando el progreso en una ventanita. El `.exe` no se sube a git: se genera
con `herramientas/lanzador/compilar.bat` (usa el compilador de C# que trae Windows).
En la app, la conexión es IP `10.0.2.2` (el PC visto desde el emulador) y puerto `4100`.
Atajos del emulador: Ctrl+Retroceso = atrás, Ctrl+H = inicio.

## Estructura

```
app/src/main/java/com/pedia/movil/
  MainActivity.kt            Navegación entre pantallas
  datos/                     Ajustes del dispositivo, modelos y cliente de la API de PedIA,
                             búsqueda de PedIA en la wifi
  impresion/                 Tickets ESC/POS por red
  actualizacion/             Autoactualización desde GitHub
  ui/                        Pantallas: actualización, inicio, ajustes
  ui/kiosco/                 Modo kiosko
  ui/camarero/               Modo camarero
```

## Rutas de PedIA que usa

`GET /api/health`, `/api/categorias`, `/api/productos`, `/api/config`, `/api/cargos`, `/api/clientes`,
`/api/cumpleanos`, `/api/cumpleanos/calcular`, `/api/pedidos/avisadores`,
`/api/pedidos?estados=…`; `POST /api/pedidos`, `/api/pedidos/:id/items`, `/api/pedidos/:id/extras`,
`/api/pedidos/:id/marcar-pagado`, `/liberar-mesa`, `/reimprimir`;
`PATCH /api/pedidos/:id/mesa`, `/api/pedidos/:id/items/:itemId`;
`DELETE /api/pedidos/:id/items/:itemId`.
