# Module 3: Tests with JUnit 5

The project already has JUnit 5 tests that you run with `mvn test`. This module runs them with Bazel without touching a line of the tests, and shows the difference you notice the most day to day: Bazel does not run a test again if nothing it uses changed.

All the evidence was run on 2026-12-27 with Bazel 9.3.1, `rules_java` 10.0.0, `rules_jvm_external` 7.3, `contrib_rules_jvm` 0.35.0 and JUnit 5.14.5 on macOS 26 arm64, on the `exercise/` workspace and with `--disk_cache=`. The `mvn` commands were run with Maven 3.10.3 (surefire 3.6.1) on a copy of the exercise without the Bazel files. The times are from that machine; what matters is the proportion.

## 0. Your tests today

The tests live where Maven expects them, `src/test/java`:

```java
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
```

In `text/pom.xml` and `core/pom.xml`, JUnit is a dependency with `test` scope:

```xml
<dependency>
  <groupId>org.junit.jupiter</groupId>
  <artifactId>junit-jupiter</artifactId>
  <version>5.14.5</version>
  <scope>test</scope>
</dependency>
```

```
$ mvn test
[INFO] Running com.example.text.FormatTest
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.example.core.GreeterTest
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

## 1. JUnit 5 is one more dependency

In Bazel it comes in the same way as in module 2: the `artifacts` list in `MODULE.bazel`.

```starlark
bazel_dep(name = "contrib_rules_jvm", version = "0.35.0")

maven.install(
    artifacts = [
        "com.google.guava:guava:33.4.0-jre",
        "org.apache.commons:commons-lang3:3.17.0",
        "org.junit.jupiter:junit-jupiter-api:5.14.5",
        "org.junit.jupiter:junit-jupiter-engine:5.14.5",
        "org.junit.platform:junit-platform-launcher:1.14.5",
        "org.junit.platform:junit-platform-reporting:1.14.5",
    ],
    ...
)
```

Two new things:

- **Four artifacts instead of one.** In Maven, `junit-jupiter` is an aggregator artifact and surefire brings the launcher on its own. Here every piece is named: the API your tests compile against, and the engine, the launcher and the reporting, which are needed to run them.
- **`contrib_rules_jvm`.** `rules_java` ships `java_test`, which runs JUnit 4 by default. The rule that knows how to launch JUnit 5 is `java_junit5_test`, from this module.

Since the list changed, you have to pin again (module 2):

```
$ REPIN=1 bazel run @maven//:pin
Successfully pinned resolved artifacts for @maven, …/maven_install.json is now up-to-date.
```

`maven_install.json` now has 18 artifacts: on top of the ones from module 2 come the four you asked for and five transitive ones (`junit-platform-commons`, `junit-platform-engine`, `opentest4j`, `apiguardian-api` and `open-test-reporting-tooling-spi`).

## 2. Declaring a test

A test is one more target in the `BUILD.bazel` of its module:

```starlark
load("@contrib_rules_jvm//java:defs.bzl", "java_junit5_test")

java_junit5_test(
    name = "FormatTest",
    size = "small",
    srcs = ["src/test/java/com/example/text/FormatTest.java"],
    test_class = "com.example.text.FormatTest",
    runtime_deps = [
        "@maven//:org_junit_jupiter_junit_jupiter_engine",
        "@maven//:org_junit_platform_junit_platform_launcher",
        "@maven//:org_junit_platform_junit_platform_reporting",
    ],
    deps = [
        ":text",
        "@maven//:org_junit_jupiter_junit_jupiter_api",
    ],
)
```

| Attribute | What it is | In Maven |
|---|---|---|
| `srcs` | the file of the test | all of `src/test/java` |
| `test_class` | the class that runs | surefire finds them by name |
| `deps` | what the test uses to compile: the code it tests and the JUnit API | `<scope>test</scope>` |
| `runtime_deps` | what is only needed to run it | surefire brings it |
| `size` | how long you expect it to take (`small`: up to 60 s) | does not exist |

```
$ bazel test //...
//core:GreeterTest              PASSED in 0.8s
//text:FormatTest               PASSED in 1.0s
Executed 2 out of 2 tests: 2 tests pass.
```

One line per target, not per method: `FormatTest` has two methods and is a single target.

## 3. When a test fails

Change `"Hello, "` to `"Howdy, "` in `Greeter.java`:

```
$ bazel test //...
//text:FormatTest      (cached) PASSED in 1.0s
//core:GreeterTest              FAILED in 0.3s
Executed 1 out of 2 tests: 1 test passes and 1 fails locally.
```

The detail stays in a file (`bazel-testlogs/core/GreeterTest/test.log`). To see it in the terminal:

```
$ bazel test //... --test_output=errors
==================== Test output for //core:GreeterTest:
Failures: 1
1) greetsWithTheCapitalizedName() (com.example.core.GreeterTest)
org.opentest4j.AssertionFailedError: expected: <Hello, Duke.> but was: <Howdy, Duke.>
```

And to run a single method while you fix it:

```
$ mvn test -pl text -Dtest='FormatTest#capitalizesTheFirstLetter'
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0

