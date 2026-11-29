-- Base con el esquema ANTERIOR a Flyway (igual a V1) y sin flyway_schema_history,
-- como queda una base importada de un backup previo a esta versión.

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

-- Tabla residual que trae el backup real (no la usa la app; la migración no debe tocarla)
CREATE TABLE sysdiagrams (
  name varchar(160) NOT NULL, principal_id int NOT NULL, diagram_id int NOT NULL,
  version int DEFAULT NULL, definition longblob, PRIMARY KEY (diagram_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO sysdiagrams VALUES ('Diagram_0',1,1,1,NULL);

-- Datos con la forma del backup real, más casos borde para la migración V2
INSERT INTO pais VALUES (1,'Argentina'),(15,'-');
INSERT INTO autor VALUES (1,'Pablo Giussani',1,'M'),(68,'Sin autor',15,NULL);
INSERT INTO editorial VALUES (1,'Sudamericana',1),(31,'Sin editorial',15);
INSERT INTO genero VALUES (1,'Politica'),(2,'Historia');
INSERT INTO ubicacion VALUES
  (110,'BR1->Estante 1'),
  (111,'BR1->Estante 2'),
  (229,'BPOficina->Estante 10'),
  (210,'BPEscalera->Estante 1'),
  (300,'Mesa de luz'),                -- sin "->": el mueble es la referencia entera
  (301,'BR1->Estante 2'),             -- duplicada: no debe fusionarse con la 111
  (302,'BR2->estante sin numero'),    -- sin número: va después del último de BR2
  (303,' BR2 -> Estante 4');          -- espacios alrededor
INSERT INTO libro VALUES
  (1,'Montoneros, la soberbia armada',111,254),
  (2,'En la referencia duplicada',301,100),
  (3,'En la mesa de luz',300,50),
  (4,'Sin páginas cargadas',110,NULL),
  (5,'En la oficina',229,300);
INSERT INTO libro_autor VALUES (1,1),(2,68),(3,68),(4,1),(5,1);
INSERT INTO libro_genero VALUES (1,1),(1,2),(2,1),(3,2),(4,1),(5,2);
INSERT INTO libro_editorial VALUES (1,1),(2,31),(3,31),(4,1),(5,1);
INSERT INTO usuario VALUES (2,'Ramiro');
INSERT INTO usuario_libro_leido VALUES (2,1),(2,1),(2,3);
