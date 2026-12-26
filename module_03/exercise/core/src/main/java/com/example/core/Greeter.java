package com.example.core;

import com.example.text.Format;

public final class Greeter {
    private Greeter() {}

    public static String greet(String name) {
        return "Hello, " + Format.capitalize(name) + ".";
    }
}
