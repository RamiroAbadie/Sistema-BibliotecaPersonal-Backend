-- ─────────────────────────────────────────────────────────────────────────────
-- V2 — Bibliotecas y estantes modelados en la base
--
-- Antes: ubicacion.referencia era un string con formato convenido
-- ("BR1->Estante 2") y el frontend tenía hardcodeado qué mueble es cada
-- prefijo y cuántos estantes tiene. Una referencia con otro formato hacía
-- desaparecer libros de la pantalla en silencio y, con una base vacía, no había
-- forma de crear ubicaciones desde la app.
--
-- Ahora: tabla biblioteca (el mueble) + ubicacion = (biblioteca, número de
-- estante). Los IDs de ubicacion existentes se conservan, así que los libros
-- no se tocan.
--
-- Se ejecuta tanto sobre una base vacía (después de V1) como sobre una base
-- importada de un backup. Hacer un backup antes de migrar (ver README).
-- ─────────────────────────────────────────────────────────────────────────────

CREATE TABLE biblioteca (
  id_biblioteca bigint       NOT NULL AUTO_INCREMENT,
  nombre        varchar(100) NOT NULL,
  -- Prefijo que usaba la referencia original (BR1, BPOficina, ...). Solo
  -- informativo, para rastrear de dónde salió cada mueble en la migración.
  codigo        varchar(255) DEFAULT NULL,
  orden         int          NOT NULL DEFAULT 0,
  PRIMARY KEY (id_biblioteca),
  UNIQUE KEY uk_biblioteca_codigo (codigo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 1) Un mueble por cada prefijo distinto. Una referencia sin "->" se toma
--    entera como nombre de mueble (no se pierde nada).
--    Los nombres de los muebles conocidos salen del antiguo libraryConfig.js.
INSERT INTO biblioteca (codigo, nombre, orden)
SELECT p.codigo,
       CASE p.codigo
         WHEN 'BR1'        THEN 'Ramiro #1'
         WHEN 'BR2'        THEN 'Ramiro #2'
         WHEN 'BPOficina'  THEN 'Oficina'
         WHEN 'BPEscalera' THEN 'Oficina · escalera'
         ELSE LEFT(p.codigo, 100)
       END,
       CASE p.codigo
         WHEN 'BR1'        THEN 1
         WHEN 'BR2'        THEN 2
         WHEN 'BPOficina'  THEN 3
         WHEN 'BPEscalera' THEN 4
         ELSE 100
       END
FROM (
  SELECT DISTINCT TRIM(IF(LOCATE('->', referencia) > 0,
                          SUBSTRING_INDEX(referencia, '->', 1),
                          referencia)) AS codigo
  FROM ubicacion
) p;

-- 2) Cada ubicación apunta a su mueble y toma el número de "Estante N".
ALTER TABLE ubicacion
  ADD COLUMN id_biblioteca bigint DEFAULT NULL,
  ADD COLUMN estante       int    DEFAULT NULL;

UPDATE ubicacion u
JOIN biblioteca b
  ON b.codigo = TRIM(IF(LOCATE('->', u.referencia) > 0,
                        SUBSTRING_INDEX(u.referencia, '->', 1),
                        u.referencia))
SET u.id_biblioteca = b.id_biblioteca,
    u.estante = IF(LOCATE('->', u.referencia) > 0
                     AND REGEXP_LIKE(SUBSTRING_INDEX(u.referencia, '->', -1), '[0-9]+'),
                   CAST(REGEXP_SUBSTR(SUBSTRING_INDEX(u.referencia, '->', -1), '[0-9]+') AS UNSIGNED),
                   NULL);

-- 3) Referencias sin número de estante, o dos filas con el mismo número en el
--    mismo mueble: se renumeran a continuación del último estante del mueble
--    (así nunca se fusionan ubicaciones distintas).
UPDATE ubicacion u
JOIN (
  SELECT id_ubicacion,
         ROW_NUMBER() OVER (PARTITION BY id_biblioteca, estante ORDER BY id_ubicacion) AS rn
  FROM ubicacion
) d ON d.id_ubicacion = u.id_ubicacion
SET u.estante = NULL
WHERE d.rn > 1;

UPDATE ubicacion u
JOIN (
  SELECT x.id_ubicacion,
         m.max_estante + ROW_NUMBER() OVER (PARTITION BY x.id_biblioteca ORDER BY x.id_ubicacion) AS nuevo
  FROM ubicacion x
  JOIN (SELECT id_biblioteca, COALESCE(MAX(estante), 0) AS max_estante
        FROM ubicacion GROUP BY id_biblioteca) m
    ON m.id_biblioteca = x.id_biblioteca
  WHERE x.estante IS NULL
) n ON n.id_ubicacion = u.id_ubicacion
SET u.estante = n.nuevo;

-- 4) Restricciones definitivas. Se habilita AUTO_INCREMENT en la PK para poder
--    crear estantes desde la app (la columna está referenciada por libro, por
--    eso se desactivan las FK solo durante este ALTER; no cambia el tipo).
SET FOREIGN_KEY_CHECKS = 0;
ALTER TABLE ubicacion
  MODIFY id_ubicacion  bigint NOT NULL AUTO_INCREMENT,
  MODIFY id_biblioteca bigint NOT NULL,
  MODIFY estante       int    NOT NULL,
  DROP COLUMN referencia,
  ADD CONSTRAINT uk_ubicacion_biblioteca_estante UNIQUE (id_biblioteca, estante),
  ADD CONSTRAINT fk_ubicacion_biblioteca FOREIGN KEY (id_biblioteca) REFERENCES biblioteca (id_biblioteca);
SET FOREIGN_KEY_CHECKS = 1;

-- 5) Alta idempotente: el frontend manda un identificador por cada borrador.
--    Si el mismo guardado llega dos veces (doble toque, reintento tras un
--    corte de red) se devuelve el libro ya creado en lugar de duplicarlo.
ALTER TABLE libro
  ADD COLUMN client_request_id varchar(64) DEFAULT NULL,
  ADD CONSTRAINT uk_libro_client_request UNIQUE (client_request_id);

-- 6) usuario_libro_leido no tenía PK: se eliminan duplicados y se agrega.
CREATE TEMPORARY TABLE tmp_leidos AS
  SELECT DISTINCT id_usuario, id_libro FROM usuario_libro_leido;
DELETE FROM usuario_libro_leido;
INSERT INTO usuario_libro_leido (id_usuario, id_libro)
  SELECT id_usuario, id_libro FROM tmp_leidos;
DROP TEMPORARY TABLE tmp_leidos;
ALTER TABLE usuario_libro_leido ADD PRIMARY KEY (id_usuario, id_libro);
