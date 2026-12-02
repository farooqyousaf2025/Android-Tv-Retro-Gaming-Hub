package com.couchretro.hub.data.remote

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VerifiedGameReleaseValidationTest {

    @Test
    fun validReleaseMetadataIsAccepted() {
        assertNull(GameReleaseValidator.validate(validRelease()))
    }

    @Test
    fun officialSourceAndReviewAuditFieldsAreMandatory() {
        assertNotNull(GameReleaseValidator.validate(validRelease().copy(sourcePageUrl = "http://example.org/game")))
        assertNotNull(GameReleaseValidator.validate(validRelease().copy(developerName = " ")))
        assertNotNull(GameReleaseValidator.validate(validRelease().copy(reviewedBy = " ")))
        assertNotNull(GameReleaseValidator.validate(validRelease().copy(reviewedOn = "yesterday")))
        assertNotNull(GameReleaseValidator.validate(validRelease().copy(reviewedOn = "2026-02-30")))
        assertNotNull(GameReleaseValidator.validate(validRelease().copy(reviewedOn = "2026-2-3")))
    }

    @Test
    fun redistributionPermissionIsMandatory() {
        val release = validRelease().copy(redistributionAllowed = false)
        assertNotNull(GameReleaseValidator.validate(release))
    }

    @Test
    fun publicHttpsLicenseEvidenceIsMandatory() {
        val release = validRelease().copy(licenseEvidenceUrl = "http://example.org/license")
        assertNotNull(GameReleaseValidator.validate(release))
        assertNotNull(
            GameReleaseValidator.validate(
                validRelease().copy(licenseEvidenceUrl = "https://user@example.org/license"),
            ),
        )
    }

    @Test
    fun sha256MustContainExactly64HexCharacters() {
        val release = validRelease().copy(sha256 = "not-a-checksum")
        assertNotNull(GameReleaseValidator.validate(release))
    }

    @Test
    fun unsafeAndPartialFilenamesAreRejected() {
        assertNotNull(GameReleaseValidator.validate(validRelease().copy(fileName = "../game.rom")))
        assertNotNull(GameReleaseValidator.validate(validRelease().copy(fileName = "game.rom.part")))
    }

    @Test
    fun onlyHttpsDownloadUrlsAreAccepted() {
        val release = validRelease().copy(downloadUrl = "http://downloads.example.org/game.rom")
        assertNotNull(GameReleaseValidator.validate(release))
        assertNotNull(
            GameReleaseValidator.validate(
                validRelease().copy(downloadUrl = "https://user:password@downloads.example.org/game.rom"),
            ),
        )
    }

    @Test
    fun downloadHostMustBeExplicitlyApproved() {
        val release = validRelease().copy(downloadUrl = "https://other.example.org/game.rom")
        assertNotNull(GameReleaseValidator.validate(release))
    }

    @Test
    fun approvedHostMatchingIsCaseInsensitive() {
        val release = validRelease().copy(
            downloadUrl = "https://DOWNLOADS.EXAMPLE.ORG/game.rom",
            approvedDownloadHosts = setOf("downloads.example.org"),
        )
        assertNull(GameReleaseValidator.validate(release))
    }

    @Test
    fun incompleteMetadataIsRejected() {
        val release = validRelease().copy(title = " ")
        assertNotNull(GameReleaseValidator.validate(release))
    }

    private fun validRelease() = VerifiedGameRelease(
        id = "test-homebrew",
        title = "Test Homebrew",
        platform = "Test Console",
        developerName = "Test Developer",
        sourcePageUrl = "https://example.org/game",
        reviewedOn = "2026-12-01",
        reviewedBy = "CouchRetro maintainer",
        fileName = "test-homebrew.rom",
        downloadUrl = "https://downloads.example.org/test-homebrew.rom",
        sha256 = "a".repeat(64),
        licenseName = "Explicit redistribution grant",
        licenseEvidenceUrl = "https://example.org/license",
        redistributionAllowed = true,
        approvedDownloadHosts = setOf("downloads.example.org"),
    )
}
