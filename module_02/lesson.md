# Module 2: Maven Central Dependencies

The project from module 1 now uses libraries from Maven Central. This module explains where they are declared in Bazel, how their versions are pinned and what changes with respect to Maven.

All the evidence was run on 2026-12-26 with Bazel 9.3.1, `rules_java` 10.0.0 and `rules_jvm_external` 7.3 on macOS 26 arm64, on the `exercise/` workspace and with `--disk_cache=`. The `mvn` commands were run with Maven 3.10.3 and the machine's JDK 25, on a copy of the exercise without the Bazel files. The timings are from that machine: trust the proportions. Nothing was measured with Gradle, on Linux or with remote execution.

## 0. Your dependencies today

`text/pom.xml` declares one dependency, and `Format.java` uses it:

```xml
<dependency>
  <groupId>org.apache.commons</groupId>
  <artifactId>commons-lang3</artifactId>
  <version>3.17.0</version>
</dependency>
```

`app/pom.xml` declares Guava (`com.google.guava:guava:33.4.0-jre`). Maven resolves the rest:

```
$ mvn dependency:tree
[INFO] com.example:app:jar:1.0
[INFO] +- com.google.guava:guava:jar:33.4.0-jre:compile
[INFO] |  +- com.google.guava:failureaccess:jar:1.0.2:compile
[INFO] |  +- com.google.guava:listenablefuture:jar:9999.0-empty-to-avoid-conflict-with-guava:compile
[INFO] |  +- com.google.code.findbugs:jsr305:jar:3.0.2:compile
[INFO] |  +- org.checkerframework:checker-qual:jar:3.43.0:compile
[INFO] |  +- com.google.errorprone:error_prone_annotations:jar:2.36.0:compile
[INFO] |  \- com.google.j2objc:j2objc-annotations:jar:3.0.0:compile
[INFO] \- com.example:core:jar:1.0:compile
[INFO]    \- com.example:text:jar:1.0:compile
[INFO]       \- org.apache.commons:commons-lang3:jar:3.17.0:compile
```

Guava brings six more dependencies, and `commons-lang3` reaches `app` through `core` and `text`.

## 1. Declaring them in Bazel

The external dependencies of the whole repository are declared in one place, `MODULE.bazel`:

```starlark
bazel_dep(name = "rules_jvm_external", version = "7.3")

maven = use_extension("@rules_jvm_external//:extensions.bzl", "maven")
maven.install(
    artifacts = [
        "com.google.guava:guava:33.4.0-jre",
        "org.apache.commons:commons-lang3:3.17.0",
    ],
    known_contributing_modules = ["protobuf"],
    lock_file = "//:maven_install.json",
)
use_repo(maven, "maven")
```

`rules_jvm_external` is the rule set that talks to Maven Central. In `artifacts` go the coordinates from your `pom.xml`: `group:artifact:version`. There is no `pom.xml` importer: you copy them. (For Gradle there is `maven.from_toml`, which reads a `libs.versions.toml`; I did not measure it.)

**What `@maven` is.** To Bazel, a repository is a directory tree with its own `BUILD` files. Your project is one. From the `artifacts` list, the extension generates another one, outside your code, and `use_repo(maven, "maven")` makes it visible in your module under the name `maven`. Its `BUILD` file has one target per artifact:

```
$ bazel query --output=build @maven//:org_apache_commons_commons_lang3
# …/external/rules_jvm_external++maven+maven/BUILD:275:11
jvm_import(
  name = "org_apache_commons_commons_lang3",
  […]
  jar = "@maven//:org/apache/commons/commons-lang3/3.17.0/commons-lang3-3.17.0.jar",
```

`rules_jvm_external++maven+maven` is the canonical name of the repository; `maven` is the name your module sees it under.

Declaring it there is not enough. Without `deps` in `text`'s `BUILD.bazel`:

```
$ bazel build //text
text/src/main/java/com/example/text/Format.java:3: error: package org.apache.commons.lang3 does not exist
```

Every target declares what it uses, with a label from the `@maven` repository:

