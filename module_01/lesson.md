# Module 1: From Maven to bazel build

This module is for someone who already works with Maven and IntelliJ and wants to take an existing multi-module project to Bazel. It does not explain how Bazel works inside: it explains what changes in your day to day.

All the evidence was run on 2026-12-26 with Bazel 9.3.1 and `rules_java` 10.0.0 on macOS 26 arm64, on the workspace in `exercise/`, with `--disk_cache=` so that no disk cache hides what is measured. The machine has a JDK 25 (Temurin) installed. The `mvn` commands were run with Maven 3.10.3 and that JDK 25, on a copy of the exercise without the `BUILD.bazel` files. The timings belong to that machine: trust the proportions. Nothing was measured with Gradle, on Linux, or with remote execution.

## 0. Your Maven project today

The exercise is an ordinary Maven project with three modules: `text`, `core` (which uses `text`) and `app` (which uses both).

```
exercise/
├── app/
│   ├── pom.xml
│   └── src/main/java/com/example/app/Main.java
├── core/
│   ├── pom.xml
│   └── src/main/java/com/example/core/Greeter.java
├── pom.xml
└── text/
    ├── pom.xml
    └── src/main/java/com/example/text/Format.java
```

That code is not moved or rewritten. Bazel is added on top.

`Main.java` imports one class from `core` and one from `text`:

```java
import com.example.core.Greeter;
import com.example.text.Format;
```

But `app/pom.xml` declares a single dependency, `core`. `text` arrives because `core` depends on it, and Maven also puts the dependencies of your dependencies on the compile classpath.

Maven does three things for you without being asked:

```
$ mvn compile                                   # discovers the sources of each module and builds the classpath
[INFO] Building text 1.0
[INFO] Compiling 1 source file with javac [debug release 21] to target/classes
[INFO] Building core 1.0
[INFO] Compiling 1 source file with javac [debug release 21] to target/classes
[INFO] Building app 1.0
[INFO] Compiling 1 source file with javac [debug release 21] to target/classes
[INFO] BUILD SUCCESS
$ mvn -version                                  # uses the machine's JDK
Apache Maven 3.10.3
Java version: 25.0.1, vendor: Eclipse Adoptium
```

The `pom.xml` asks for `release 21`, but the compiler that produces it is whichever one each person has installed.

Bazel makes those pieces explicit:

| What Maven inferred | With Bazel |
|---|---|
| Which files make up the module | `srcs`, in `BUILD.bazel` |
| Which modules your code depends on | `deps`, in `BUILD.bazel` |
| Which JDK compiles and runs it | in `.bazelrc` |

In exchange: the same JDK across the team, recompiling only what really changed, and a runnable jar without configuring any plugin.

## 1. Adding Bazel without breaking your workflow

Bazel adds three kinds of file: `MODULE.bazel` and `.bazelrc` at the root, and one `BUILD.bazel` per module. The `.java` and `pom.xml` files are the same.

`MODULE.bazel`:

```starlark
module(name = "bazel_with_java")

bazel_dep(name = "rules_java", version = "10.0.0")
```

In Bazel 9 the Java rules no longer ship inside Bazel: you bring in `rules_java` and load them with `load`.

`.bazelrc`:

```
common --java_language_version=21
common --java_runtime_version=remotejdk_21
common --tool_java_language_version=21
common --tool_java_runtime_version=remotejdk_21
```

The JDK is pinned here, not in `MODULE.bazel`. `remotejdk_21` is a JDK that Bazel downloads. The two `tool_` lines say the same for the build tools.

`core/BUILD.bazel`:

```starlark
load("@rules_java//java:defs.bzl", "java_library")

java_library(
    name = "core",
    srcs = glob(["src/main/java/**/*.java"]),
    visibility = ["//visibility:public"],
    deps = ["//text"],
)
```

`app/BUILD.bazel`:

```starlark
load("@rules_java//java:defs.bzl", "java_binary")

java_binary(
    name = "app",
    srcs = glob(["src/main/java/**/*.java"]),
    main_class = "com.example.app.Main",
    deps = [
        "//core",
        "//text",
    ],
)
```

- A Maven module becomes a target. `glob` picks up the sources from the usual folder: they are not listed one by one.
- `visibility` says which other Bazel packages may depend on the library.
- `deps` of `app` lists the two modules its code uses, not just `core` (section 4).

