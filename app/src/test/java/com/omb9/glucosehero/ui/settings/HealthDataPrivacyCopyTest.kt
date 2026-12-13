package com.omb9.glucosehero.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class HealthDataPrivacyCopyTest {

    private val androidNs = "http://schemas.android.com/apk/res/android"

    private fun manifestHealthPermissions(): Set<String> {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
            File("../app/src/main/AndroidManifest.xml"),
        ).firstOrNull { it.exists() } ?: error("AndroidManifest.xml not found")
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        val manifest = factory.newDocumentBuilder().parse(manifestFile).documentElement
        val usesPermissions = manifest.getElementsByTagName("uses-permission")
        return (0 until usesPermissions.length)
            .map { (usesPermissions.item(it) as Element).getAttributeNS(androidNs, "name") }
            .filter { it.startsWith("android.permission.health.") }
            .toSet()
    }

    @Test
    fun `privacy screen explains exactly the health permissions the manifest declares`() {
        assertEquals(manifestHealthPermissions(), HealthDataPrivacyCopy.allPermissions)
    }

    @Test
    fun `each permission is explained once`() {
        val all = HealthDataPrivacyCopy.reads + HealthDataPrivacyCopy.writes + HealthDataPrivacyCopy.scope
        assertEquals(all.size, all.map { it.permission }.toSet().size)
        all.forEach { use ->
            assertTrue(use.permission, use.title.isNotBlank())
            assertTrue(use.permission, use.explanation.isNotBlank())
        }
    }

    @Test
    fun `reads and writes are grouped by permission kind`() {
        assertTrue(HealthDataPrivacyCopy.reads.all { it.permission.contains(".READ_") })
        assertTrue(HealthDataPrivacyCopy.writes.all { it.permission.contains(".WRITE_") })
    }

    @Test
    fun `copy has no em dashes`() {
        val texts = buildList {
            add(HealthDataPrivacyCopy.TITLE)
            add(HealthDataPrivacyCopy.INTRO)
            add(HealthDataPrivacyCopy.WRITES_FOOTER)
            add(HealthDataPrivacyCopy.STORAGE_BODY)
            add(HealthDataPrivacyCopy.REVOKE_BODY)
            add(HealthDataPrivacyCopy.POLICY_BODY)
            addAll(HealthDataPrivacyCopy.sharing)
            (HealthDataPrivacyCopy.reads + HealthDataPrivacyCopy.writes + HealthDataPrivacyCopy.scope)
                .forEach { add(it.title); add(it.explanation) }
        }
        texts.forEach { assertFalse(it, it.contains('\u2014')) }
    }

    @Test
    fun `privacy policy url is https`() {
        assertTrue(PrivacyLinks.PRIVACY_POLICY_URL.startsWith("https://"))
    }
}