```starlark
java_library(
    name = "text",
    srcs = glob(["src/main/java/**/*.java"]),
    visibility = ["//visibility:public"],
    deps = ["@maven//:org_apache_commons_commons_lang3"],
)
```

`@maven` says which repository it comes from; what follows, which target inside it: group and artifact, with dots and dashes turned into underscores, without the version. To Bazel it is one more edge in the graph:

```
$ bazel query 'somepath(//app, @maven//:org_apache_commons_commons_lang3)'
//app:app
//text:text
@maven//:org_apache_commons_commons_lang3
```

(`app` declares `//core` and `//text`, which is why the shortest path goes through `text`.)

Guava's six dependencies are `deps` of its `jvm_import`, inside the same repository.

| In the `pom.xml` | In the `BUILD.bazel` |
|---|---|
| `org.apache.commons:commons-lang3` | `@maven//:org_apache_commons_commons_lang3` |
| `com.google.guava:guava` | `@maven//:com_google_guava_guava` |

The version does not appear in any `BUILD.bazel`: it lives only in `MODULE.bazel`.

```
$ bazel run //app -- "duke, gopher"
Hello, Duke.
Hello, Gopher.
See you later.
```

## 2. Versions are pinned

`lock_file` points to `maven_install.json`. The result of resolving is kept there: every artifact, direct or transitive, with its exact version and the SHA-256 hash of its jar.

```
$ grep "guava:guava:33" maven_install.json
    ["com.google.guava:guava:33.4.0-jre","b918c98a7e44dbe94ebd9fe3e40cddaadb5a93e6a78eb6008b42df237241e538",-593711922,{"requests":[{}]}],
```

That file goes into the repository. Bazel does not resolve on every build: it reads from there.

**If you change the list and not the file**, Bazel refuses to build. Adding `org.slf4j:slf4j-api:2.0.16` to `artifacts`:

```
$ bazel build //...
Error in fail: maven_install.json contains stale input metadata (changed artifacts) and must be regenerated. […]
 REPIN=1 bazel run @maven//:pin
```

That command resolves again and updates the file:

```
$ REPIN=1 bazel run @maven//:pin
Successfully pinned resolved artifacts for @maven, …/maven_install.json is now up-to-date.
$ git diff --stat
 maven_install.json | 7 +++++--
 1 file changed, 5 insertions(+), 2 deletions(-)
```

**To create it the first time** you need two files at the root, and then the same command:

1. A `BUILD.bazel` at the root, even an empty one. Without it, `//:maven_install.json` cannot be named: `Unable to load package for //:maven_install.json: BUILD file not found`.
2. An empty `maven_install.json`.
3. `REPIN=1 bazel run @maven//:pin`.

The trap in the documentation: if you run `bazel run @maven//:pin` before declaring `lock_file`, the file is created with the name `rules_jvm_external++maven+maven_install.json` and the final message talks about `WORKSPACE` and `maven_install_json`, which do not apply with `MODULE.bazel`. With the three steps above that does not happen. (That trap was measured on the Spanish exercise; the three steps, on this one.)

## 3. Transitive dependencies must be declared

If `app` uses `StringUtils` directly, without declaring `commons-lang3` (it arrives through `core` and `text`):

```
$ mvn compile
[INFO] BUILD SUCCESS
$ mvn dependency:analyze
[WARNING] Used undeclared dependencies found:
[WARNING]    org.apache.commons:commons-lang3:jar:3.17.0:compile
[WARNING]    com.example:text:jar:1.0:compile
```

Maven compiles, and only warns if you ask. With Bazel it is a compilation error, the same rule from module 1:

```
$ bazel build //app
app/src/main/java/com/example/app/Main.java:14: error: [strict] Using type org.apache.commons.lang3.StringUtils from an indirect dependency (TOOL_INFO: "@maven//:org_apache_commons_commons_lang3").
buildozer 'add deps @maven//:org_apache_commons_commons_lang3' //app
```

**Correct pattern.** If `app` uses it, `app` declares it in its `deps`. That way, removing a dependency from `text` does not break `app` by surprise. I did not run the `buildozer` command.

