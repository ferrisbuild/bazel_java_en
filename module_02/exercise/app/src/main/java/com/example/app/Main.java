package com.example.app;

import com.example.core.Greeter;
import com.example.text.Format;
import com.google.common.base.Splitter;

public final class Main {
    public static void main(String[] args) {
        String names = args.length > 0 ? args[0] : "world";
        for (String name : Splitter.on(',').trimResults().omitEmptyStrings().split(names)) {
            System.out.println(Greeter.greet(name));
        }
        System.out.println(Format.capitalize("see you later."));
    }
}
