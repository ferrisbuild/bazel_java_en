# Module 4: What Maven did on its own

Some things work with Maven without you thinking about them: the files in `src/main/resources` reach the jar, Lombok generates code, your IDE debugs. This module moves them to Bazel, one by one, with the error you will see if you forget any of them.

All the evidence was run on 2026-12-28 with Bazel 9.3.1, `rules_java` 10.0.0, `rules_jvm_external` 7.3, `contrib_rules_jvm` 0.35.0, JUnit 5.14.5 and Lombok 1.18.48 on macOS 26 arm64, on the `exercise/` workspace. The `mvn` commands were run with Maven 3.10.3 on a copy without the Bazel files; `jdb` is the one in the machine's JDK 25.

**Not measured in this module: IntelliJ.** The machine where it was written does not have IntelliJ installed, so navigation and debugging from the IDE with the Bazel plugin were not checked. Section 3 measures what is underneath (the debug port), which is what any IDE connects to.

## 0. What the project uses today

`core` reads a file from the classpath:

```java
try (InputStream input = Greeter.class.getResourceAsStream("/greetings.properties")) {
    properties.load(input);
}
```

and has a class with Lombok:

```java
@Value
public class Person {
    String name;
}
```

In `core/pom.xml`, Lombok is a `provided` dependency and an `annotationProcessorPaths` entry of the `maven-compiler-plugin`. (On the Spanish version of this project, with the machine's JDK 25 and without that second part, Maven did not run the processor either: `cannot find symbol`.)

```
$ mvn test
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0   (FormatTest)
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0   (GreeterTest)
[INFO] BUILD SUCCESS
```

## 1. Resources

With the `BUILD.bazel` from module 3, which only names the `.java` files:

```
$ bazel build //...
INFO: Build completed successfully

$ bazel run //app -- duke
Exception in thread "main" java.lang.NullPointerException: inStream parameter is null
	at java.base/java.util.Properties.load(Properties.java:408)
	at com.example.core.Greeter.greeting(Greeter.java:22)
```

It compiles, and fails at run time: the file is not in the jar. The test catches it:

```
$ bazel test //...
//text:FormatTest    (cached) PASSED in 0.7s
//core:GreeterTest            FAILED in 0.4s
```

**Correct pattern.**

```starlark
java_library(
    name = "core",
    srcs = glob(["src/main/java/**/*.java"]),
    resources = glob(["src/main/resources/**"]),
    ...
)
```

```
$ unzip -l bazel-bin/core/libcore.jar | grep properties
       15  01-01-2010 00:00   greetings.properties
```

`rules_java` recognizes the `src/main/resources` prefix and leaves the file at the root of the jar, just like Maven.

## 2. Annotation processors (Lombok)

Three states, three results:

**a) Lombok only in `deps`.** Bazel does not run an annotation processor that nobody declared:

```
$ bazel build //core
core/src/main/java/com/example/core/Greeter.java:16: error: cannot find symbol
  symbol:   method getName()
```

**b) With `java_plugin`.**

```starlark
java_plugin(
    name = "lombok",
    processor_class = "lombok.launch.AnnotationProcessorHider$AnnotationProcessor",
    deps = ["@maven//:org_projectlombok_lombok"],
)

java_library(
    name = "core",
    plugins = [":lombok"],
    deps = [
        "//text",
        "@maven//:org_projectlombok_lombok",
    ],
    ...
)
```

`//core` compiles. But whoever depends on `core` does not see what Lombok generated:

```
$ bazel test //...
core/src/test/java/com/example/core/GreeterTest.java:15: error: constructor Person in class Person cannot be applied to given types;
  required: no arguments
  found:    String
```

To go faster, Bazel compiles the dependents against a summary of `core` (header compilation), and that summary is made without running the processor.

**c) With `generates_api = True` on the `java_plugin`**, which is what the documentation indicates for processors that generate API:

```
<>: error: Turbine is not currently supported by lombok.
```

**Correct pattern (the one that measures well today).** The `java_plugin` from (b) and, in `.bazelrc`:

```
build --nojava_header_compilation
```

```
$ bazel test //...
//core:GreeterTest            PASSED in 0.4s
```

Cost: without header compilation, a change in the body of a method of `core` can recompile whoever depends on it. Not measured in this module. A processor that does not modify existing classes (the ones that generate new classes) does not need this line; not measured either.

## 3. Debugging

The launcher that Bazel generates for a `java_binary` accepts `--debug`:

```
$ bazel run //app -- --debug duke
Listening for transport dt_socket at address: 5005
```

The virtual machine waits. Any Java debugger connects to that port; with the one in the JDK:

```
$ jdb -attach 5005
> stop in com.example.core.Greeter.greet(java.lang.String)
> cont
Breakpoint hit: "thread=main", com.example.core.Greeter.greet(), line=12 bci=0
main[1] where
  [1] com.example.core.Greeter.greet (Greeter.java:12)
  [2] com.example.app.Main.main (Main.java:11)
main[1] locals
Method arguments:
name = "duke"
```

