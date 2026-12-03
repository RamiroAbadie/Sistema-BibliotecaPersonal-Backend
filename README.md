# 📚 Sistema-BibliotecaPersonal-Backend

API REST del sistema de **biblioteca personal y familiar**: libros, autores, editoriales, géneros y la ubicación física de cada libro (biblioteca y estante). Pensado para la red de la casa, sin login.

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

Abrí **http://localhost:8080**. La primera vez arranca con la base vacía: en **Estantes → Nueva biblioteca** creás cada mueble con su cantidad de estantes, y ya podés agregar libros.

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

### Variables de entorno (`.env`)

| Variable | Para qué | Default |
|---|---|---|
| `DB_PASSWORD`, `DB_ROOT_PASSWORD` | Contraseñas de MySQL (**obligatorias**) | — |
| `DB_NAME`, `DB_USER` | Base y usuario de la app | `bibliotecapersonal`, `biblioteca` |
| `APP_PORT` | Puerto de la app en la red | `8080` |
| `DB_HOST_PORT` | MySQL accesible **solo desde esta PC** (Workbench) | `3307` |
| `OPENAI_API_KEY` | Clave para «Cargar desde foto» (opcional) | vacía → la foto se desactiva |
| `OPENAI_MODEL` | Modelo con imágenes + Structured Outputs | `gpt-6.1-terra` en el ejemplo |
| `OPENAI_WEB_SEARCH` | Buscar en internet lo que la foto no muestra | `true` |
| `OPENAI_MAX_BUSQUEDAS` | Tope de búsquedas web por foto | `6` |
| `FOTO_MAX_SIZE` | Tamaño máximo de la foto | `8MB` |
| `FOTO_HISTORIAL` | Fotos analizadas que se guardan para retomar sin volver a pagar la IA (`0` = ninguna) | `10` |
| `FRONTEND_DIR` | Carpeta del frontend | `../Sistema-BibliotecaPersonal-Frontend/mi-biblioteca` |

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
- **Historial para no pagar dos veces** (`FOTO_HISTORIAL`, 10 por defecto): el backend guarda en la tabla `analisis_foto` las últimas fotos analizadas y la respuesta de la IA, y borra solas las más viejas.
  - La **misma foto** (mismos bytes, por SHA-256) no se vuelve a mandar a OpenAI: se reutiliza la respuesta guardada (`reutilizado: true`). Para forzar un análisis nuevo: «Volver a analizar» (`?forzar=true`).
  - Si se **cancela** el análisis en el navegador, el servidor igual termina, lo guarda y aparece en «Fotos analizadas recientemente» (mientras termina, la lista lo indica y se actualiza sola). Si se reintenta mientras sigue en curso, el segundo pedido espera al primero en lugar de pagar otro análisis. El navegador prepara la foto una sola vez, así los reintentos mandan los mismos bytes.
  - Al retomar, los nombres se vuelven a cruzar con el catálogo actual (un autor cargado después ya aparece como existente).
  - Las fotos quedan en la base (y en los backups, que usan `--hex-blob`). Se pueden quitar desde la pantalla de alta; con `FOTO_HISTORIAL=0` no se guarda ninguna.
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

- `V4__libros_sin_autor.sql`: reemplaza el autor comodín «Sin autor» por libros sin autores (`sinAutor`). Borra ese autor y sus vínculos; el país «-» y la editorial «Sin editorial» no se tocan.
- `V5__historial_analisis_foto.sql`: tabla `analisis_foto` con las últimas fotos analizadas y la respuesta de la IA. No toca datos existentes.

Con una base existente sin historial de Flyway, la toma como versión 1 y aplica solo V2. Con una base vacía, aplica V1 y V2.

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
- **Migración**: base con el esquema viejo y casos borde (referencias duplicadas, sin número, con espacios) → V2.
- **OpenAI con un servidor falso**: request real (Responses + `json_schema` estricto + imagen), que analizar no escriba en la base, errores 401/429/500, rechazo, respuesta incompleta, timeout, foto inválida y que ni la clave ni la foto aparezcan en los logs. Historial: la misma foto no se paga dos veces (ni en paralelo), `forzar`, límite de entradas, retomar recalculando el catálogo y borrar.

---

## 🔌 API

Errores en un formato único: `{ "status", "code", "message", "fieldErrors": { "campo": "mensaje" } }`.
- `404` solo cuando el recurso no existe.
- `400` para validación, con errores por campo (`titulo`, `autores[0].sexo`, …).
- `409` para conflictos (por ejemplo, borrar un autor que tiene libros).
- `500` para errores internos: se loguean y no se disfrazan de 404.

| Recurso | Endpoints |
|---|---|
| `/api/libros` | `GET`, `GET /{id}`, `POST` (201), `PUT /{id}` (reemplazo completo), `PATCH /{id}/ubicacion` `{ubicacionId}` (mover), `DELETE /{id}` |
| `/api/libros/analisis-foto` | `POST` multipart (`foto`, `?forzar=true` opcional) → borrador (`analisisId`, `reutilizado`); no crea libros, guarda la foto en el historial. `GET` → `{ enCurso, analisis }` (historial sin fotos y cuántos análisis siguen esperando a la IA), `GET /{id}` → borrador sin llamar a la IA, `GET /{id}/foto`, `DELETE /{id}` |
| `/api/bibliotecas` | `GET` (con estantes y cantidades), `POST {nombre, cantidadEstantes}`, `PUT /{id}`: solo quita estantes vacíos, `DELETE /{id}`: solo si está vacía |
| `/api/autores`, `/api/editoriales`, `/api/generos`, `/api/paises` | CRUD (listados ordenados alfabéticamente) |
| `/api/usuarios`, `/api/deseados` | Leídos y lista de deseos por miembro de la familia (todavía sin pantalla en el frontend) |
| `/api/config` | `{ analisisFotoDisponible, fotoMaxBytes, historialFotos }` (sin secretos) |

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

`LibroResponse` incluye los IDs de cada relación (`ubicacion.idUbicacion`, `autores[].idAutor`, …), así la edición no depende de los nombres, y `sinAutor` (true cuando el libro no tiene autores).

## ✨ Autor
Desarrollado por Ramiro Abadie, para uso personal y familiar.

## 🗝️ Licencia
Uso personal, sin fines comerciales. Podés adaptarlo para tu propia biblioteca. 🫡
