package com.claudecoders.grades.shared.service;

import com.claudecoders.grades.shared.exception.BusinessValidationException;

import java.util.regex.Pattern;

public final class PersonNameValidation {
    private static final Pattern NAME =
            Pattern.compile("\\p{L}[\\p{L}\\p{M}]*(?:[ '\u2019-]+\\p{L}[\\p{L}\\p{M}]*)*");

    private PersonNameValidation() {}

    public static String validate(String value, String field) {
        String name = value == null ? "" : value.trim();
        if (name.length() > 300)
            throw new BusinessValidationException(
                    field, "Los nombres y apellidos no pueden superar los 300 caracteres.");
        if (!NAME.matcher(name).matches())
            throw new BusinessValidationException(
                    field,
                    "Usa letras, espacios, apóstrofes o guiones en los nombres y apellidos.");
        return name;
    }

    public static void validateParts(String firstNames, String lastNames, String prefix) {
        String first = validate(firstNames, prefix + "firstNames");
        String last = validate(lastNames, prefix + "lastNames");
        validate(first + " " + last, prefix + "firstNames");
    }
}
