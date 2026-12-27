package ru.transport.alerts;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

public enum EventType {
    ACCIDENT("ДТП", "accelerometer"),
    HARD_BRAKING("Резкое торможение", "accelerometer"),
    BUTTON("Экстренный вызов", "button"),
    PASSENGER_FALL("Падение пассажира", "camera");

    public final String label;
    public final String defaultSource;
    EventType(String label, String source) {
        this.label = label;
        this.defaultSource = source;
    }
    @JsonValue public String code() { return name().toLowerCase(Locale.ROOT); }
    public static EventType parse(String value) {
        for (var t : values()) if (t.code().equals(value)) return t;
        throw ApiError.bad("Укажите тип события из списка.");
    }
}
