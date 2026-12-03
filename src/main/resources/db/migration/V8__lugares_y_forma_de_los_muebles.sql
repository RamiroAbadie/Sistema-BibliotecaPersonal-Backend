-- ─────────────────────────────────────────────────────────────────────────────
-- V8 — Otros lugares (mesas, cajas, pilas) y la forma real de cada mueble
--
-- 1) biblioteca pasa a ser cualquier lugar donde se guardan libros:
--    tipo = BIBLIOTECA (estantería), MESA (mesa, escritorio, mesa de luz),
--    CAJA (caja, cajón, canasto) o PILA (en el piso, un sillón...). El tipo
--    cambia el dibujo y cómo se llama cada parte (estante, nivel, caja, pila).
--    color = el color del mueble (#RRGGBB); NULL usa la madera del tema.
--
-- 2) ubicacion (cada estante) se ubica en una grilla, para dibujar muebles
--    que no son una columna de estantes iguales: cubos, escaleras, estantes
--    partidos o más altos. columna cuenta desde la izquierda y fila desde
--    abajo (como el número de estante: el 1 es el de abajo). ancho y alto se
--    miden en celdas. nombre (opcional) reemplaza a «Estante N» y color
--    (opcional) pinta el fondo de ese estante.
--
--    Los estantes existentes quedan como estaban: una columna, de abajo hacia
--    arriba en el orden de su número, dos celdas de ancho.
--
-- 3) evento_libro guarda también cómo se llamaba el estante en ese momento
--    («Estante 2», «Nivel de abajo»...). NULL = el lugar tenía una sola
--    superficie y alcanza con su nombre. Los eventos anteriores eran todos de
--    estanterías: se completan con «Estante N».
--
-- No mueve libros ni cambia IDs.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE biblioteca
  ADD COLUMN tipo  varchar(20) NOT NULL DEFAULT 'BIBLIOTECA',
  ADD COLUMN color varchar(7)  DEFAULT NULL,
  ADD CONSTRAINT ck_biblioteca_tipo CHECK (tipo IN ('BIBLIOTECA', 'MESA', 'CAJA', 'PILA'));

ALTER TABLE ubicacion
  ADD COLUMN columna int         NOT NULL DEFAULT 0,
  ADD COLUMN fila    int         NOT NULL DEFAULT 0,
  ADD COLUMN ancho   int         NOT NULL DEFAULT 2,
  ADD COLUMN alto    int         NOT NULL DEFAULT 1,
  ADD COLUMN nombre  varchar(40) DEFAULT NULL,
  ADD COLUMN color   varchar(7)  DEFAULT NULL;

-- Una columna de estantes, sin huecos aunque falte algún número
UPDATE ubicacion u
JOIN (
  SELECT id_ubicacion,
         ROW_NUMBER() OVER (PARTITION BY id_biblioteca ORDER BY estante) - 1 AS f
  FROM ubicacion
) n ON n.id_ubicacion = u.id_ubicacion
SET u.fila = n.f;

ALTER TABLE ubicacion
  ADD CONSTRAINT ck_ubicacion_grilla CHECK (columna >= 0 AND fila >= 0 AND ancho >= 1 AND alto >= 1);

ALTER TABLE evento_libro
  ADD COLUMN origen_etiqueta  varchar(60) DEFAULT NULL,
  ADD COLUMN destino_etiqueta varchar(60) DEFAULT NULL;

UPDATE evento_libro SET origen_etiqueta = CONCAT('Estante ', origen_estante) WHERE origen_estante IS NOT NULL;
UPDATE evento_libro SET destino_etiqueta = CONCAT('Estante ', destino_estante) WHERE destino_estante IS NOT NULL;
