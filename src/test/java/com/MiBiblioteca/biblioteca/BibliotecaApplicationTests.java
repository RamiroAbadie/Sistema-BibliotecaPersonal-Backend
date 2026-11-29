package com.MiBiblioteca.biblioteca;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.MiBiblioteca.biblioteca.support.IntegrationTestBase;

class BibliotecaApplicationTests extends IntegrationTestBase {

	@Test
	void contextLoads() {
		// Base vacía → Flyway aplicó V1 y V2 y Hibernate validó el esquema
		Integer version = jdbc.queryForObject(
				"select max(cast(version as unsigned)) from flyway_schema_history where success = 1", Integer.class);
		assertThat(version).isGreaterThanOrEqualTo(2);
	}

}
