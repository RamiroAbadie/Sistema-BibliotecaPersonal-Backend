-- ─────────────────────────────────────────────────────────────────────────────
-- V10 — Libros leídos a la vista de toda la casa y comentarios por libro
--
-- 1) Los leídos siguen en usuario_libro_leido (un par perfil-libro). Marcar
--    uno como leído deja además un evento LEIDO en evento_libro (id_tenedor =
--    quién lo leyó, id_actor = quién lo anotó), así aparece en la actividad y
--    en el historial del libro. Si se desmarca, ese evento se borra: fue un
--    error. evento_libro.tipo ya es varchar(20) sin restricción: no cambia.
--
-- 2) comentario_libro: lo que cada perfil deja escrito sobre un libro para
--    el resto de la casa (por ejemplo, para leerlo antes de arrancarlo).
--    spoiler = cuenta partes de la trama: la app lo muestra tapado hasta que
--    se pide verlo. editado = cuándo se cambió por última vez (NULL si nunca).
--    autor_nombre guarda el nombre de ese momento, como en evento_libro. Se
--    borran solos con el libro.
--
-- No toca datos existentes.
-- ─────────────────────────────────────────────────────────────────────────────

CREATE TABLE comentario_libro (
  id_comentario     bigint        NOT NULL AUTO_INCREMENT,
  id_libro          bigint        NOT NULL,
  id_autor          bigint        DEFAULT NULL,
  autor_nombre      varchar(255)  NOT NULL,
  texto             varchar(2000) NOT NULL,
  spoiler           bit(1)        NOT NULL,
  fecha             datetime(6)   NOT NULL,
  editado           datetime(6)   DEFAULT NULL,
  client_request_id varchar(64)   DEFAULT NULL,
  PRIMARY KEY (id_comentario),
  UNIQUE KEY uk_comentario_client_request (client_request_id),
  KEY idx_comentario_libro_fecha (id_libro, fecha),
  CONSTRAINT fk_comentario_libro FOREIGN KEY (id_libro) REFERENCES libro (id_libro) ON DELETE CASCADE,
  CONSTRAINT fk_comentario_autor FOREIGN KEY (id_autor) REFERENCES usuario (id_usuario) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
