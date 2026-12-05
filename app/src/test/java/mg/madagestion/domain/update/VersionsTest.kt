package mg.madagestion.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test fun newerPatch() = assertTrue(Versions.isNewer("v0.5.1", "0.5.0"))
    @Test fun sameVersion() = assertFalse(Versions.isNewer("v0.5.0", "0.5.0"))
    @Test fun olderVersion() = assertFalse(Versions.isNewer("0.4.9", "0.5.0"))
    @Test fun numericNotTextual() = assertTrue(Versions.isNewer("0.10.0", "0.9.0"))
    @Test fun differentLengths() { assertTrue(Versions.isNewer("1.0.1", "1.0")); assertFalse(Versions.isNewer("1.0", "1.0.0")) }
    @Test fun suffixIgnored() = assertEquals(listOf(0, 6, 0), Versions.parse("v0.6.0-beta"))
}
