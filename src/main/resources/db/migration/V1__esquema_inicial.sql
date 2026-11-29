-- ─────────────────────────────────────────────────────────────────────────────
-- V1 — Esquema inicial (línea base)
--
-- Reproduce exactamente el esquema que tenía la base antes de introducir
-- Flyway (el que generaba Hibernate con ddl-auto=update + las tablas creadas a
-- mano). Sirve para dos casos:
--   • Base vacía: Flyway ejecuta este script y luego las migraciones siguientes.
--   • Base existente (importada de un backup): Flyway NO ejecuta este script;
--     la marca como línea base (spring.flyway.baseline-on-migrate=true,
--     baseline-version=1) y aplica solo V2 en adelante.
-- No modificar: cualquier cambio de esquema va en una migración nueva.
-- ─────────────────────────────────────────────────────────────────────────────

CREATE TABLE pais (
  id_pais bigint NOT NULL AUTO_INCREMENT,
  nombre  varchar(255) NOT NULL,
  PRIMARY KEY (id_pais)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE autor (
  id_autor bigint NOT NULL AUTO_INCREMENT,
  nombre   varchar(255) NOT NULL,
  id_pais  bigint NOT NULL,
  sexo     varchar(255) DEFAULT NULL,
  PRIMARY KEY (id_autor),
  KEY fk_autor_pais (id_pais),
  CONSTRAINT fk_autor_pais FOREIGN KEY (id_pais) REFERENCES pais (id_pais) ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE editorial (
  id_editorial bigint NOT NULL AUTO_INCREMENT,
  nombre       varchar(255) NOT NULL,
  id_pais      bigint NOT NULL,
  PRIMARY KEY (id_editorial),
  KEY fk_editorial_pais (id_pais),
  CONSTRAINT fk_editorial_pais FOREIGN KEY (id_pais) REFERENCES pais (id_pais) ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE genero (
  id_genero   bigint NOT NULL AUTO_INCREMENT,
  descripcion varchar(255) NOT NULL,
  PRIMARY KEY (id_genero)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- En el esquema original la PK de ubicacion no es AUTO_INCREMENT: las filas
-- se insertaban a mano con IDs elegidos (110, 111, ...). V2 lo corrige.
CREATE TABLE ubicacion (
  id_ubicacion bigint NOT NULL,
  referencia   varchar(255) NOT NULL,
  PRIMARY KEY (id_ubicacion)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE libro (
  id_libro     bigint NOT NULL AUTO_INCREMENT,
  titulo       varchar(255) NOT NULL,
  id_ubicacion bigint NOT NULL,
  paginas      int DEFAULT NULL,
  PRIMARY KEY (id_libro),
  KEY fk_libro_ubicacion (id_ubicacion),
  CONSTRAINT fk_libro_ubicacion FOREIGN KEY (id_ubicacion) REFERENCES ubicacion (id_ubicacion)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE libro_autor (
  id_libro bigint NOT NULL,
  id_autor bigint NOT NULL,
  PRIMARY KEY (id_libro, id_autor),
  KEY fk_libro_autor_autor (id_autor),
  CONSTRAINT fk_libro_autor_autor FOREIGN KEY (id_autor) REFERENCES autor (id_autor),
  CONSTRAINT fk_libro_autor_libro FOREIGN KEY (id_libro) REFERENCES libro (id_libro)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE libro_editorial (
  id_libro     bigint NOT NULL,
  id_editorial bigint NOT NULL,
  PRIMARY KEY (id_libro, id_editorial),
  KEY fk_libro_editorial_editorial (id_editorial),
  CONSTRAINT fk_libro_editorial_editorial FOREIGN KEY (id_editorial) REFERENCES editorial (id_editorial) ON UPDATE CASCADE,
  CONSTRAINT fk_libro_editorial_libro FOREIGN KEY (id_libro) REFERENCES libro (id_libro)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE libro_genero (
  id_libro  bigint NOT NULL,
  id_genero bigint NOT NULL,
  PRIMARY KEY (id_libro, id_genero),
  KEY fk_libro_genero_genero (id_genero),
  CONSTRAINT fk_libro_genero_genero FOREIGN KEY (id_genero) REFERENCES genero (id_genero) ON UPDATE CASCADE,
  CONSTRAINT fk_libro_genero_libro FOREIGN KEY (id_libro) REFERENCES libro (id_libro)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE usuario (
  id_usuario bigint NOT NULL AUTO_INCREMENT,
  nombre     varchar(255) NOT NULL,
  PRIMARY KEY (id_usuario)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE usuario_libro_leido (
  id_usuario bigint NOT NULL,
  id_libro   bigint NOT NULL,
  KEY FKtjmqf1mybjlnb1f0wqqa1839o (id_libro),
  KEY FK4qflyrlt5wed6dqi4kyo64lnl (id_usuario),
  CONSTRAINT FK4qflyrlt5wed6dqi4kyo64lnl FOREIGN KEY (id_usuario) REFERENCES usuario (id_usuario),
  CONSTRAINT FKtjmqf1mybjlnb1f0wqqa1839o FOREIGN KEY (id_libro) REFERENCES libro (id_libro)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE deseado (
  id_deseado bigint NOT NULL AUTO_INCREMENT,
  autor      varchar(255) DEFAULT NULL,
  titulo     varchar(255) NOT NULL,
  id_usuario bigint DEFAULT NULL,
  PRIMARY KEY (id_deseado),
  KEY FK8tp61v7lsw4mtnctdn6105o5s (id_usuario),
  CONSTRAINT FK8tp61v7lsw4mtnctdn6105o5s FOREIGN KEY (id_usuario) REFERENCES usuario (id_usuario)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
