package com.omb9.glucosehero.data.backup

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Parses the Auto Backup XML as documents and asserts that `filesDir/backups/`
 * is excluded in every rule set that Android consults. Missing
 * `device-transfer` is the easy regression.
 */
class BackupExclusionRulesTest {

    @Test
    fun backupRules_excludeBackupsDirectory() {
        val root = parseXml("backup_rules.xml")
        assertTrue(
            "full-backup-content must exclude domain=file path=backups/",
            hasFileExclude(root, "backups/"),
        )
    }

    @Test
    fun dataExtractionRules_excludeBackupsInCloudBackupAndDeviceTransfer() {
        val root = parseXml("data_extraction_rules.xml")
        val cloud = singleChild(root, "cloud-backup")
        val transfer = singleChild(root, "device-transfer")
        assertTrue(
            "cloud-backup must exclude domain=file path=backups/",
            hasFileExclude(cloud, "backups/"),
        )
        assertTrue(
            "device-transfer must exclude domain=file path=backups/",
            hasFileExclude(transfer, "backups/"),
        )
    }

    private fun parseXml(fileName: String): Element {
        val file = listOf(
            File("src/main/res/xml/$fileName"),
            File("app/src/main/res/xml/$fileName"),
            File("../app/src/main/res/xml/$fileName"),
        ).firstOrNull { it.exists() } ?: error("$fileName not found")
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        return factory.newDocumentBuilder().parse(file).documentElement
    }

    private fun singleChild(parent: Element, tag: String): Element {
        val nodes = parent.getElementsByTagName(tag)
        check(nodes.length == 1) { "Expected one <$tag>, found ${nodes.length}" }
        return nodes.item(0) as Element
    }

    private fun hasFileExclude(section: Element, path: String): Boolean {
        val excludes = section.getElementsByTagName("exclude")
        for (i in 0 until excludes.length) {
            val element = excludes.item(i) as Element
            if (element.getAttribute("domain") == "file" && element.getAttribute("path") == path) {
                return true
            }
        }
        return false
    }
}
