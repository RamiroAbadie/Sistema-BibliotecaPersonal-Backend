package com.MiBiblioteca.biblioteca.entity.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/**
 * Un libro tiene al menos un autor, o está marcado como sin autor (y entonces
 * no tiene ninguno). El error se informa en el campo {@code autores}, junto
 * con los demás errores de validación del request.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = AutoresOSinAutor.Validador.class)
public @interface AutoresOSinAutor {

    String SIN_AUTORES = "Agregá al menos un autor o marcá el libro como sin autor";
    String AUTORES_Y_SIN_AUTOR = "Marcaste el libro como sin autor: quitá los autores o desmarcá la opción";

    String message() default SIN_AUTORES;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<AutoresOSinAutor, LibroRequest> {
        @Override
        public boolean isValid(LibroRequest req, ConstraintValidatorContext ctx) {
            if (req == null) return true;
            boolean hayAutores = req.getAutores() != null && !req.getAutores().isEmpty();
            if (hayAutores != req.isSinAutor()) return true;

            ctx.disableDefaultConstraintViolation();
            ctx.buildConstraintViolationWithTemplate(hayAutores ? AUTORES_Y_SIN_AUTOR : SIN_AUTORES)
                    .addPropertyNode("autores")
                    .addConstraintViolation();
            return false;
        }
    }
}
