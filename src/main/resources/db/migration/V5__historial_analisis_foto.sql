-- ─────────────────────────────────────────────────────────────────────────────
-- V5 — Historial de análisis de fotos
--
-- Guarda las últimas fotos analizadas con la IA (app.foto.historial, 10 por
-- defecto) y lo que respondió, para no volver a pagar el análisis si la carga
-- se canceló o se descartó por error. No es parte de la biblioteca: el backend
-- borra las más viejas solo, y perder esta tabla no pierde ningún libro.
--
-- datos: la respuesta de la IA ya saneada (no el borrador): la coincidencia
-- con el catálogo se recalcula cada vez que se retoma.
-- hash_foto: SHA-256 de los bytes recibidos; la misma foto no se analiza dos veces.
-- usado: última vez que se analizó o retomó; se conservan las más recientes.
-- ─────────────────────────────────────────────────────────────────────────────

CREATE TABLE analisis_foto (
  id_analisis_foto bigint      NOT NULL AUTO_INCREMENT,
  hash_foto        varchar(64) NOT NULL,
  foto             mediumblob  NOT NULL,
  mime             varchar(20) NOT NULL,
  datos            json        NOT NULL,
  modelo           varchar(100) DEFAULT NULL,
  creado           datetime(6) NOT NULL,
  usado            datetime(6) NOT NULL,
  PRIMARY KEY (id_analisis_foto),
  UNIQUE KEY uk_analisis_foto_hash (hash_foto),
  KEY idx_analisis_foto_usado (usado)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
