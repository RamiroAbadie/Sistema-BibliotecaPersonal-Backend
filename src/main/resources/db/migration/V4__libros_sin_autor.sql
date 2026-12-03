-- ─────────────────────────────────────────────────────────────────────────────
-- V4 — Libros sin autor
--
-- Antes, un libro sin autor (anónimo, institucional, obra colectiva) se
-- vinculaba a un autor comodín «Sin autor» (país «-», sexo NULL) cargado a mano.
-- Ahora un libro sin autor es simplemente un libro sin filas en libro_autor
-- (LibroRequest.sinAutor), así ese registro falso no aparece en el catálogo de
-- autores ni en conteos por sexo o país.
--
-- Se busca por nombre y no por ID: la collation ai_ci ignora mayúsculas y
-- acentos. En una base que no lo tiene no hace nada.
-- El país «-» se deja: lo sigue usando la editorial comodín «Sin editorial».
-- ─────────────────────────────────────────────────────────────────────────────

DELETE la FROM libro_autor la
  JOIN autor a ON a.id_autor = la.id_autor
 WHERE TRIM(a.nombre) = 'Sin autor';

DELETE FROM autor WHERE TRIM(nombre) = 'Sin autor';
