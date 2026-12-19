package com.anatero.gradle

import org.gradle.api.GradleException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

internal class AndroidNamespaceTest {

    @Test
    fun `a library module keeps the namespace it had`() {
        assertEquals("com.anatero.kmp.logger", androidNamespace("com.anatero.kmp", ":logger", "logger"))
        assertEquals("com.anatero.cmp.nav3.browser", androidNamespace("com.anatero.cmp", ":nav3-browser", "nav3-browser"))
        assertEquals("com.anatero.cmp.nav3.navigator", androidNamespace("com.anatero.cmp", ":nav3-navigator", "nav3-navigator"))
    }

    @Test
    fun `modules with the same name in different folders get different namespaces`() {
        val features = androidNamespace("com.example", ":features:notes", "notes")
        val services = androidNamespace("com.example", ":services:notes", "notes")
        assertEquals("com.example.features.notes", features)
        assertEquals("com.example.services.notes", services)
        assertNotEquals(features, services)
    }

    @Test
    fun `every segment is lowercased and a dash splits it`() {
        assertEquals("com.example.apps.demo.composeapp", androidNamespace("com.Example", ":apps:demo:composeApp", "composeApp"))
        assertEquals("my.app.core", androidNamespace("my-app", ":core", "core"))
    }

    @Test
    fun `the root project uses its name`() {
        assertEquals("com.example.my.app", androidNamespace("com.example", ":", "my-app"))
    }

    @Test
    fun `a name that is not a package fails with the reason`() {
        val keyword = assertThrows<GradleException> { androidNamespace("com.example", ":class", "class") }
        assertTrue("'class' can't be part of a package" in keyword.message.orEmpty(), keyword.message)
        val digit = assertThrows<GradleException> { androidNamespace("com.example", ":2d", "2d") }
        assertTrue("'2d'" in digit.message.orEmpty(), digit.message)
        val space = assertThrows<GradleException> { androidNamespace("com.example", ":my lib", "my lib") }
        assertTrue("'my lib'" in space.message.orEmpty(), space.message)
    }

    @Test
    fun `a root project with no group fails and asks for one`() {
        val error = assertThrows<GradleException> { androidNamespace("", ":", "app") }
        assertTrue("two segments or more" in error.message.orEmpty(), error.message)
        assertTrue("group=com.example" in error.message.orEmpty(), error.message)
    }
}
