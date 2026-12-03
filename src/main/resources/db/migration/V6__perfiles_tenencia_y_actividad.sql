-- ─────────────────────────────────────────────────────────────────────────────
-- V6 — Perfiles familiares, libros fuera del estante y actividad compartida
--
-- 1) usuario pasa a ser el perfil de cada persona de la casa (sin contraseña):
--    se le agrega el orden y el avatar con que aparece en «¿Quién está usando
--    la biblioteca?». Los perfiles se cargan desde la configuración de la
--    instalación (PERFILES en .env) con un inicializador idempotente: esta
--    migración no inserta nombres de ninguna familia.
--
-- 2) libro guarda su estado físico actual sin perder el estante habitual:
--    id_ubicacion sigue siendo «donde va» y, mientras está afuera, estado dice
--    si alguien lo está leyendo (LEYENDO) o lo sacó sin empezarlo (FUERA) e
--    id_tenedor quién lo tiene. Una sola tenencia activa por ejemplar: el
--    estado vive en la misma fila del libro y se cambia con la fila bloqueada.
--    version: control de concurrencia para que una edición abierta en otro
--    dispositivo no pise una salida, devolución o mudanza registrada después.
--
-- 3) evento_libro: historial de lo que pasó con cada libro. Guarda los nombres
--    tal como eran (persona, libro, biblioteca y estante): si después se
--    renombra una biblioteca o un perfil, o se borra el libro, el evento sigue
--    diciendo lo mismo. client_request_id evita eventos duplicados por un
--    doble toque o un reintento.
--
-- Los libros existentes quedan EN_ESTANTE en su ubicación registrada y el
-- historial empieza vacío. No toca leídos ni deseados.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE usuario
  ADD COLUMN orden  int         NOT NULL DEFAULT 0,
  ADD COLUMN avatar varchar(30) DEFAULT NULL;

ALTER TABLE libro
  ADD COLUMN estado      varchar(20) NOT NULL DEFAULT 'EN_ESTANTE',
  ADD COLUMN id_tenedor  bigint      DEFAULT NULL,
  ADD COLUMN fuera_desde datetime(6) DEFAULT NULL,
  ADD COLUMN version     bigint      NOT NULL DEFAULT 0,
  ADD CONSTRAINT fk_libro_tenedor FOREIGN KEY (id_tenedor) REFERENCES usuario (id_usuario),
  ADD CONSTRAINT ck_libro_estado CHECK (estado IN ('EN_ESTANTE', 'LEYENDO', 'FUERA')),
  -- En el estante no lo tiene nadie; afuera siempre hay un responsable
  ADD CONSTRAINT ck_libro_tenencia CHECK (
    (estado = 'EN_ESTANTE' AND id_tenedor IS NULL AND fuera_desde IS NULL)
    OR (estado <> 'EN_ESTANTE' AND id_tenedor IS NOT NULL AND fuera_desde IS NOT NULL));

CREATE TABLE evento_libro (
  id_evento           bigint       NOT NULL AUTO_INCREMENT,
  -- AGREGADO, MOVIDO, LEYENDO, FUERA, DEVUELTO, ELIMINADO
  tipo                varchar(20)  NOT NULL,
  fecha               datetime(6)  NOT NULL,
  -- NULL si el libro se borró después: queda el título
  id_libro            bigint       DEFAULT NULL,
  libro_titulo        varchar(255) NOT NULL,
  -- Quién registró la acción
  id_actor            bigint       DEFAULT NULL,
  actor_nombre        varchar(255) NOT NULL,
  -- Quién tiene el libro (al sacarlo) o quién lo tenía (al devolverlo)
  id_tenedor          bigint       DEFAULT NULL,
  tenedor_nombre      varchar(255) DEFAULT NULL,
  -- De dónde salió y dónde quedó, con los nombres de ese momento
  id_ubicacion_origen bigint       DEFAULT NULL,
  origen_biblioteca   varchar(100) DEFAULT NULL,
  origen_estante      int          DEFAULT NULL,
  id_ubicacion_destino bigint      DEFAULT NULL,
  destino_biblioteca  varchar(100) DEFAULT NULL,
  destino_estante     int          DEFAULT NULL,
  client_request_id   varchar(64)  DEFAULT NULL,
  PRIMARY KEY (id_evento),
  UNIQUE KEY uk_evento_client_request (client_request_id),
  KEY idx_evento_libro_fecha (id_libro, fecha),
  KEY idx_evento_fecha (fecha),
  CONSTRAINT fk_evento_libro    FOREIGN KEY (id_libro)  REFERENCES libro (id_libro) ON DELETE SET NULL,
  CONSTRAINT fk_evento_actor    FOREIGN KEY (id_actor)  REFERENCES usuario (id_usuario) ON DELETE SET NULL,
  CONSTRAINT fk_evento_tenedor  FOREIGN KEY (id_tenedor) REFERENCES usuario (id_usuario) ON DELETE SET NULL,
  CONSTRAINT fk_evento_origen   FOREIGN KEY (id_ubicacion_origen)  REFERENCES ubicacion (id_ubicacion) ON DELETE SET NULL,
  CONSTRAINT fk_evento_destino  FOREIGN KEY (id_ubicacion_destino) REFERENCES ubicacion (id_ubicacion) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
