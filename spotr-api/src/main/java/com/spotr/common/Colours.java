package com.spotr.common;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.Pattern;

/**
 * Four optional colours (PRD-010): main (buttons, chips, active nav) and accent (links, highlights), for the light and
 * dark themes. Stored the same way on gyms (brand), staff and members (personal override). null = not set.
 * Values are always lowercase "#rrggbb"; the database CHECK accepts nothing else.
 * Used both as the stored value and as the request/response body: it has no identity of its own.
 */
@Embeddable
public record Colours(
    @Column(name = "light_main") @Pattern(regexp = Colours.HEX, message = "pick a colour like #1a2b3c") String lightMain,
    @Column(name = "light_accent") @Pattern(regexp = Colours.HEX, message = "pick a colour like #1a2b3c") String lightAccent,
    @Column(name = "dark_main") @Pattern(regexp = Colours.HEX, message = "pick a colour like #1a2b3c") String darkMain,
    @Column(name = "dark_accent") @Pattern(regexp = Colours.HEX, message = "pick a colour like #1a2b3c") String darkAccent) {

    public static final String HEX = "^#[0-9a-f]{6}$";
    public static final Colours NONE = new Colours(null, null, null, null);

    public Colours {
        lightMain = clean(lightMain);
        lightAccent = clean(lightAccent);
        darkMain = clean(darkMain);
        darkAccent = clean(darkAccent);
    }

    /** Blank → not set; "#AABBCC " → "#aabbcc", so the check and the database see one spelling. */
    private static String clean(String v) {
        return v == null || v.isBlank() ? null : v.strip().toLowerCase(java.util.Locale.ROOT);
    }

    /** JPA gives back null when every column is NULL; callers get NONE instead. */
    public static Colours orNone(Colours c) {
        return c == null ? NONE : c;
    }
}
