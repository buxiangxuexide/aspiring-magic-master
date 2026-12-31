package com.talentatlas.data;

import com.talentatlas.i18n.Phrase;

/** Raised when a talent JSON document cannot be read at all. Carries a localizable reason. */
public final class TalentFormatException extends Exception {
    public final Phrase phrase;

    public TalentFormatException(String key, Object... args) {
        super(key);
        this.phrase = new Phrase(key, args);
    }

    /** English for logs; use {@link #phrase}{@code .resolve()} for UI in the player's language. */
    @Override
    public String getMessage() {
        try {
            return phrase.english();
        } catch (Throwable ignored) {
            return phrase.key;
        }
    }
}