**Measured trap: the overloaded method.** `greet` has two versions (`String` and `Person`). With `stop in com.example.core.Greeter.greet`, without the argument, jdb answers `Method greet is overloaded; specify arguments` and stops somewhere else.

For a test:

```
$ bazel test //core:GreeterTest --java_debug
Listening for transport dt_socket at address: 5005
...
Breakpoint hit: "thread=main", com.example.core.Greeter.greet(), line=12 bci=0
  [1] com.example.core.Greeter.greet (Greeter.java:12)
  [2] com.example.core.GreeterTest.greetsWithTheCapitalizedName (GreeterTest.java:10)
```

Careful: `--java_debug` belongs to `bazel test`. With `bazel run --java_debug //app` the program ran without waiting for anyone.

## 4. New classes, new dependencies

**A new class does not touch the `BUILD` file.** `glob(["src/main/java/**/*.java"])` picks up whatever is there:

```
$ # new: text/src/main/java/com/example/text/Uppercase.java
$ bazel build //text
INFO: 2 processes: 1 internal, 1 worker.
$ unzip -l bazel-bin/text/libtext.jar | grep -c Uppercase
1
```

**A new dependency is declared** (module 2). If it is missing:

```
$ bazel build //app
app/src/main/java/com/example/app/Main.java:5: error: package com.google.common.base does not exist
```

**And generating the `BUILD` files with Gazelle, as in Go?** There is a Gazelle extension for Java in `contrib_rules_jvm`. It was tried on the Spanish version of this exercise, which has the same structure (`contrib_rules_jvm` 0.35.0, Gazelle 0.55.0, `rules_go` 0.66.0, Go 1.27.3); it was not repeated on the English one:

- First run: 115 s and 1627 processes (it compiles Gazelle, protobuf and more).
- It proposes one `BUILD.bazel` per Java package directory (`core/src/main/java/com/.../core/BUILD.bazel`), not one per Maven module, with `java_test_suite` for the tests and a separate target for the resources.
- It could not read the `maven_install.json` of `rules_jvm_external` 7.3 (`not loading maven dependencies … unknown version`), so it resolved no external import and ended with `the java extension encountered errors that will create invalid build files`.

With these versions, today it does not work for this project. One `BUILD.bazel` per Maven module with `glob` is touched only when the dependencies change, and the compiler says which one is missing.

## 5. Your daily workflow

```
$ bazel test //...
INFO: Elapsed time: 0.085s, Critical Path: 0.00s
Executed 0 out of 2 tests: 2 tests pass.

$ bazel clean && bazel test //...
INFO: Elapsed time: 7.827s, Critical Path: 5.68s
INFO: 141 processes: 47 internal, 79 darwin-sandbox, 15 worker.
Executed 2 out of 2 tests: 2 tests pass.
```

From clean, almost 8 s and 141 processes. That is what every clean continuous integration machine pays, on every run. The solution is module 5.

## 6. Quick guide: from Maven to Bazel

| Idea | With Maven | With Bazel |
|---|---|---|
| Resources | by being in `src/main/resources` | `resources = glob(["src/main/resources/**"])` |
| Annotation processor | `annotationProcessorPaths` | `java_plugin` + `plugins` |
| Lombok | the above | the above + `build --nojava_header_compilation` |
| Debugging the program | from the IDE | `bazel run //app -- --debug` and connect to 5005 |
| Debugging a test | from the IDE | `bazel test //core:GreeterTest --java_debug` |
| New class | nothing | nothing (`glob`) |

## 7. What you take with you, and what comes next

- Resources are declared with `resources`; if they are missing, it compiles and fails at run time.
- Lombok needs `java_plugin` and header compilation turned off.
- Any Java debugger connects to the port that `--debug` or `--java_debug` opens.
- A new class does not touch the `BUILD` file; a new dependency does.

Module 5 brings the cache that survives a clean machine.

How Bazel builds the classpath of each compilation is in the "Bazel Uncovered" series, on the same channel.

## 8. Questions

1. `bazel build //...` passes and `bazel run //app` throws `NullPointerException: inStream parameter is null`. What is missing, and in which file?
2. Why is having Lombok in `deps` not enough? What does `java_plugin` declare and what does `plugins` turn on?
3. `//core` compiles with Lombok but `//core:GreeterTest` says `Person` does not have that constructor. What was the test compiled against?
4. What error does Lombok give with `generates_api = True`, and which `.bazelrc` line leaves the project working?
5. What is the difference between `bazel run //app -- --debug` and `bazel test … --java_debug`? What happens with `bazel run --java_debug //app`?
6. You add `Uppercase.java` to `text`. What do you touch in `text/BUILD.bazel`? And if that class uses Guava?
7. Why did Gazelle for Java not resolve the external imports?
8. Why does `stop in com.example.core.Greeter.greet` not set the breakpoint, and how do you write it?
