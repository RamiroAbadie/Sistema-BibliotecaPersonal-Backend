# 📚 Sistema-BibliotecaPersonal-Backend

API REST del sistema de **biblioteca personal y familiar**: libros, autores, editoriales, géneros, la ubicación física de cada libro (biblioteca y estante), quién lo tiene cuando no está en el estante y el historial de movimientos. Pensado para la red de la casa: sin login, con perfiles fijos.

Este repo también tiene el **`docker-compose.yml` de todo el sistema** (MySQL + backend + frontend).

- Java 21 · Spring Boot 3.5 · MySQL 8.4 · Flyway (migraciones) · Testcontainers (tests)
- Frontend: [Sistema-BibliotecaPersonal-Frontend](../Sistema-BibliotecaPersonal-Frontend), como carpeta hermana.

---

## 🚀 Levantar todo con Docker

Requisitos: Docker con Compose v2 y los dos repos como carpetas hermanas:

```
Proyecto/
├── Sistema-BibliotecaPersonal-Backend/    ← acá
└── Sistema-BibliotecaPersonal-Frontend/
```

```bash
cd Sistema-BibliotecaPersonal-Backend
cp .env.example .env        # completá DB_PASSWORD y DB_ROOT_PASSWORD (y la clave de OpenAI si querés)
docker compose up --build   # o con -d para dejarlo en segundo plano
```

