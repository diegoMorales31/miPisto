package com.mipisto.dto.enablebanking;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** Reads an invalid date as null, so one bad transaction does not make the whole answer unreadable. */
public class LenientDateDeserializer extends ValueDeserializer<LocalDate> {

    @Override
    public LocalDate deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.currentToken() != JsonToken.VALUE_STRING) {
            parser.skipChildren();
            return null;
        }
        try {
            return LocalDate.parse(parser.getString().trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
