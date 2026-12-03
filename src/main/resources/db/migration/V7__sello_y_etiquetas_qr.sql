-- ─────────────────────────────────────────────────────────────────────────────
-- V7 — Sello de la biblioteca y etiquetas QR
--
-- 1) sello_biblioteca: la «firma» que va en cada etiqueta (ex libris): nombre
--    de la biblioteca, lema, logo del centro del QR, color de tinta y la
--    dirección con la que se abre la app desde el celular (la que va dentro
--    del QR). Una sola fila (id = 1); si no existe, el backend responde los
--    valores por defecto. Es de toda la casa: se ve igual desde cualquier
--    dispositivo.
--
-- 2) etiqueta_libro: la hoja de etiquetas para imprimir. en_hoja = está
--    esperando que se imprima; impresa = cuándo se marcó como impresa por
--    última vez (para ofrecer «los que todavía no tienen etiqueta»). Se borra
--    sola con el libro.
--
-- No toca datos existentes.
-- ─────────────────────────────────────────────────────────────────────────────

CREATE TABLE sello_biblioteca (
  id_sello    tinyint      NOT NULL,
  nombre      varchar(60)  NOT NULL,
  lema        varchar(30)  DEFAULT NULL,
  logo        varchar(30)  NOT NULL,
  iniciales   varchar(3)   DEFAULT NULL,
  tinta       varchar(30)  NOT NULL,
  direccion   varchar(200) DEFAULT NULL,
  actualizado datetime(6)  NOT NULL,
  PRIMARY KEY (id_sello),
  CONSTRAINT ck_sello_unico CHECK (id_sello = 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE etiqueta_libro (
  id_libro bigint      NOT NULL,
  en_hoja  bit(1)      NOT NULL,
  agregada datetime(6) DEFAULT NULL,
  impresa  datetime(6) DEFAULT NULL,
  PRIMARY KEY (id_libro),
  KEY idx_etiqueta_en_hoja (en_hoja, agregada),
  CONSTRAINT fk_etiqueta_libro FOREIGN KEY (id_libro) REFERENCES libro (id_libro) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
