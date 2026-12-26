package com.example.core;

import com.example.text.Format;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public final class Greeter {
    private Greeter() {}

    public static String greet(String name) {
        return greeting() + ", " + Format.capitalize(name) + ".";
    }

    public static String greet(Person person) {
        return greet(person.getName());
    }

    private static String greeting() {
        Properties properties = new Properties();
        try (InputStream input = Greeter.class.getResourceAsStream("/greetings.properties")) {
            properties.load(input);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return properties.getProperty("greeting");
    }
}