$ bazel test //text:FormatTest --test_filter=capitalizesTheFirstLetter
//text:FormatTest               PASSED in 0.3s
Executed 1 out of 1 test: 1 test passes.
```

## 4. What did not change is not tested again

Change one line in `app/.../Main.java`. `app` has no tests.

```
$ mvn test
[INFO] Running com.example.text.FormatTest
[INFO] Running com.example.core.GreeterTest
[INFO] BUILD SUCCESS
```

Maven runs the tests of `text` and `core` again. With Bazel:

```
$ bazel test //...
//core:GreeterTest     (cached) PASSED in 0.8s
//text:FormatTest      (cached) PASSED in 1.0s
Executed 0 out of 2 tests: 2 tests pass.
```

Zero out of two. No test depends on `app`, so their previous result still holds.

The other way around: change the body of `Format.capitalize` in `text`, which everything depends on.

```
$ bazel test //...
//core:GreeterTest              PASSED in 0.4s
//text:FormatTest               PASSED in 0.4s
Executed 2 out of 2 tests: 2 tests pass.
```

Both run: the one in `text`, and the one in `core` because `core` uses `text`. The rule is the graph's: a test runs again when something it depends on changes, directly or transitively.

| Change | Maven runs | Bazel runs |
|---|---|---|
| none | 2 classes | 0 of 2 |
| one line in `app` | 2 classes | 0 of 2 |
| the greeting in `core` | 2 classes | 1 of 2 (`GreeterTest`) |
| the body of a method in `text` | 2 classes | 2 of 2 |

With three tests you do not notice it on the clock. With three thousand, it is the difference between waiting and not waiting.

## 5. Your daily workflow

**A trap: five seconds per test.** Without the last line of `.bazelrc`:

```
$ bazel test //...
//core:GreeterTest              PASSED in 5.4s
//text:FormatTest               PASSED in 5.4s
```

The JUnit 5 runner in `contrib_rules_jvm` looks up the name of the machine for the XML report. Inside the macOS sandbox that lookup does not answer, and the runner waits up to 5 s before giving up (`TestSuiteXmlRenderer.resolveHostname`). If the `HOSTNAME` variable exists, it does not look:

```
test --test_env=HOSTNAME=localhost
```

```
//core:GreeterTest              PASSED in 0.4s
//text:FormatTest               PASSED in 0.4s
```

Measured only on macOS with the local sandbox; on Linux it may not happen. The line does no harm on either.

**The times.**

```
$ bazel test //...
INFO: Elapsed time: 0.071s, Critical Path: 0.00s
Executed 0 out of 2 tests: 2 tests pass.

$ bazel clean && bazel test //...
INFO: Elapsed time: 7.669s, Critical Path: 5.71s
INFO: 134 processes: 44 internal, 75 darwin-sandbox, 15 worker.
Executed 2 out of 2 tests: 2 tests pass.
```

With no changes, seven hundredths of a second. From clean, almost eight seconds and 134 processes: everything is compiled and everything is tested. That is what a clean continuous integration machine does on every run. It has a solution, and it is the subject of module 5.

## 6. Quick guide: from Maven to Bazel

| Idea | With Maven | With Bazel |
|---|---|---|
| All the tests | `mvn test` | `bazel test //...` |
| The ones in a module | `mvn test -pl text` | `bazel test //text/...` |
| A single method | `-Dtest=Class#method` | `--test_filter=method` |
| Why it failed | surefire's output | `--test_output=errors` |
| JUnit | `<scope>test</scope>` | the test's `deps` + `runtime_deps` |

## 7. What you take with you, and what comes next

- Your JUnit 5 tests stay where they were, without touching a line.
- Every test is a target, with its dependencies declared.
- Bazel only runs the tests that depend on what changed; the rest come from the cache.
- `--test_output=errors` tells you why it failed; `--test_filter` runs a single method.

Module 4 covers what Maven did on its own: resources, Lombok and debugging.

How Bazel decides that a result is still valid is in the "Bazel Uncovered" series, on the same channel.

## 8. Questions

1. Your `pom.xml` has `junit-jupiter` with `test` scope. Which artifacts do you write in `MODULE.bazel`, and in which attribute of the test does each one go?
2. `bazel test //...` says `Executed 0 out of 2 tests: 2 tests pass.` Did any test run? Why can Bazel state that they pass?
3. You change one line in `core`. Which tests run and which come from the cache? And if you change `text`?
4. A test fails and the terminal only shows `FAILED`. What two ways do you have to see the reason?
5. `FormatTest` has two methods. How many lines does `bazel test` show, and how do you run only one?
6. Your tests take 5 s each even though they do nothing. What would you look at first, and which `.bazelrc` line fixes it?
7. What does a clean continuous integration machine do with `bazel test //...`, and how much of that is repeating work already done?
