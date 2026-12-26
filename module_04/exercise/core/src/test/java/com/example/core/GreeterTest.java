package com.example.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GreeterTest {
    @Test
    void greetsWithTheCapitalizedName() {
        assertEquals("Hello, Duke.", Greeter.greet("duke"));
    }

    @Test
    void greetsAPerson() {
        assertEquals("Hello, Duke.", Greeter.greet(new Person("duke")));
    }
}