**Four questions every Java programmer has.**

- *Do I lose IntelliJ?* No. There is a Bazel plugin for IntelliJ (module 4). I did not try it in this module.
- *Do I manage Maven Central jars by hand?* No. They are declared with `rules_jvm_external` and a file of pinned versions (module 2).
- *Do I write every `BUILD.bazel` by hand?* Here yes, once, to understand them. After that it is automated (module 4).
- *Do I delete the `pom.xml` files?* No need. Bazel does not read them: the exercise builds with them present, and they can coexist while the migration lasts.

```
$ bazel run //app -- duke
Hello, Duke.
See you later.
```

`//app` is a label: the package `app` (the directory that has a `BUILD.bazel`) and, inside it, the target `app`. What comes after `--` is for your program.

The proof that the JDK is no longer the machine's:

```
$ java -version
openjdk version "25.0.1" 2025-10-21 LTS
$ bazel run //app -- --jdk
Java 21.0.13.1+2-LTS in <where Bazel keeps its downloads>/Contents/Home
$ bazel --noworkspace_rc run //app -- --jdk          # without the exercise's .bazelrc
Java 25.0.1+8-LTS in /Library/Java/JavaVirtualMachines/temurin-25.jdk/Contents/Home
```

Without the `.bazelrc` lines, the program runs on whatever Java is on the machine. With them, on the 21 that Bazel downloads.

## 2. Your daily workflow

```
$ bazel build //...                  # from scratch, with everything already downloaded
INFO: Elapsed time: 3.430s, Critical Path: 2.23s
INFO: 13 processes: 6 internal, 4 darwin-sandbox, 3 worker.
$ bazel build //...                  # no changes
INFO: Elapsed time: 0.100s, Critical Path: 0.00s
INFO: 1 process: 1 internal.
```

What ran, according to the execution log:

| Action | Target | Time |
|---|---|---|
| `JavaToolchainCompileBootClasspath` | from `rules_java` | 0.87 s |
| `Ijar` | from `rules_java` | 0.35 s |
| `Javac` | `//text` | 0.78 s |
| `Javac` | `//core` | 0.72 s |
| `Javac` | `//app` | 0.65 s |
| `Turbine` | `//text`, `//core` | 0.06 s each |

The three compilations run in a *worker*: a compiler that stays alive between actions. `Turbine` extracts the interface of each library (section 3).

The very first time, with the downloads of `rules_java` and the JDK, depends on the network.

**From clean, you pay for everything again.**

```
$ bazel clean && bazel build //...
INFO: Elapsed time: 3.233s, Critical Path: 2.08s
INFO: 13 processes: 6 internal, 4 darwin-sandbox, 3 worker.
```

Here it is three seconds because it is three classes. That cost grows with the project and repeats on every clean machine: a new branch, a continuous integration container. Module 5 comes back to this number.

The result is in `bazel-bin/app/`: `app` is a launcher script and `app.jar` carries only the classes of `app`. `bazel cquery //app --output=files` gives the paths.

## 3. Changing a body does not recompile the rest

The most common change: touching the body of a method without touching its signature. Here, the text `"Hello, "` in `Greeter.greet`, in `core`.

With Maven:

```
$ mvn compile
[INFO] Building text 1.0
[INFO] Nothing to compile - all classes are up to date.
[INFO] Building core 1.0
[INFO] Recompiling the module because of changed source code.
[INFO] Building app 1.0
[INFO] Recompiling the module because of changed dependency.
```

`app` is recompiled even though nothing it can see changed. Maven does not tell a signature from a body.

With Bazel, the same change:

```
$ bazel build //app
INFO: Elapsed time: 0.167s, Critical Path: 0.08s
INFO: 4 processes: 1 action cache hit, 2 internal, 1 darwin-sandbox, 1 worker.
```

Two actions run: `Javac` for `//core` (the `1 worker`) and `Turbine` for `//core` (the `1 darwin-sandbox`), which extracts its interface: the signatures, without the bodies. `app` is compiled against that interface jar, not against the full jar. Since the interface came out identical, the compilation of `app` does not run: it is the `1 action cache hit`.

If the signature changes (for example, by adding a `String... extra` parameter):

