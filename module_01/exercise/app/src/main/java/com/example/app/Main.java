package com.example.app;

import com.example.core.Greeter;
import com.example.text.Format;

public final class Main {
    public static void main(String[] args) {
        String name = args.length > 0 ? args[0] : "world";
        if (name.equals("--jdk")) {
            System.out.println("Java " + Runtime.version() + " in " + System.getProperty("java.home"));
            return;
        }
        System.out.println(Greeter.greet(name));
        System.out.println(Format.capitalize("see you later."));
    }
}
