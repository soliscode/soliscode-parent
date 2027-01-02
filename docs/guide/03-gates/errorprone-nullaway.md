# ErrorProne and NullAway

This page helps you fix a build that failed to compile on an ErrorProne or NullAway finding: a likely bug, or a `null` where none is allowed.

## What they check

Both run inside the Java compiler, on your main sources:

- **ErrorProne** 2.52.0 looks for common bug patterns: comparing strings with `==`, ignoring a return value that matters, a format string that does not match its arguments, and several hundred more. Each pattern has a name and a page at [errorprone.info](https://errorprone.info/bugpatterns).
- **NullAway** 0.14.3 checks that `null` goes only where the code says it may. In the `com.soliscode` and `org.soliscode` packages, every field, parameter and return value is taken as non-null unless it is annotated `@Nullable`.

  **Since 0.1.19:** NullAway also checks the type arguments of generic types, such as the `String` in `Function<String, String>`, and what an array may hold (its JSpecify mode). A lambda that returns `null` into a `Function<String, String>` fails the build, and so does passing a value that may be `null` to that `Function`'s `apply`, or writing `null` into an `Object[]`. On 0.1.18 and earlier, all three compile. It does not yet apply a `@Nullable` type argument to the result of `Supplier.get()` or `IntFunction.apply`: check those results yourself.

Every finding fails the build, ErrorProne's warnings included. In fact any compiler warning in main code fails the build of a module with `.errorprone`, javac's own included, such as a `[removal]` warning for a call to an API marked for removal: the compiler runs with warnings as errors. A use of an API that is only `@Deprecated` gives a `Note:`, not a warning, and does not fail the build. A bug pattern that only warns is soon ignored; one that fails the build gets fixed.

## When they run, and where

At `compile`, in each module that has an empty file named `.errorprone` in its root. The file turns them on: every module with main code should have one ([Getting started](../02-getting-started.md)). Test code is not checked.

They need your library's `.mvn/jvm.config`, which opens parts of the compiler to them. Without it, compiling a module with `.errorprone` fails, since ErrorProne cannot reach the compiler's internal classes: the log shows `java.lang.IllegalAccessError: class com.google.errorprone.BaseErrorProneJavaCompiler … does not export com.sun.tools.javac.api …`, and the build fails with `An unknown compilation problem occurred`. [Getting started](../02-getting-started.md) gives the file, and [Troubleshooting](../06-troubleshooting.md) shows the failure in full.

## What an ErrorProne failure looks like

From a library that compares a string with `==` (the `errorprone-finding` [child project](../09-glossary.md#child-project)):

```java
        if (name == "") {
            return "Hello";
        }
```

```text
[INFO] --- compiler:3.16.0:compile (default-compile) @ errorprone-finding ---
…
[WARNING] COMPILATION WARNING : 
[INFO] -------------------------------------------------------------
[WARNING] …/src/main/java/com/soliscode/it/Greeter.java:[21,18] [ReferenceEquality] Comparison using reference equality instead of value equality
    (see https://errorprone.info/bugpattern/ReferenceEquality)
  Did you mean 'if ("".equals(name)) {'?
[INFO] 1 warning
[INFO] -------------------------------------------------------------
[INFO] -------------------------------------------------------------
[ERROR] COMPILATION ERROR : 
[INFO] -------------------------------------------------------------
[ERROR] warnings found and -Werror specified
[INFO] 1 error
```

The finding is a warning, and the build fails on `warnings found and -Werror specified`. The line names the pattern in brackets, links its page, and often suggests a fix. Here, compare by value:

```java
        if (name.isEmpty()) {
            return "Hello";
        }
```

## What a NullAway failure looks like

From a library whose method returns `null` but does not say it may (`nullaway-finding`):

```java
    public String greet(final String name) {
        if (name.isEmpty()) {
            return null;
        }
        return "Hello, " + name;
    }
```

```text
[INFO] --- compiler:3.16.0:compile (default-compile) @ nullaway-finding ---
…
[ERROR] COMPILATION ERROR : 
[INFO] -------------------------------------------------------------
[ERROR] …/src/main/java/com/soliscode/it/Greeter.java:[22,13] [NullAway] returning @Nullable expression from method with @NonNull return type
    (see http://t.uber.com/nullaway )
[INFO] 1 error
```

There are two fixes. Return something that is not `null`, or say that the method may return `null`, with JSpecify's annotation. Add the dependency, with no `<version>`, since the parent manages it:

```xml
<dependency>
  <groupId>org.jspecify</groupId>
  <artifactId>jspecify</artifactId>
</dependency>
```

and mark the return type:

```java
import org.jspecify.annotations.Nullable;
…
    public @Nullable String greet(final String name) {
```

Then NullAway checks every caller instead: each must handle the `null` before it uses the result.

## What a NullAway failure on a type argument looks like

**Since 0.1.19:** a lambda that returns `null` into a `Function<String, String>` fails the build. From a library that does (`nullaway-jspecify-finding`); the same code builds on 0.1.18:

```java
    public String greet(final String name) {
        final Function<String, String> format = n -> n.isEmpty() ? null : "Hello, " + n;
        return format.apply(name);
    }
```

```text
[INFO] --- compiler:3.16.0:compile (default-compile) @ nullaway-jspecify-finding ---
…
[ERROR] COMPILATION ERROR : 
[INFO] -------------------------------------------------------------
[ERROR] …/src/main/java/com/soliscode/it/Greeter.java:[23,49] [NullAway] returning @Nullable expression from method with @NonNull return type
    (see http://t.uber.com/nullaway )
[INFO] 1 error
```

The line and column point at the lambda (`n -> …`). The message is the same as for a method, since a lambda is the body of the `Function`'s method, `apply`. Either return a value, or say in the type that the result may be `null`, and let every caller of `apply` check it:

```java
        final Function<String, @Nullable String> format = n -> n.isEmpty() ? null : "Hello, " + n;
```

Here `greet` then returns a value that may be `null`, so its own return type needs `@Nullable` too, as above, with the same dependency and import.

## How to fix the usual cases

| ErrorProne check | Fix |
|------------------|-----|
| `[ReferenceEquality]` | Compare with `equals`, or `isEmpty()` for an empty string |
| `[ReturnValueIgnored]`, `[CheckReturnValue]` | Use the result; a method such as `String.trim()` changes nothing in place |

NullAway's findings all carry `[NullAway]`; only the two above were captured here. The usual cases:

- **A method returns `null`, or a value that may be `null`, but its return type is not `@Nullable`.** Return a value, or mark the return type `@Nullable`.
- **A value that may be `null` is used, by calling a method on it or reading a field.** Check for `null` first, or make the value non-null where it is set.
- **A value that may be `null` is passed for a parameter that is not `@Nullable`.** Pass a value, or mark the parameter `@Nullable`.
- **Since 0.1.19: a lambda returns `null`, or a value that may be `null`, where its interface's type argument is not `@Nullable`.** Return a value, or annotate the type argument: `Function<String, @Nullable String>`.
- **Since 0.1.19: a value that may be `null` is passed to the `apply` of a `Function<String, String>` (or the method of another generic interface), where the type argument is not `@Nullable`.** Pass a value, or annotate the type argument, `Function<@Nullable String, String>`, and check the parameter for `null` in the lambda.
- **Since 0.1.19: `null` is written into an array whose element type is not `@Nullable`** (`Writing @Nullable expression into array with @NonNull contents`), as an implementation of `Collection.toArray(T[])` does when it writes `null` after the last element of a larger array. Mark the element type: `@Nullable Object[]` is an array whose elements may be `null`. `Object @Nullable []` is something else, an array that may itself be `null`.
- **Since 0.1.19: an element of a `@Nullable Object[]` is returned, or used, without a check.** Check it for `null` first, or mark the return type `@Nullable`. A cast to a type parameter, such as `(V) values[index]`, does not remove the `@Nullable`.
- **Since 0.1.19: a generic value's type argument differs in nullability from the one expected** (`incompatible types: @Nullable Supplier<String> cannot be converted to Supplier<@Nullable String>`), such as a `Supplier<String>` passed where a `Supplier<@Nullable String>` is expected. Make the two type arguments agree: change the declared type, or the parameter's.
- **A field is not `@Nullable`, but a constructor does not set it on every path.** NullAway reports that the initializer does not guarantee the field is set. Set it in every constructor, or mark it `@Nullable`.

The pattern's page at errorprone.info explains each ErrorProne finding, with examples.

## What you cannot switch off

The parent fixes the compiler's settings for these checks, so `-Dmaven.compiler.failOnWarning=false`, `failOnError=false` or `-Dmaven.main.skip=true` change nothing: `errorprone-finding` and `nullaway-finding` set them and still fail. An ErrorProne option that turns a check off or makes it a warning (`-Xep:<Check>:OFF`) is refused by the build (below; on 0.1.3 and earlier it changed the gate). Deactivating the `error-prone` profile still changes the gate. Both are on the list of what never to do ([Ground rules](../07-ground-rules.md)). Leaving out a module's `.errorprone` file turns both checks off for that module, which is why every module with main code has one. One check is off for every library, `InvalidBlockTag`, since it flags the `@complexity` tag that the Javadoc gate already checks.

**Since 0.1.4:** the [gate guard](../09-glossary.md#gate-guard) fails the build on those options, on `-nowarn` (which hides every ErrorProne warning), and on a compiler or ErrorProne version of your library's own ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself)). ErrorProne reads its options only from the parent's one `-Xplugin:ErrorProne` argument, so a check can't be changed from your library, stricter or looser; ask for the change instead. An annotation processor of your own can still go beside ErrorProne's ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself) shows how).

**From the next release:** the guard also refuses a second `error_prone_core` or `nullaway` in `default-compile`'s `annotationProcessorPaths`, whatever its version. Maven takes the newer of two, so the gate could run at a version the parent did not choose. Remove your entry, and keep the parent's.

**From the next release:** the guard also refuses these in `default-compile`'s compiler arguments (`<compilerArgs>`, `<compilerArgument>` or `<compilerArguments>`):

- **A processor path**, `-processorpath` or `--processor-path`. The Java compiler uses the last one it is given, so yours would replace the parent's, and the gate would run on whatever ErrorProne and NullAway stood there. Remove it, and append your annotation processor to `annotationProcessorPaths` ([Ground rules](../07-ground-rules.md#dont-configure-a-gates-plugin-yourself) shows how). `--processor-module-path`, which the compiler rejects beside the parent's path, is refused too.
- **An argument file**, `@file`. The guard can't read what is in it. Remove it, and write its options as `<arg>` elements, appended (`<compilerArgs combine.children="append">`).
- **Text directly in `<compilerArgs>`**, at plugin level too. Maven reads it in place of the parent's arguments, and then ErrorProne does not run. Remove it, and write each option as an `<arg>`, appended, in `default-compile`.

## See also

- [The gates](README.md)
- [Getting started](../02-getting-started.md): `.errorprone` and `.mvn/jvm.config`.
- [Troubleshooting](../06-troubleshooting.md)
- [build-and-test.md, "ErrorProne and NullAway"](../../design/reference/build-and-test.md#errorprone-and-nullaway)
