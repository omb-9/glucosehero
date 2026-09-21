package com.omb9.glucosehero.data.backup

import android.content.res.XmlResourceParser
import androidx.test.platform.app.InstrumentationRegistry
import com.omb9.glucosehero.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xmlpull.v1.XmlPullParser

/**
 * Parses the packaged backup XML resources (not the source files) so a
 * later packaging change cannot drop the `backups/` exclusion.
 */
class BackupExclusionRulesInstrumentedTest {

    @Test
    fun packagedResources_excludeBackupsInFullBackupCloudAndDeviceTransfer() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        assertTrue(
            "full-backup-content must exclude backups/",
            hasBackupsFileExclude(resources.getXml(R.xml.backup_rules)),
        )
        assertTrue(
            "cloud-backup must exclude backups/",
            hasBackupsFileExclude(
                resources.getXml(R.xml.data_extraction_rules),
                requiredSection = "cloud-backup",
            ),
        )
        assertTrue(
            "device-transfer must exclude backups/",
            hasBackupsFileExclude(
                resources.getXml(R.xml.data_extraction_rules),
                requiredSection = "device-transfer",
            ),
        )
    }

    private fun hasBackupsFileExclude(
        parser: XmlResourceParser,
        requiredSection: String? = null,
    ): Boolean {
        parser.use { xml ->
            var inSection = requiredSection == null
            var event = xml.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        if (requiredSection != null && xml.name == requiredSection) {
                            inSection = true
                        }
                        if (inSection && xml.name == "exclude") {
                            val domain = attribute(xml, "domain")
                            val path = attribute(xml, "path")
                            if (domain == "file" && path == "backups/") return true
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (requiredSection != null && xml.name == requiredSection) {
                            inSection = false
                        }
                    }
                }
                event = xml.next()
            }
        }
        return false
    }

    private fun attribute(xml: XmlResourceParser, name: String): String? {
        for (i in 0 until xml.attributeCount) {
            if (xml.getAttributeName(i) == name) return xml.getAttributeValue(i)
        }
        return xml.getAttributeValue(null, name)
    }
}
