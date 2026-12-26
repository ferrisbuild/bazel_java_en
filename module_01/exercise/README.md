# Module 1 Exercise

A three-module Maven project with Bazel added on top: Bazel 9.3.1 and `rules_java` 10.0.0. You do not need a JDK installed for the Bazel commands: it downloads the 21 that `.bazelrc` asks for. The `pom.xml` files are still there and Bazel does not read them.

```
MODULE.bazel            rules_java
.bazelrc                the Java version
pom.xml                 the usual Maven project
text/                   java_library with no dependencies
core/                   java_library that depends on text
app/                    java_binary that uses core and text
```

## Tasks

Before each command, write down what you expect to see. Then run it.

1. **Build and run.** `bazel run //app -- YourName`. Then `bazel build //...` twice in a row and compare the `Elapsed time` and `processes` lines.
2. **Which JDK runs.** `java -version` (if you have Java installed) and `bazel run //app -- --jdk`. Repeat the second one with `bazel --noworkspace_rc run //app -- --jdk`: what changed, and why?
3. **From clean.** `bazel clean && bazel build //...`. How much do you pay again? Write the number down: module 5 comes back to it.
4. **Change a body.** In `core/src/main/java/com/example/core/Greeter.java`, change the text `"Hello, "` and run `bazel build //app`. Read the `processes` line: how many compilations were there?
5. **Change a signature.** Add a `String... extra` parameter to `greet` and repeat. Which number changed? Undo both changes.
6. **Indirect dependency.** Remove `"//text"` from `deps` in `app/BUILD.bazel` and build `//app`. Read the whole error, including the `buildozer` command it proposes. Restore the line.
7. **The runnable jar.** `bazel build //app:app_deploy.jar`, `unzip -l bazel-bin/app/app_deploy.jar` and `java -jar bazel-bin/app/app_deploy.jar YourName`.
8. **Where it ends up.** `ls bazel-bin/app/` and `file bazel-bin/app/app`. What is `app` and what is `app.jar`? Ask for the paths with `bazel cquery //app --output=files`.
9. **With Maven, if you have it.** Copy the exercise to another directory, delete the `BUILD.bazel` files and run `mvn compile`. Repeat tasks 4 and 6 there: which modules does it recompile after changing a body? Does `app` compile without declaring `text` in its `pom.xml`? Then `mvn package` and `java -jar app/target/app-1.0.jar`.
10. Add a fourth module `farewell` with a `java_library` that uses `//text`, and use it from `app`. Write its `BUILD.bazel` by hand.
