-- ─────────────────────────────────────────────────────────────────────────────
-- V13 — Carga de varias fotos: qué análisis ya se convirtieron en libro
--
-- Con varias fotos analizándose a la vez, el historial funciona como una cola
-- de libros por revisar. analisis_foto.id_libro = el libro que se guardó a
-- partir de ese análisis (NULL = todavía pendiente de cargar). Si el libro se
-- borra, el análisis vuelve a quedar pendiente.
--
-- Al podar el historial se borran primero los ya cargados: un análisis
-- pendiente ya se pagó y todavía no se usó.
--
-- No toca datos existentes: todo lo analizado antes queda como pendiente.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE analisis_foto
  ADD COLUMN id_libro bigint DEFAULT NULL,
  ADD CONSTRAINT fk_analisis_foto_libro FOREIGN KEY (id_libro) REFERENCES libro (id_libro) ON DELETE SET NULL;
