package `in`.marxen.pocket.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class UpdateKeysTest {

    private val message = "pocket-update-key-test".toByteArray()
    private val signature = Base64.getDecoder().decode(
        "KNDnjHwLySoFesOOtNwtTKbard+DAYVvEyr+L4SLlIG7sU7c2EH/R6o+ASaSBRC4zDPexx9FEUvyZLrrTlGlDQ==",
    )

    @Test
    fun `pinned key id is present`() {
        assertTrue(UpdateKeys.publicKeys().containsKey(UpdateKeys.KEY_ID))
    }

    @Test
    fun `pinned key is a raw 32 byte ed25519 public key`() {
        val key = UpdateKeys.publicKeys().getValue(UpdateKeys.KEY_ID)

        assertEquals(32, key.size)
    }

    @Test
    fun `pinned key verifies a signature from the matching private key`() {
        val key = UpdateKeys.publicKeys().getValue(UpdateKeys.KEY_ID)

        assertTrue(TinkEd25519Verifier().verify(key, message, signature))
    }
}
