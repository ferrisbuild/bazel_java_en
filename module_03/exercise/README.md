# Module 3 exercise

The project from module 2, now with JUnit 5 tests: Bazel 9.3.1, `rules_java` 10.0.0, `rules_jvm_external` 7.3 and `contrib_rules_jvm` 0.35.0. You need neither Maven nor a JDK installed for the Bazel commands; the Maven ones are optional, to compare.

```
MODULE.bazel            contrib_rules_jvm and the four JUnit 5 artifacts
maven_install.json      pinned versions and checksums (not edited by hand)
.bazelrc                Java 21 and test --test_env=HOSTNAME=localhost
text/                   FormatTest (two methods)
core/                   GreeterTest (one method)
app/                    no tests
```

## Tasks

Before each command, write down what you expect to see. Then run it.

1. **Run everything.** `bazel test //...`. How many result lines are there, and how many test methods exist?
2. **Again.** Repeat the command without changing anything. Read the last line.
3. **A change with no tests.** Change the farewell text in `app/.../Main.java` and run `bazel test //...`. How many ran? If you have Maven, compare with `mvn test`.
4. **Break one.** Change `"Hello, "` to `"Howdy, "` in `core/.../Greeter.java`. Run `bazel test //...` and then add `--test_output=errors`. Which test did not run, and why? Restore the file.
5. **The base.** Change the body of `Format.capitalize` (for example, `word.trim()`). Which tests run? Explain it with `bazel query 'rdeps(//..., //text)'`.
6. **A single method.** `bazel test //text:FormatTest --test_filter=capitalizesTheFirstLetter`. Check in `bazel-testlogs/text/FormatTest/test.xml` how many `<testcase>` elements there are.
7. **Without `runtime_deps`.** Remove `runtime_deps` from `text/BUILD.bazel` and run the test with `--test_output=errors`. Read the error and restore.
8. **Five seconds.** Comment out the last line of `.bazelrc` and run `bazel test //...`. Look at the time of each test and enable it again.
9. **A new test.** Write one more method in `GreeterTest`. Do you have to touch `core/BUILD.bazel`? And if you write a new class?
