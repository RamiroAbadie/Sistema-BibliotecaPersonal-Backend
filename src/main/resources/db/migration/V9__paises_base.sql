-- ─────────────────────────────────────────────────────────────────────────────
-- V9 — Lista base de países
--
-- Los 193 países de la ONU más Palestina, Taiwán, Kosovo, Ciudad del Vaticano
-- y Puerto Rico, con su nombre corto en español. Así el formulario ofrece la
-- lista completa desde el primer libro (autor y editorial necesitan un país) y
-- la carga por foto recibe «Países existentes»: la IA usa exactamente esos
-- nombres y no crea variantes («EE. UU.», «Estados Unidos de América»).
--
-- Idempotente: no duplica un país que ya exista con el mismo nombre (la
-- collation ai_ci ignora mayúsculas y acentos: «Japon» ya es «Japón»), ni toca
-- los IDs existentes, así que sirve también sobre una base importada.
-- ─────────────────────────────────────────────────────────────────────────────

CREATE TEMPORARY TABLE pais_base (nombre varchar(255) NOT NULL)
  DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO pais_base (nombre) VALUES
  -- América
  ('Antigua y Barbuda'), ('Argentina'), ('Bahamas'), ('Barbados'), ('Belice'), ('Bolivia'), ('Brasil'),
  ('Canadá'), ('Chile'), ('Colombia'), ('Costa Rica'), ('Cuba'), ('Dominica'), ('Ecuador'), ('El Salvador'),
  ('Estados Unidos'), ('Granada'), ('Guatemala'), ('Guyana'), ('Haití'), ('Honduras'), ('Jamaica'), ('México'),
  ('Nicaragua'), ('Panamá'), ('Paraguay'), ('Perú'), ('Puerto Rico'), ('República Dominicana'),
  ('San Cristóbal y Nieves'), ('San Vicente y las Granadinas'), ('Santa Lucía'), ('Surinam'),
  ('Trinidad y Tobago'), ('Uruguay'), ('Venezuela'),
  -- Europa
  ('Albania'), ('Alemania'), ('Andorra'), ('Austria'), ('Bélgica'), ('Bielorrusia'), ('Bosnia y Herzegovina'),
  ('Bulgaria'), ('Ciudad del Vaticano'), ('Croacia'), ('Dinamarca'), ('Eslovaquia'), ('Eslovenia'), ('España'),
  ('Estonia'), ('Finlandia'), ('Francia'), ('Grecia'), ('Hungría'), ('Irlanda'), ('Islandia'), ('Italia'),
  ('Kosovo'), ('Letonia'), ('Liechtenstein'), ('Lituania'), ('Luxemburgo'), ('Macedonia del Norte'), ('Malta'),
  ('Moldavia'), ('Mónaco'), ('Montenegro'), ('Noruega'), ('Países Bajos'), ('Polonia'), ('Portugal'),
  ('Reino Unido'), ('República Checa'), ('Rumania'), ('Rusia'), ('San Marino'), ('Serbia'), ('Suecia'),
  ('Suiza'), ('Ucrania'),
  -- Asia
  ('Afganistán'), ('Arabia Saudita'), ('Armenia'), ('Azerbaiyán'), ('Bangladesh'), ('Baréin'), ('Brunéi'),
  ('Bután'), ('Camboya'), ('Catar'), ('China'), ('Chipre'), ('Corea del Norte'), ('Corea del Sur'),
  ('Emiratos Árabes Unidos'), ('Filipinas'), ('Georgia'), ('India'), ('Indonesia'), ('Irak'), ('Irán'),
  ('Israel'), ('Japón'), ('Jordania'), ('Kazajistán'), ('Kirguistán'), ('Kuwait'), ('Laos'), ('Líbano'),
  ('Malasia'), ('Maldivas'), ('Mongolia'), ('Myanmar'), ('Nepal'), ('Omán'), ('Pakistán'), ('Palestina'),
  ('Singapur'), ('Siria'), ('Sri Lanka'), ('Tailandia'), ('Taiwán'), ('Tayikistán'), ('Timor Oriental'),
  ('Turkmenistán'), ('Turquía'), ('Uzbekistán'), ('Vietnam'), ('Yemen'),
  -- África
  ('Angola'), ('Argelia'), ('Benín'), ('Botsuana'), ('Burkina Faso'), ('Burundi'), ('Cabo Verde'), ('Camerún'),
  ('Chad'), ('Comoras'), ('Congo'), ('Costa de Marfil'), ('Egipto'), ('Eritrea'), ('Esuatini'), ('Etiopía'),
  ('Gabón'), ('Gambia'), ('Ghana'), ('Guinea'), ('Guinea-Bisáu'), ('Guinea Ecuatorial'), ('Kenia'), ('Lesoto'),
  ('Liberia'), ('Libia'), ('Madagascar'), ('Malaui'), ('Malí'), ('Marruecos'), ('Mauricio'), ('Mauritania'),
  ('Mozambique'), ('Namibia'), ('Níger'), ('Nigeria'), ('República Centroafricana'),
  ('República Democrática del Congo'), ('Ruanda'), ('Santo Tomé y Príncipe'), ('Senegal'), ('Seychelles'),
  ('Sierra Leona'), ('Somalia'), ('Sudáfrica'), ('Sudán'), ('Sudán del Sur'), ('Tanzania'), ('Togo'),
  ('Túnez'), ('Uganda'), ('Yibuti'), ('Zambia'), ('Zimbabue'),
  -- Oceanía
  ('Australia'), ('Fiyi'), ('Islas Marshall'), ('Islas Salomón'), ('Kiribati'), ('Micronesia'), ('Nauru'),
  ('Nueva Zelanda'), ('Palaos'), ('Papúa Nueva Guinea'), ('Samoa'), ('Tonga'), ('Tuvalu'), ('Vanuatu');

INSERT INTO pais (nombre)
SELECT b.nombre
FROM pais_base b
WHERE NOT EXISTS (SELECT 1 FROM pais p WHERE p.nombre = b.nombre)
ORDER BY b.nombre;

DROP TEMPORARY TABLE pais_base;