Antes del primer arranque, poné en `.env` quiénes usan la biblioteca (ver [Perfiles de la casa](#-perfiles-de-la-casa)):

```bash
PERFILES=Ana,Bruno,Carla
```

Abrí **http://localhost:8080**: aparece «¿Quién está usando la biblioteca?» con esos perfiles. La primera vez la base está vacía: en **Estantes → Nuevo lugar** creás cada biblioteca, mesa, caja o pila con la forma que tiene en la realidad, y ya podés agregar libros.

### 📱 Desde el celular u otra compu de la casa

1. Averiguá la IP de la PC que corre Docker. En Linux: `hostname -I`; en Windows: `ipconfig` (línea «Dirección IPv4»); en macOS: `ipconfig getifaddr en0`.
2. En el celular, conectado al mismo Wi-Fi, abrí `http://<esa-IP>:8080`, por ejemplo `http://192.168.0.20:8080`.
3. Si no carga, permití el puerto 8080 en el firewall de la PC. En Linux con ufw: `sudo ufw allow 8080/tcp`. En Windows: permitir «Docker Desktop» en redes privadas.

Tip: en el celular, «Agregar a la pantalla de inicio» la deja como una app.

### Comandos útiles

| Qué | Comando |
|---|---|
| Ver estado y salud | `docker compose ps` |
| Logs del backend | `docker compose logs -f backend` |
| Apagar (los datos quedan) | `docker compose down` |
| Actualizar tras cambios de código | `docker compose up -d --build` |
| ⚠️ Borrar **todo**, incluidos los datos | `docker compose down -v` (solo con backup) |

Los datos viven en el volumen `biblioteca_biblioteca-db`: sobreviven a reinicios, `down` y rebuilds.

### 🖥️ Desplegar en el servidor de la casa

`scripts/deploy.sh` sube lo **commiteado** de los dos repos al servidor por SSH, respalda la base allá (`backups/` en el servidor) y reconstruye con `docker compose up -d --build --wait`. Al final comprueba que la app responda.

```bash
scripts/deploy.sh          # actualizar (no toca el .env del servidor)
scripts/deploy.sh --env    # además reemplaza el .env del servidor por el local, con APP_PORT=80
```

Necesita el alias `servidor-casa` en `~/.ssh/config` con una clave sin contraseña autorizada en el servidor (`ssh-copy-id`), y que el usuario de allá esté en el grupo `docker`. Se configura con `DEPLOY_HOST`, `DEPLOY_DIR` (por defecto `~/biblioteca`) y `DEPLOY_APP_PORT` (por defecto 80). Solo toca el proyecto compose `biblioteca`: los demás contenedores del servidor no se tocan.

**Nombre en la red: `http://biblioteca.local`**. El deploy instala el servicio de usuario `biblioteca-mdns` (`scripts/mdns-publicar.sh`), que publica el nombre por mDNS con avahi, sin root y sin cambiar el hostname. Arranca solo al prender la PC (el usuario tiene *linger*). Celulares, Windows y Mac lo resuelven solos; en Linux hace falta `avahi-daemon` activo y `libnss-mdns`. Por IP sigue andando: `http://<IP-del-servidor>`.

**Backups en el servidor** (los instala el deploy en el crontab del usuario, sin sudo):
- `scripts/backup-diario.sh`: uno por día en `backups/diarios/`, comprimido (`.sql.gz`), y quedan los **5 últimos**. Como la PC no está siempre prendida, cron lo intenta al arrancar (a los 3 minutos) y cada hora; si ya hay uno de hoy, no hace nada. Log en `backups/diarios/backup.log`.
- Antes de cada despliegue: `backups/despliegues/`, también comprimidos y con los 5 últimos.
- Restaurar: `gunzip -k backups/diarios/<archivo>.sql.gz && scripts/importar.sh backups/diarios/<archivo>.sql`.

### Variables de entorno (`.env`)

| Variable | Para qué | Default |
|---|---|---|
| `DB_PASSWORD`, `DB_ROOT_PASSWORD` | Contraseñas de MySQL (**obligatorias**) | — |
| `DB_NAME`, `DB_USER` | Base y usuario de la app | `bibliotecapersonal`, `biblioteca` |
| `PERFILES` | Perfiles de la casa, separados por comas y en orden ([detalle](#-perfiles-de-la-casa)) | vacía → la app explica cómo cargarlos |
| `APP_PORT` | Puerto de la app en la red | `8080` |
| `DB_HOST_PORT` | MySQL accesible **solo desde esta PC** (Workbench) | `3307` |
| `OPENAI_API_KEY` | Clave para «Cargar desde foto» (opcional) | vacía → la foto se desactiva |
| `OPENAI_MODEL` | Modelo con imágenes + Structured Outputs | `gpt-6.1-terra` en el ejemplo |
| `OPENAI_WEB_SEARCH` | Buscar en internet lo que la foto no muestra | `true` |
| `OPENAI_MAX_BUSQUEDAS` | Tope de búsquedas web por foto | `6` |
| `FOTO_MAX_SIZE` | Tamaño máximo de la foto | `8MB` |
| `FOTO_HISTORIAL` | Fotos analizadas que se guardan para retomar sin volver a pagar la IA; también el tope de la cola de varias fotos (`0` = ninguna, y sin cola) | `50` |
| `FOTO_ANALISIS_SIMULTANEOS` | Fotos de la cola que se analizan a la vez | `4` |
| `FRONTEND_DIR` | Carpeta del frontend | `../Sistema-BibliotecaPersonal-Frontend/mi-biblioteca` |

---

## 👨‍👩‍👧 Perfiles de la casa

Al abrir la app se elige **quién la está usando**. No hay contraseñas ni registro: el perfil sirve para que todos sepan quién sacó, movió o devolvió cada libro. La elección dura lo que la pestaña del navegador; cada uno elige el suyo en su celular.

Los perfiles **no se crean desde la app**: salen de la configuración de la instalación, en la variable `PERFILES` del `.env` (que no se sube a Git). El repo no trae nombres de ninguna familia.

```bash
# .env
PERFILES=Ana,Bruno,Carla
```

```bash
docker compose up -d        # el backend los carga al arrancar
docker compose logs backend | grep Perfiles
# → Perfiles: 3 configurados (3 nuevos, 0 ya existían)
```

Reglas de la carga (`PerfilesInicializador`):
- **Repetirla no cambia nada**: un nombre que ya existe (sin distinguir mayúsculas ni tildes) conserva su ID, sus leídos, su lista de deseos y su historial.
- Un nombre nuevo suma un perfil. Sacar un nombre de la lista **no** borra el perfil ni su historial: deja de cargarse, pero sigue en la base.
- El orden de la lista es el orden en pantalla. Cada perfil recibe un ícono distinto.
- Se ignoran los nombres vacíos o repetidos. El máximo es 12, de hasta 60 caracteres.
- Sin perfiles, la app muestra en pantalla estas mismas instrucciones.

Si ya tenías usuarios en la base (de los leídos y deseados), un nombre igual reutiliza ese usuario y sus datos.

---

## 📸 Carga de libros por foto (OpenAI)

1. Creá una clave en https://platform.openai.com/api-keys.
2. Ponela en `.env` → `OPENAI_API_KEY=sk-...` (y `OPENAI_MODEL` con un modelo vigente de https://developers.openai.com/api/docs/models).
3. `docker compose up -d` (el backend relee el `.env` al recrearse).

Cómo funciona y qué garantiza:
- El navegador achica la foto y la manda a `POST /api/libros/analisis-foto`. El backend valida tamaño y formato **por contenido** (JPG, PNG o WEBP; HEIC tiene un mensaje propio) y llama a la **API de Responses** con un JSON Schema estricto (Structured Outputs).
- Con `OPENAI_WEB_SEARCH=true` (default) el modelo **busca el libro en internet** para completar lo que la foto no muestra: cantidad de páginas (se avisa que puede variar según la edición), géneros, sexo y país de cada autor y país de cada editorial. Lo impreso en la foto tiene prioridad. Cada búsqueda tiene un costo aparte en OpenAI.
- La respuesta es un **borrador**: no se crea ningún libro ni registro del catálogo. Lo que no se encuentra queda vacío. Los nombres se cruzan con el catálogo, así que una coincidencia única se preselecciona y los homónimos o nombres parecidos los resuelve la persona. La **ubicación nunca se infiere**.
- El libro se guarda recién con «Guardar», en una sola transacción junto con los autores, editoriales, géneros o países nuevos. Si algo falla no queda nada a medias. El alta lleva un `clientRequestId`, así que un doble toque o un reintento no duplican el libro.
- La clave queda solo en el backend: no se envía al navegador, no se loguea (tampoco el mensaje de error de OpenAI, que puede incluir parte de la clave) y `.env` está en `.gitignore`. Las fotos no se loguean. Se manda `store: false` a OpenAI.
- **Historial para no pagar dos veces** (`FOTO_HISTORIAL`, 50 por defecto): el backend guarda en la tabla `analisis_foto` las últimas fotos analizadas y la respuesta de la IA, y borra solas las más viejas.
  - La **misma foto** (mismos bytes, por SHA-256) no se vuelve a mandar a OpenAI: se reutiliza la respuesta guardada (`reutilizado: true`). Para forzar un análisis nuevo: «Volver a analizar» (`?forzar=true`).
  - Si se **cancela** el análisis en el navegador, el servidor igual termina, lo guarda y aparece en «Fotos analizadas recientemente» (mientras termina, la lista lo indica y se actualiza sola). Si se reintenta mientras sigue en curso, el segundo pedido espera al primero en lugar de pagar otro análisis. El navegador prepara la foto una sola vez, así los reintentos mandan los mismos bytes.
  - Al retomar, los nombres se vuelven a cruzar con el catálogo actual (un autor cargado después ya aparece como existente).
  - Las fotos quedan en la base (y en los backups, que usan `--hex-blob`). Se pueden quitar desde la pantalla de alta; con `FOTO_HISTORIAL=0` no se guarda ninguna.
- **Varios libros seguidos** (cola de análisis): se eligen varias imágenes a la vez, o después de cada foto se toca «Analizar y sacar otra». Cada foto va a `POST /api/libros/analisis-foto/cola`, que responde enseguida (202) sin esperar a la IA.
  - El servidor analiza hasta `FOTO_ANALISIS_SIMULTANEOS` fotos a la vez (4 por defecto). **Cada foto es la misma consulta que una foto sola**: misma calidad, mismas búsquedas web. Lo que se gana es no esperar una detrás de otra: una tanda de 10 tarda más o menos lo que 3 fotos seguidas.
  - El resultado queda en el historial, que funciona como cola de libros por revisar: primero los pendientes, en el orden en que se subieron, y después los ya cargados. Al guardar un libro desde una foto, el análisis queda marcado (`analisis_foto.id_libro`). Si quedan otros por revisar, la app vuelve a la lista. Al podar el historial se borran primero los ya cargados.
  - La misma foto no se encola dos veces ni se vuelve a pagar (`EN_CURSO` / `YA_ANALIZADA`). Entre las que se analizan y las ya analizadas sin revisar no pasan de `FOTO_HISTORIAL` (`429 COLA_LLENA`, «revisá y guardá algunas antes de subir más»). Así ningún análisis pagado se poda antes de revisarlo, aunque se suba otro estante sin haber revisado el anterior.
  - Si OpenAI está saturado (límite por minuto, error 5xx) o sin conexión, la foto se reintenta sola dos veces, a los 15 s y a los 45 s. Un tiempo agotado no se reintenta solo, porque OpenAI pudo haberlo cobrado. Si igual falla, o la foto no muestra un libro, queda en «No se pudo analizar» para **reintentarla sin volver a subirla** o descartarla. Las fallidas y las que esperaban su turno viven en memoria: se pierden si el servidor se reinicia.
- Sin clave o sin internet, la app sigue funcionando y la carga manual está siempre disponible.

**Probar sin clave ni internet** (OpenAI falso, siempre devuelve «El Aleph»):

```bash
docker compose -f docker-compose.yml -f docker-compose.openai-mock.yml up --build
```

---

## 🗄️ Tu biblioteca existente: backup, importación y migración

El esquema ahora se versiona con **Flyway** (`src/main/resources/db/migration`):
- `V1__esquema_inicial.sql`: el esquema que ya tenías (igual al de tu backup).
- `V2__bibliotecas_y_estantes.sql`: los muebles y estantes pasan a ser datos (`biblioteca` + `ubicacion(id_biblioteca, estante)`) en lugar del texto `"BR1->Estante 2"`. Se conservan los IDs de ubicación, así que los libros no se tocan. Además: PK autoincremental en `ubicacion`, `libro.client_request_id` y PK en `usuario_libro_leido`.

- `V3__generos_base.sql`: la lista fija de géneros.
- `V4__libros_sin_autor.sql`: reemplaza el autor comodín «Sin autor» por libros sin autores (`sinAutor`). Borra ese autor y sus vínculos; el país «-» y la editorial «Sin editorial» no se tocan.
- `V5__historial_analisis_foto.sql`: tabla `analisis_foto` con las últimas fotos analizadas y la respuesta de la IA. No toca datos existentes.
- `V6__perfiles_tenencia_y_actividad.sql`: orden e ícono de cada perfil (`usuario`); estado del libro (`EN_ESTANTE`, `LEYENDO`, `FUERA`), quién lo tiene, desde cuándo y una versión para detectar ediciones simultáneas (`libro`); y la tabla `evento_libro` con el historial. Todos los libros quedan «en el estante», en el mismo estante de siempre. El historial guarda los nombres del momento: renombrar o borrar un libro, un perfil o una biblioteca no cambia lo que dicen los eventos viejos.
- `V8__lugares_y_forma_de_los_muebles.sql`: cada lugar tiene un `tipo` (`BIBLIOTECA`, `MESA`, `CAJA`, `PILA`) y un `color`; cada estante, su posición en una grilla (`columna`, `fila` desde abajo, `ancho`, `alto`), un nombre y un color opcionales. Los estantes existentes quedan como estaban (una columna, en el mismo orden) y los libros no se tocan. El historial guarda también cómo se llamaba el estante; los eventos anteriores se completan con «Estante N».
- `V9__paises_base.sql`: la lista de países (los 193 de la ONU más Palestina, Taiwán, Kosovo, Ciudad del Vaticano y Puerto Rico) con su nombre en español. La carga por foto los recibe como «Países existentes» y usa esos nombres. No duplica los que ya existen, aunque estén sin tilde.
- `V11__orden_dentro_del_estante.sql`: `libro.posicion`, el lugar opcional del libro dentro de su estante. Todos los libros arrancan sin lugar: los estantes se siguen viendo por título hasta que se ordenan.
- `V12__espacios_entre_tandas.sql`: `libro.espacio_antes`, un espacio en el estante justo antes del libro, para separar tandas. Arranca en falso para todos.
- `V13__analisis_foto_cargado.sql`: `analisis_foto.id_libro`, el libro que se guardó a partir de cada foto analizada. Lo que ya estaba en el historial queda como pendiente. Si el libro se borra, la columna vuelve a `NULL`.

Con una base existente sin historial de Flyway, la toma como versión 1 y aplica de V2 en adelante. Con una base vacía, las aplica todas.

### Actualizar una instalación que ya está andando

Si la biblioteca ya corre en Docker, las migraciones nuevas se aplican solas al reconstruir. Respaldá primero:

```bash
scripts/backup.sh                     # → backups/biblioteca-AAAAMMDD-HHMMSS.sql
# agregá PERFILES=… al .env (sin pisar lo demás)
docker compose up -d --build          # aplica V6 y carga los perfiles
docker compose logs backend | grep -E "Migrating|Perfiles"
```

Si algo sale mal, restaurá con `scripts/importar.sh backups/<el-backup>.sql` y la versión anterior del código.

### 1. Respaldá antes de migrar

Si tu base está en un **MySQL instalado en la PC** (fuera de Docker):

```bash
mysqldump -u TU_USUARIO -p --single-transaction --routines --default-character-set=utf8mb4 bibliotecapersonal > backup-antes-de-migrar.sql
```

En MySQL Workbench: *Server → Data Export*, «Dump Structure and Data», **sin** «Include Create Schema».

Si ya está en **Docker**:

```bash
scripts/backup.sh        # → backups/biblioteca-AAAAMMDD-HHMMSS.sql
```

### 2. Importala en Docker (migra sola)

```bash
docker compose up -d --build                      # una vez, para construir las imágenes
scripts/importar.sh ../bibliotecapersonal_backup.sql
```

El script respalda lo que haya en la base de Docker (en `backups/`), detiene la app, recrea la base, importa el archivo y arranca la app, que es cuando se aplica la migración. Al final muestra un resumen con libros, bibliotecas, estantes y el historial de Flyway para que verifiques. Probado con el backup real `bibliotecapersonal_backup_14-13-26.sql`: 92 libros y 25 estantes en 4 bibliotecas, con cada libro en su mismo estante.

Nombres que pone la migración a los muebles (se cambian desde **Estantes → Editar**): `BR1` → «Ramiro #1», `BR2` → «Ramiro #2», `BPOficina` → «Oficina», `BPEscalera` → «Oficina · escalera». Cualquier otro prefijo queda con su propio nombre, sin perder libros.

### 3. Volver atrás

La migración no es reversible automáticamente: restaurá el backup del paso 1 con `scripts/importar.sh backup-antes-de-migrar.sql` (en Docker) o con `mysql ... < backup.sql` en tu MySQL, y usá la versión anterior del código.

---

## 🧑‍💻 Desarrollo sin Docker

```bash
# MySQL local con una base vacía o importada (Flyway crea/migra el esquema)
cp src/main/resources/application-example.properties src/main/resources/application-local.properties   # completar
./mvnw spring-boot:run        # http://localhost:8080/api/...
```

También se puede configurar por variables de entorno: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `OPENAI_API_KEY` y `OPENAI_MODEL`. El frontend en modo desarrollo (`npm run dev`) hace de proxy de `/api` hacia el puerto 8080.

### Tests

```bash
./mvnw test
```

Necesitan Docker corriendo, porque levantan un **MySQL 8.4 real** con Testcontainers. Cubren:
- API: altas con relaciones nuevas atómicas, validación por campo, IDs inexistentes, idempotencia concurrente, edición por ID, PATCH de ubicación, 404 vs 500 vs 409.
- **Migración**: base con el esquema viejo y casos borde (referencias duplicadas, sin número, con espacios) → V2; y una base en V5 con datos → V6 y V8, que conserva todo, deja los estantes en una columna sin huecos y rechaza estados incoherentes.
- **Estadísticas**: totales antes/después, países sin el relleno «-», muebles con libros afuera, números por perfil, compatibilidad, el más leído, récords contrastados con la misma cuenta en SQL y el abecedario (la Ñ como letra propia, el «¿» salteado).
- **Orden dentro del estante**: ordenar una parte (el resto queda sin lugar, por título), renumerar y vaciar el orden, que no cambie la versión ni deje eventos, el lugar que se conserva afuera y se pierde al cambiar de estante, repetidos, libros que se fueron mientras se ordenaba y estante inexistente. Espacios entre tandas: se guardan, el que está antes del primero no cuenta, pasa al siguiente cuando el libro que empezaba la tanda se va o se borra, y se pierde al dejar el libro sin lugar.
- **Familia**: el recorrido completo con cuatro perfiles (mover, sacar, ver el historial, devolver), devolución a otro estante, dos salidas simultáneas (una gana, la otra recibe 409, un solo evento), doble toque y reintento con la misma clave, perfil faltante o inexistente, edición con datos viejos, bibliotecas con libros afuera, historial que sobrevive a renombres y borrados, y la carga de perfiles repetida.
- **OpenAI con un servidor falso**: request real (Responses + `json_schema` estricto + imagen), que analizar no escriba en la base, errores 401/429/500, rechazo, respuesta incompleta, timeout, foto inválida y que ni la clave ni la foto aparezcan en los logs. Historial: la misma foto no se paga dos veces (ni en paralelo), `forzar`, límite de entradas, retomar recalculando el catálogo y borrar.

---

## 🔌 API

Errores en un formato único: `{ "status", "code", "message", "fieldErrors": { "campo": "mensaje" } }`.
- `404` solo cuando el recurso no existe.
- `400` para validación, con errores por campo (`titulo`, `autores[0].sexo`, …).
- `403 NO_PERMITIDO` cuando el perfil activo no puede hacerlo (editar o borrar el comentario de otro).
- `409` para conflictos (por ejemplo, borrar un autor que tiene libros).
- `500` para errores internos: se loguean y no se disfrazan de 404.

| Recurso | Endpoints |
|---|---|
| `/api/perfiles` | `GET` (en orden), `GET /{id}` |
| `/api/libros` | `GET`, `GET /{id}`, `POST` (201; `analisisFotoId` opcional: marca esa foto analizada como ya cargada), `PUT /{id}` (reemplazo completo, con `version`), `PATCH /{id}/ubicacion` `{ubicacionId, clientRequestId}` (mover; solo si está en el estante), `DELETE /{id}` |
| `/api/libros/{id}/salida` | `POST {modo: LEYENDO\|FUERA, tenedorId?, clientRequestId}`: «Lo estoy leyendo» o «Fuera del estante» (con otro responsable) |
| `/api/libros/{id}/devolucion` | `POST {ubicacionId?, terminado?, clientRequestId}`: a su estante habitual o a otro, que pasa a ser el habitual. Con `terminado: true`, quien lo tenía queda anotado como lector |
| `/api/libros/{id}/leido` | `PUT` «Ya lo leí» del perfil activo (repetirlo no cambia nada), `DELETE` lo deshace. Devuelven el libro. Deja un evento `LEIDO` en el historial y la actividad (se borra al desmarcar). No cambia la `version` del libro |
| `/api/libros/{id}/comentarios` | `GET` (del más viejo al más nuevo, no necesita perfil), `POST {texto, spoiler?, clientRequestId?}` (201), `PUT /{idComentario} {texto, spoiler?}`, `DELETE /{idComentario}`. Hasta 2000 caracteres; se conservan los renglones. Solo el autor edita o borra el suyo: si no, `403 NO_PERMITIDO`. `spoiler`: la app lo muestra tapado a quien no lo leyó. Se borran con el libro |
| `/api/libros/{id}/eventos`, `/api/actividad?limite=60` | Historial del libro y actividad reciente de la casa (lo más nuevo primero) |
| `/api/estadisticas` | `GET`: las estadísticas de toda la casa, calculadas en el momento (totales, pendientes, rankings, países, autoras/autores, largo de los libros, muebles, afuera, datos por completar, números de cada perfil y compatibilidad, récords, abecedario de títulos, deseados). Los rellenos de los datos viejos (país «-», «Sin editorial») cuentan como dato faltante. No necesita perfil |
| `/api/libros/analisis-foto` | `POST` multipart (`foto`, `?forzar=true` opcional) → borrador (`analisisId`, `reutilizado`); no crea libros, guarda la foto en el historial. `GET` → `{ enCurso, analisis, fallidos }`: el historial sin fotos, con los pendientes primero (`libroId` = libro guardado con esa foto, o `null`); cuántas fotos siguen en la cola o esperando a la IA; y las de la cola que fallaron. `GET /{id}` → borrador sin llamar a la IA, `GET /{id}/foto`, `DELETE /{id}` |
| `/api/libros/analisis-foto/cola` | `POST` multipart (`foto`) → `202 { estado: EN_COLA \| EN_CURSO \| YA_ANALIZADA, analisisId }`: suma la foto a la cola y responde sin esperar a la IA. `429 COLA_LLENA` si las que se analizan más las sin revisar ya llegan a `FOTO_HISTORIAL` |
| `/api/libros/analisis-foto/fallidos/{id}` | `POST /reintentar` → la vuelve a poner en la cola (202), `GET /foto`, `DELETE` |
| `/api/bibliotecas` | Lugares donde se guardan libros. `GET` (con estantes; `cantidadLibros` cuenta los presentes y `cantidadFuera` los que están afuera; cada estante trae su posición en la grilla y su `etiqueta`), `POST`/`PUT /{id}` con `{nombre, tipo?, color?, estantes: [{idUbicacion?, columna, fila, ancho, alto, nombre?, color?}]}` o, para una columna simple, `{nombre, cantidadEstantes}`. `tipo`: `BIBLIOTECA`, `MESA`, `CAJA` o `PILA`; `color`: `#RRGGBB` o null (la madera de la app). Los estantes con `idUbicacion` se conservan con sus libros; los que faltan se quitan solo si están vacíos; no pueden encimarse. Los números se recalculan por posición (1 = abajo a la izquierda). `DELETE /{id}`: solo si está vacío. Un libro afuera sigue ocupando su estante habitual. |
| `/api/bibliotecas/estantes/{idUbicacion}/orden` | `PUT {libros: [idLibro…], espacios: [idLibro…]}`: el orden real de los libros en ese estante, de izquierda a derecha (en una mesa o una pila, de abajo hacia arriba). Es opcional: los libros del estante que no están en la lista quedan sin lugar (`posicion: null`) y se muestran después, por título; `[]` deja el estante sin orden. Devuelve los libros del estante en el orden en que se muestran. Un libro repetido: `400`; uno que mientras tanto pasó a otro estante o se borró: `409` y no se guarda nada. No deja eventos ni cambia la `version` de los libros. Un libro afuera conserva su lugar; al pasar a otro estante (mudanza, devolución a otro o edición) queda sin lugar en el nuevo. `espacios` (opcional) son los libros que tienen un espacio justo antes, para separar tandas: tienen que estar en `libros` (si no, `400`) y uno antes del primero no cuenta. Si se va o se borra el libro que empezaba una tanda, el espacio pasa al siguiente |
| `/api/autores`, `/api/editoriales`, `/api/generos`, `/api/paises` | CRUD (listados ordenados alfabéticamente) |
| `/api/usuarios`, `/api/deseados` | Leídos y lista de deseos por perfil (los deseos todavía sin pantalla en el frontend; los leídos se marcan desde la ficha con `/api/libros/{id}/leido`). Ya no hay `POST /api/usuarios`: los perfiles salen de `PERFILES`. |
| `/api/sello` | `GET`, `PUT {nombre, lema?, logo, iniciales?, tinta, direccion?}`: el sello de las etiquetas QR, uno para toda la casa. `direccion` es solo `http(s)://host[:puerto]` (lo que va dentro del QR); vacía = la del navegador |
| `/api/etiquetas` | `GET` (libros con etiqueta: `enHoja`, `agregada`, `impresa`), `POST /hoja {ids}` (sumar a la hoja para imprimir), `DELETE /hoja/{idLibro}`, `POST /impresas {ids}` (salen de la hoja con fecha). Devuelven la lista completa |
| `/api/config` | `{ analisisFotoDisponible, fotoMaxBytes, historialFotos }` (sin secretos) |

**Quién hace cada cosa**: las operaciones que cambian un libro (alta, edición, mover, sacar, devolver, borrar, marcar leído, comentar) llevan el header `X-Perfil-Id` con el perfil activo. Sin él responden `400 PERFIL_REQUERIDO`, y con un perfil que no existe, `409 PERFIL_INEXISTENTE`. Ese perfil es el **actor** del evento; quién **tiene** el libro es otro dato (`tenedor`).

**Concurrencia**: cada operación bloquea la fila del libro y guarda estado + evento en la misma transacción. Si dos personas lo sacan a la vez, una lo consigue y la otra recibe `409` con quién lo tiene. El mismo `clientRequestId` repetido (doble toque, reintento sin red) devuelve el resultado ya registrado sin duplicar el evento. Un `PUT` que cambia la ubicación con una `version` vieja se rechaza con `409` y dice dónde quedó el libro.

`LibroRequest`: las relaciones se mandan como lista de **existentes o nuevos**:

```json
{
  "titulo": "Rayuela", "paginas": 600, "ubicacionId": 111,
  "autores": [{ "idAutor": 3 }, { "nombre": "Nueva Autora", "sexo": "F", "paisNombre": "Uruguay" }],
  "editoriales": [{ "idEditorial": 1 }],
  "generos": [{ "idGenero": 5 }, { "descripcion": "Novela experimental" }],
  "clientRequestId": "4f6d…"
}
```

**Libros sin autor** (anónimos, institucionales como una constitución, u obras colectivas como una enciclopedia): se mandan con `"sinAutor": true` y `autores` vacía o sin enviar. Mandar `sinAutor: true` con autores, o ningún autor sin `sinAutor`, es un error de validación en `autores`. La carga por foto devuelve `sinAutor: true` solo cuando la IA reconoce que la obra no tiene autor; si simplemente no encontró al autor devuelve `sinAutor: false` con `autores` vacía y una advertencia.

`LibroResponse` incluye los IDs de cada relación (`ubicacion.idUbicacion`, `autores[].idAutor`, …), así la edición no depende de los nombres, y `sinAutor` (true cuando el libro no tiene autores). Además trae `estado`, `tenedor` (`{idUsuario, nombre, avatar}` o `null`), `fueraDesde`, `version`, `posicion` (su lugar dentro del estante, o `null` si no tiene; solo importa el orden, puede haber saltos), `espacioAntes` (si hay un espacio en el estante justo antes de él; siempre `false` sin lugar) y `lectores` (los perfiles que ya lo leyeron, en el orden del selector). Mientras está afuera, `ubicacion` es su estante habitual.

## ✨ Autor
Desarrollado por Ramiro Abadie, para uso personal y familiar.

## 🗝️ Licencia
Uso personal, sin fines comerciales. Podés adaptarlo para tu propia biblioteca. 🫡
