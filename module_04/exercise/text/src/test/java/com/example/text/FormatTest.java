package com.example.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FormatTest {
    @Test
    void capitalizesTheFirstLetter() {
        assertEquals("Duke", Format.capitalize("duke"));
    }

    @Test
    void leavesAloneWhatAlreadyStartsUppercase() {
        assertEquals("Duke", Format.capitalize("Duke"));
    }
}