```
$ bazel build //app
INFO: 5 processes: 2 internal, 1 darwin-sandbox, 2 worker.
```

Two compilations: `core` and `app`.

With three modules the difference is one compilation. The rule is what matters: Bazel recompiles whoever depends on you only when what that code can see has changed.

## 4. Strict dependencies

With Maven, `app` compiled without declaring `text`. With Bazel, if `app` declares only `//core`:

```
$ bazel build //app
app/src/main/java/com/example/app/Main.java:14: error: [strict] Using type com.example.text.Format from an indirect dependency (TOOL_INFO: "//text"). See command below **
        System.out.println(Format.capitalize("see you later."));
                           ^
 ** Please add the following dependencies:
  //text to //app
 ** You can use the following buildozer command:
buildozer 'add deps //text' //app
```

The error brings the fix. I did not run the `buildozer` command; the fix was made by hand, adding `"//text"` to `deps`.

Why so demanding: with the transitive classpath, the day `core` stops using `text`, `app` stops compiling without anyone having touched it. With strict dependencies, every module declares what its code uses, and what `core` does inside stops affecting you.

## 5. A runnable jar without plugins

With Maven:

```
$ mvn package
$ java -jar app/target/app-1.0.jar duke
no main manifest attribute, in app/target/app-1.0.jar
$ unzip -l app/target/app-1.0.jar | grep class
     1629  02-01-1980 00:00   com/example/app/Main.class
```

The jar of `app` declares no main class and carries only the class of `app`. A runnable jar with everything inside asks for a plugin to be configured (`maven-shade-plugin`, `maven-assembly-plugin`).

With Bazel, every `java_binary` has one more target without writing anything: its name followed by `_deploy.jar`.

```
$ bazel build //app:app_deploy.jar
  bazel-bin/app/app_deploy.jar
$ unzip -l bazel-bin/app/app_deploy.jar | grep -c class
3
$ java -jar bazel-bin/app/app_deploy.jar duke
Hello, Duke.
See you later.
```

A single jar with `Main-Class: com.example.app.Main` in the manifest and the classes of the three modules. It does not carry the JDK: `java -jar` uses whichever one is on the machine where it runs.

## 6. Quick guide: from Maven to Bazel

| Task | With Maven | With Bazel |
|---|---|---|
| Build everything | `mvn compile` | `bazel build //...` |
| Build one module and what it needs | `mvn compile -pl app -am` | `bazel build //app` |
| Run with arguments | (a plugin or `java -cp`) | `bazel run //app -- duke` |
| Runnable jar | `mvn package` and a plugin | `bazel build //app:app_deploy.jar` |
| Java version | `maven.compiler.release` | `--java_language_version`, `--java_runtime_version` |
| List modules or targets | `<modules>` in the `pom.xml` | `bazel query //...` |

## 7. What you take with you, and what comes next

- Your Java code did not change: Bazel was added on top.
- The JDK is the same on every machine.
- Changing a body does not recompile whoever depends on it.
- Every module declares what it uses.
- The runnable jar comes included.

Module 2 covers Maven Central dependencies: `rules_jvm_external` and pinned versions.

This course teaches how to use `rules_java`. How Bazel works inside (what an action is, what the action cache is, why an identical interface cuts recompilation short) is in the "Bazel Uncovered" series, on the same channel.

## 8. Questions

1. `app/pom.xml` declares only `core` and `Main.java` uses a class from `text`. Why does it compile with Maven? Which change in `core` would break `app` without touching it?
2. You remove `"//text"` from `deps` in `app/BUILD.bazel`. What message do you expect, which tool does it come from, and what does it propose?
3. You change the text of a `return` in `Greeter.java`. With the `processes` line of section 3, say which actions ran and which one did not. What would you have to change for `app` to be recompiled?
4. A colleague has Java 17 installed and you have Java 25. Which JDK does `bazel run //app` use on each machine, and which lines of which file decide it? What would happen without them?
5. Your pipeline starts every time in a clean container. With section 2, which part of the work is repeated on every run?
6. You need to deliver a single file that runs with `java -jar`. Which target do you build and what does it carry inside? What does it not carry?
7. Your team uses IntelliJ and has forty Maven Central dependencies. Of the four questions in section 1, which ones are settled in this module with evidence and which are promises of later modules?
