package com.rawr.camera.update

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrismUpdaterTest {
    @Test fun semverComparisonHandlesPrismSuffixesAndBumpOrder() {
        assertTrue(PrismUpdater.isNewerVersion("v0.6.0", "0.5.2-prism.1"))
        assertTrue(PrismUpdater.isNewerVersion("0.6.1", "0.6.0"))
        assertTrue(PrismUpdater.isNewerVersion("v0.10.0", "0.6.0"))
        assertTrue(PrismUpdater.isNewerVersion("v0.6.0-prism.2", "0.6.0-prism.1"))
        assertFalse(PrismUpdater.isNewerVersion("v0.6.0", "0.6.0"))
        assertFalse(PrismUpdater.isNewerVersion("v0.5.2-prism.1", "0.6.0"))
        assertFalse(PrismUpdater.isNewerVersion("debug", "0.6.0"))
    }

    @Test fun trustedDownloadUrlsAllowOnlyHttpsGithubHosts() {
        assertTrue(PrismUpdater.isTrustedDownloadUrl("https://github.com/PredatorWoah/Prism-RAW/releases/download/v0.6.0/Prism-RAW-0.6.0-arm64.apk"))
        assertTrue(PrismUpdater.isTrustedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset/123/app.apk"))
        assertFalse(PrismUpdater.isTrustedDownloadUrl("http://github.com/PredatorWoah/Prism-RAW/app.apk"))
        assertFalse(PrismUpdater.isTrustedDownloadUrl("https://evil.example.com/app.apk"))
    }

    @Test fun parsesReleaseJsonPreferringSignedArm64PrismApk() {
        val json = """
            {
              "tag_name": "v0.6.1",
              "name": "Prism RAW 0.6.1",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/PredatorWoah/Prism-RAW/releases/tag/v0.6.1",
              "body": "- Flash & 50MP fixes\n- Prism Glass UI",
              "assets": [
                {
                  "name": "prism-debug.apk",
                  "size": 100000000,
                  "browser_download_url": "https://github.com/PredatorWoah/Prism-RAW/releases/download/v0.6.1/prism-debug.apk"
                },
                {
                  "name": "Prism-RAW-0.6.1-arm64.apk",
                  "size": 142000000,
                  "browser_download_url": "https://github.com/PredatorWoah/Prism-RAW/releases/download/v0.6.1/Prism-RAW-0.6.1-arm64.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = PrismUpdater.parseLatestReleaseJson(json)
        assertNotNull(parsed)
        assertEquals("v0.6.1", parsed.tagName)
        assertEquals("0.6.1", parsed.versionName)
        assertEquals("Prism-RAW-0.6.1-arm64.apk", parsed.apkName)
        assertEquals(142000000L, parsed.apkSizeBytes)
    }

    @Test fun ignoresPrereleasesAndDrafts() {
        val pre = """{"tag_name":"v0.7.0","prerelease":true,"draft":false,"assets":[{"name":"Prism-RAW-0.7.0-arm64.apk","browser_download_url":"https://github.com/PredatorWoah/Prism-RAW/a.apk"}]}"""
        val draft = """{"tag_name":"v0.7.0","prerelease":false,"draft":true,"assets":[{"name":"Prism-RAW-0.7.0-arm64.apk","browser_download_url":"https://github.com/PredatorWoah/Prism-RAW/a.apk"}]}"""
        assertNull(PrismUpdater.parseLatestReleaseJson(pre))
        assertNull(PrismUpdater.parseLatestReleaseJson(draft))
    }
}
