package com.smsledger.app.data

import com.smsledger.app.data.update.AppRelease
import com.smsledger.app.data.update.UpdateRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpdateRepositoryTest {
    private val url = "https://github.com/k-m-abrar-ahsan/Ledger/releases/download/latest/Ledger-debug.apk"

    private fun release(title: String = "Latest build (v0.3.0)", url: String = this.url, digest: String = "\"sha256:ab12\"") =
        """{"tag_name":"latest","name":"$title","assets":[{"name":"Ledger-debug.apk","size":42,"digest":$digest,"browser_download_url":"$url"}]}"""

    @Test fun `reads version, link, size and checksum`() {
        assertEquals(AppRelease("0.3.0", url, 42, "ab12"), UpdateRepository.parseRelease(release()))
        assertNull(UpdateRepository.parseRelease(release(digest = "null"))!!.sha256)
    }

    @Test fun `rejects releases without a version, an APK or a link to this project`() {
        assertNull(UpdateRepository.parseRelease(release(title = "Latest build")))
        assertNull(UpdateRepository.parseRelease("""{"name":"Latest build (v0.3.0)","assets":[]}"""))
        assertNull(UpdateRepository.parseRelease(release(url = "https://example.com/Ledger-debug.apk")))
    }

    @Test fun `versions are compared number by number`() {
        assertTrue(UpdateRepository.isNewer("0.3.0", "0.2.7"))
        assertTrue(UpdateRepository.isNewer("0.10.0", "0.9.1"))
        assertTrue(UpdateRepository.isNewer("1.0.1", "1.0"))
        assertFalse(UpdateRepository.isNewer("0.3.0", "0.3.0"))
        assertFalse(UpdateRepository.isNewer("1.0", "1.0.0"))
        assertFalse(UpdateRepository.isNewer("0.2.7", "0.3.0"))
    }
}