## 4. One version for the whole repository

In Maven every module resolves on its own. With `text` asking for Guava 32.1.3-jre and `app` for 33.4.0-jre:

```
$ mvn dependency:tree -Dverbose -Dincludes=com.google.guava:guava
[INFO] com.example:text:jar:1.0
[INFO] \- com.google.guava:guava:jar:32.1.3-jre:compile
[INFO] com.example:app:jar:1.0
[INFO] +- com.google.guava:guava:jar:33.4.0-jre:compile
[INFO]       \- (com.google.guava:guava:jar:32.1.3-jre:compile - omitted for conflict with 33.4.0-jre)
```

`text` is compiled against 32 and the application runs with 33.

In Bazel there is a single list and a single version of each artifact. With both in `artifacts`:

```
$ REPIN=1 bazel run @maven//:pin
Found duplicate artifact versions
    com.google.guava:guava has multiple versions 32.1.3-jre, 33.4.0-jre
Please remove duplicate artifacts from the artifact list so you do not get unexpected artifact versions
$ grep "guava:32" maven_install.json
    "com.google.guava:guava:32.1.3-jre": "com.google.guava:guava:33.4.0-jre",
```

It warns, the highest wins and it is recorded in `conflict_resolution`.

**Other Bazel modules contribute artifacts too.** `protobuf` arrives with `rules_java` and declares its own in the same `maven` repository. Without `known_contributing_modules`:

```
The maven repository 'maven' has contributions from multiple bzlmod modules, and will be resolved together: ["protobuf"].
```

That is why `maven_install.json` contains `com.google.code.gson:gson:2.8.9`, which the exercise does not ask for.

## 5. Your daily workflow

| What | Time |
|---|---|
| `bazel build //...` with no changes | 0.10 s |
| `bazel clean && bazel build //...` | 4.70 s, 51 processes |
| Clean machine: nothing downloaded or compiled | 114.7 s, of which 7.9 s is the critical path |

`bazel clean` does not delete what was downloaded. The clean machine was measured with a new output base and a new repository cache: it downloaded 1.5 GB of JDK, rules, tools and jars. That cost repeats on every machine that starts from zero, like the ones in continuous integration. Module 5 comes back to this number.

## 6. Quick guide: from Maven to Bazel

| Idea | With Maven | With Bazel |
|---|---|---|
| Declaring it | `<dependency>` in each `pom.xml` | `maven.install(artifacts = [...])` in `MODULE.bazel` |
| Using it in a module | — | `deps = ["@maven//:group_artifact"]` |
| Resolved versions | `mvn dependency:tree` | `maven_install.json` |
| Updating them | — | `REPIN=1 bazel run @maven//:pin` |
| Versions | one per module | one per repository |

## 7. What you take with you, and what comes next

- Your dependencies are still the same, with the same coordinates.
- Every target declares the ones it uses, transitive ones included.
- Versions are pinned in a file that gets reviewed in the diff.
- There is a single version of each artifact in the whole repository.

Module 3 brings tests, with JUnit 5, which is one more Maven Central dependency.

How a module extension creates a repository from a file is covered in the "Bazel Uncovered" series, on the same channel.

## 8. Questions

1. Your `pom.xml` has `com.fasterxml.jackson.core:jackson-databind:2.18.2`. What do you write in `MODULE.bazel` and which label do you use in `deps`?
2. You add an artifact to `artifacts` and `bazel build //...` fails. What does the error say and why is that better than resolving it silently?
3. Why does `maven_install.json` go into the repository? What would you see in a code review if someone bumps Guava?
4. `app` uses a class from `commons-lang3` without declaring it and Maven compiles. Which Maven command gives it away? What does Bazel do?
5. Two modules of your project ask for different versions of the same library. What happens in Maven, what happens in Bazel and where is the result recorded?
6. An artifact you did not ask for shows up in your `maven_install.json`. Where can it come from and which line of `MODULE.bazel` acknowledges it?
7. Of the 114.7 s on the clean machine, how much is compiling? What repeats on every continuous integration run?
