# Module 2 Exercise

The project from module 1, now with two libraries from Maven Central: Bazel 9.3.1, `rules_java` 10.0.0 and `rules_jvm_external` 7.3. You do not need Maven or a JDK installed for the Bazel commands; the first build downloads the jars.

```
MODULE.bazel            rules_jvm_external and the list of artifacts
maven_install.json      pinned versions and hashes (not edited by hand)
BUILD.bazel             root package, so that //:maven_install.json can be named
pom.xml, */pom.xml      what you already had with Maven
text/                   uses commons-lang3
core/                   depends on text
app/                    uses Guava
```

## Tasks

Before each command, write down what you expect to see. Then run it.

1. **Build and run.** `bazel run //app -- "your name, another name"`.
2. **The labels.** `bazel query '@maven//:all' | grep -v _package_metadata`. Match each coordinate in `MODULE.bazel` with its label. Which labels did you not ask for?
3. **Without `deps`.** Remove `deps` from `text/BUILD.bazel` and build. Read the error and restore the line.
4. **A new artifact.** Add `"org.slf4j:slf4j-api:2.0.16"` to `artifacts` and just build. Read the error and run the command it proposes. Look at `git diff maven_install.json`.
5. **Transitive ones.** In `app/.../Main.java`, import `org.apache.commons.lang3.StringUtils` and use it. Build, read the `[strict]` error and fix it in `app/BUILD.bazel`. If you have Maven, compare with `mvn compile` and `mvn dependency:analyze`.
6. **Two versions.** Add `"com.google.guava:guava:32.1.3-jre"` to `artifacts` and run `REPIN=1 bazel run @maven//:pin`. What does it warn about and which one stays? Look for it in `conflict_resolution`. Undo the change and pin again.
7. **Who else contributes.** Remove `known_contributing_modules` from `MODULE.bazel` and build: read the warning. Which artifacts in `maven_install.json` come from that module?
8. **The lock file from scratch.** Delete `maven_install.json`, create an empty one and generate it again. Compare with the original: did anything change?
9. **From clean.** `bazel clean && bazel build //...`. Write down the time: was anything downloaded?
10. Add a dependency you really use in `core` (for example, `org.apache.commons:commons-text:1.13.0`), pin the versions and use it in `Greeter`.
