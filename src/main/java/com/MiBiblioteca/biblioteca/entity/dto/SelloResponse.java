package com.MiBiblioteca.biblioteca.entity.dto;

/** El sello de la biblioteca; {@code direccion} null = usar la del navegador. */
public record SelloResponse(String nombre, String lema, String logo, String iniciales, String tinta, String direccion) { }
