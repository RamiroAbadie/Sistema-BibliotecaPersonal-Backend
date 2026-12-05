-- ─────────────────────────────────────────────────────────────────────────────
-- V11 — El orden de los libros dentro de cada estante
--
-- libro.posicion = el lugar del libro en su estante habitual, de izquierda a
-- derecha (en una mesa o una pila, de abajo hacia arriba). NULL = sin lugar:
-- ordenar es opcional, y esos libros se muestran después de los ordenados,
-- por título. Los números no tienen que ser consecutivos: solo importa el
-- orden (al guardar el orden de un estante se renumeran 1..n).
--
-- Un libro afuera conserva su lugar (se ve su hueco). Al pasar a otro estante
-- queda sin lugar en el nuevo.
--
-- No toca datos existentes: todos los libros arrancan sin lugar.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE libro ADD COLUMN posicion int DEFAULT NULL;
