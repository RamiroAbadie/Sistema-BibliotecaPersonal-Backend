-- ─────────────────────────────────────────────────────────────────────────────
-- V3 — Lista base de géneros
--
-- La carga por foto solo puede elegir géneros de la tabla genero (la IA no
-- inventa géneros nuevos que podrían ser el mismo con otro nombre). Esta lista
-- intenta cubrir los géneros más conocidos de ficción y no ficción; se puede
-- ampliar o editar con /api/generos.
--
-- Idempotente: no duplica un género que ya exista con el mismo nombre (la
-- collation ai_ci ignora mayúsculas y acentos), así que sirve también sobre una
-- base importada de un backup.
-- ─────────────────────────────────────────────────────────────────────────────

CREATE TEMPORARY TABLE genero_base (descripcion varchar(255) NOT NULL)
  DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO genero_base (descripcion) VALUES
  -- Formas literarias
  ('Novela'),
  ('Novela corta'),
  ('Cuentos'),
  ('Microrrelatos'),
  ('Poesía'),
  ('Teatro'),
  ('Ensayo'),
  ('Antología'),
  ('Crónica'),
  ('Fábulas'),
  ('Aforismos'),
  -- Ficción
  ('Literatura contemporánea'),
  ('Clásicos'),
  ('Realismo mágico'),
  ('Literatura fantástica'),
  ('Novela histórica'),
  ('Novela psicológica'),
  ('Novela de formación'),
  ('Novela costumbrista'),
  ('Novela filosófica'),
  ('Novela epistolar'),
  ('Novela social y política'),
  ('Policial'),
  ('Novela negra'),
  ('Misterio'),
  ('Thriller y suspenso'),
  ('Espionaje'),
  ('Ciencia ficción'),
  ('Distopía'),
  ('Ucronía'),
  ('Fantasía'),
  ('Fantasía épica'),
  ('Fantasía urbana'),
  ('Terror'),
  ('Gótico'),
  ('Paranormal'),
  ('Romántica'),
  ('Romántica histórica'),
  ('Erótica'),
  ('Aventura'),
  ('Bélica'),
  ('Western'),
  ('Humor'),
  ('Sátira'),
  ('Mitología y leyendas'),
  ('Literatura LGBTIQ+'),
  ('Literatura de viajes'),
  -- Infantil, juvenil e historieta
  ('Infantil'),
  ('Álbum ilustrado'),
  ('Primeros lectores'),
  ('Juvenil'),
  ('Historieta'),
  ('Manga'),
  ('Novela gráfica'),
  ('Humor gráfico'),
  -- Vida y memoria
  ('Biografía'),
  ('Autobiografía'),
  ('Memorias'),
  ('Diarios y cartas'),
  ('Testimonio'),
  ('True crime'),
  -- Humanidades y sociales
  ('Historia'),
  ('Historia argentina y latinoamericana'),
  ('Historia universal'),
  ('Historia militar'),
  ('Arqueología'),
  ('Filosofía'),
  ('Psicología'),
  ('Psicoanálisis'),
  ('Sociología'),
  ('Antropología'),
  ('Política'),
  ('Feminismo y género'),
  ('Periodismo'),
  ('Derecho'),
  ('Educación y pedagogía'),
  ('Lingüística'),
  ('Crítica y teoría literaria'),
  ('Religión'),
  ('Espiritualidad'),
  ('Esoterismo y astrología'),
  ('Geografía'),
  -- Economía y trabajo
  ('Economía'),
  ('Negocios y empresa'),
  ('Liderazgo y management'),
  ('Marketing'),
  ('Finanzas personales'),
  ('Emprendimiento'),
  -- Ciencia y técnica
  ('Ciencia y divulgación'),
  ('Matemática'),
  ('Física'),
  ('Química'),
  ('Biología'),
  ('Astronomía'),
  ('Ecología y medio ambiente'),
  ('Naturaleza y animales'),
  ('Medicina'),
  ('Tecnología'),
  ('Informática y programación'),
  ('Ingeniería'),
  -- Vida práctica
  ('Autoayuda'),
  ('Desarrollo personal'),
  ('Salud y bienestar'),
  ('Nutrición'),
  ('Sexualidad'),
  ('Crianza y familia'),
  ('Cocina'),
  ('Bebidas y vinos'),
  ('Jardinería'),
  ('Manualidades y hobbies'),
  ('Juegos y pasatiempos'),
  ('Deportes'),
  ('Viajes'),
  ('Guías de viaje'),
  ('Mascotas'),
  -- Arte y cultura
  ('Arte'),
  ('Fotografía'),
  ('Diseño'),
  ('Arquitectura'),
  ('Música'),
  ('Cine y televisión'),
  ('Moda'),
  ('Cultura popular'),
  -- Referencia y estudio
  ('Diccionarios y enciclopedias'),
  ('Idiomas'),
  ('Libros de texto'),
  ('Referencia y manuales');

INSERT INTO genero (descripcion)
SELECT b.descripcion
FROM genero_base b
WHERE NOT EXISTS (SELECT 1 FROM genero g WHERE g.descripcion = b.descripcion);

DROP TEMPORARY TABLE genero_base;
