package tech.kayys.numou.businessclosing.domain;

import java.util.UUID;

public record CalendarId(UUID value) {
    public CalendarId {
        if (value == null) throw new IllegalArgumentException("value is required");
    }
    public static CalendarId newId() { return new CalendarId(UUID.randomUUID()); }
}
