# Module 4 exercise

The project from module 3, with a resource file and Lombok: Bazel 9.3.1, `rules_java` 10.0.0, `rules_jvm_external` 7.3, `contrib_rules_jvm` 0.35.0 and Lombok 1.18.48. You need neither Maven nor a JDK installed for the Bazel commands; for task 6 you need `jdb` (it comes with any JDK) or your IDE.

```
core/src/main/resources/greetings.properties   the resource that Greeter reads
core/src/main/java/.../Person.java             class with Lombok's @Value
core/BUILD.bazel                               resources, java_plugin and plugins
.bazelrc                                       build --nojava_header_compilation
```

## Tasks

Before each command, write down what you expect to see. Then run it.

1. **Run everything.** `bazel test //...` and `bazel run //app -- "your name"`.
2. **Without resources.** Remove the `resources` line from `core/BUILD.bazel`. Does it compile? What happens with `bazel run //app -- duke` and with `bazel test //...`? Restore the line and look for the file with `unzip -l bazel-bin/core/libcore.jar`.
3. **Without the plugin.** Remove `plugins = [":lombok"]` and build `//core`. Read the error and restore.
4. **With header compilation.** Comment out the last line of `.bazelrc` and run `bazel test //...`. Which target fails, the one that uses Lombok or the one that depends on it? Restore.
5. **`generates_api`.** With the `.bazelrc` line commented out, add `generates_api = True` to the `java_plugin` and build. Read the error. Leave everything as it was.
6. **Debug.** In one terminal, `bazel run //app -- --debug duke`. In another, `jdb -attach 5005`, `stop in com.example.core.Greeter.greet(java.lang.String)`, `cont`, `locals`, `cont`. Try it again without `(java.lang.String)` and read what jdb answers. If you use an IDE, connect it to port 5005 as remote debugging.
7. **Debug a test.** `bazel test //core:GreeterTest --java_debug` and connect the same way.
8. **A new class.** Create `text/src/main/java/com/example/text/Uppercase.java` and build `//text` without touching the `BUILD.bazel`. Is it in the jar?
9. **From clean.** `bazel clean && bazel test //...`. Write down the time and the processes line: module 5 starts from there.
