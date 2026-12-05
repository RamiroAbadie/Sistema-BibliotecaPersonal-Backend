-- ─────────────────────────────────────────────────────────────────────────────
-- V12 — Espacios entre tandas de libros dentro de un estante
--
-- libro.espacio_antes = hay un espacio vacío antes de este libro en su
-- estante: ahí empieza una tanda nueva (a veces los libros se ordenan en
-- grupos, y el espacio ayuda a encontrarlos a simple vista). Solo vale para
-- libros con lugar (posicion no NULL) que no son el primero del estante.
--
-- Si el primer libro de una tanda se va del estante, el espacio pasa al
-- siguiente: la tanda no se pierde.
--
-- No toca datos existentes: ningún estante tiene espacios.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE libro ADD COLUMN espacio_antes bit(1) NOT NULL DEFAULT b'0';
