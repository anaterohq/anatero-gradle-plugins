package com.anatero.gradle

import org.gradle.api.GradleException

private val SEGMENT = Regex("[a-z_][a-z0-9_]*")

private val JAVA_KEYWORDS = setOf(
    "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue", "default",
    "do", "double", "else", "enum", "extends", "false", "final", "finally", "float", "for", "goto", "if", "implements",
    "import", "instanceof", "int", "interface", "long", "native", "new", "null", "package", "private", "protected",
    "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this", "throw", "throws",
    "transient", "true", "try", "void", "volatile", "while", "_",
)

/**
 * The package a module's Android namespace and Compose `Res` class live in: the module's [group], then its project
 * [path] (`:features:notes` gives `features.notes`; the root project, path `:`, gives its [name]). Every segment is
 * lowercased, and a `-` splits it in two, so `nav3-browser` gives `nav3.browser`.
 *
 * @throws GradleException when the result is not a valid package of two segments or more.
 */
internal fun androidNamespace(group: String, path: String, name: String): String {
    val module = if (path == ":") listOf(name) else path.split(':')
    val segments = (group.split('.') + module)
        .flatMap { it.lowercase().split('-', '.') }
        .filter { it.isNotEmpty() }
    val namespace = segments.joinToString(".")
    val invalid = segments.filter { !SEGMENT.matches(it) || it in JAVA_KEYWORDS }
    if (invalid.isNotEmpty() || segments.size < 2) {
        val why = if (invalid.isNotEmpty()) {
            "${invalid.joinToString { "'$it'" }} can't be part of a package"
        } else {
            "a package needs two segments or more"
        }
        throw GradleException(
            "The Android namespace of project $path, '$namespace', made from group '$group' and the project path, " +
                "is not a valid package: $why. Set a group such as group=com.example in gradle.properties, " +
                "rename the project, or set the namespace yourself.",
        )
    }
    return namespace
}
