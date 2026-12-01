package com.slimbox.pulselauncher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterSecurityTest {
    @Test
    fun acceptsOnlyHttpsGithubAssetHosts() {
        assertTrue(Updater.isTrustedDownloadUrl("https://api.github.com/repos/example/repo/releases/assets/123"))
        assertTrue(Updater.isTrustedDownloadUrl("https://release-assets.githubusercontent.com/download/file.apk"))
        assertTrue(Updater.isTrustedDownloadUrl("https://objects.githubusercontent.com/file.apk"))
        assertTrue(Updater.isTrustedDownloadUrl("https://github-releases.githubusercontent.com/file.apk"))
    }

    @Test
    fun rejectsUntrustedOrAmbiguousRedirects() {
        assertFalse(Updater.isTrustedDownloadUrl("http://api.github.com/file.apk"))
        assertFalse(Updater.isTrustedDownloadUrl("https://evil.example/file.apk"))
        assertFalse(Updater.isTrustedDownloadUrl("https://api.github.com:8443/file.apk"))
        assertFalse(Updater.isTrustedDownloadUrl("https://user@api.github.com/file.apk"))
        assertFalse(Updater.isTrustedDownloadUrl("https://api.github.com/file.apk#fragment"))
        assertFalse(Updater.isTrustedDownloadUrl("not a url"))
    }
}
