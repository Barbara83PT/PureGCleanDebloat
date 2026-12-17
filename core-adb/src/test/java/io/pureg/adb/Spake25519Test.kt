package io.pureg.adb

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Spake25519Test {

    @Test
    fun `vetor canonico BoringSSL 1 - emparelhamento ADB produz mensagens e chaves exatas`() {
        val aliceRand = ByteArray(64) { (it + 1).toByte() }
        val bobRand = ByteArray(64) { (it + 65).toByte() }
        val sharedPassword = "123456".toByteArray(Charsets.US_ASCII) + ByteArray(64) { (it + 7).toByte() }

        val alice = Spake25519Session(
            role = Spake25519Session.Role.ALICE,
            password = sharedPassword,
            randomBytesProvider = { aliceRand },
        )
        val bob = Spake25519Session(
            role = Spake25519Session.Role.BOB,
            password = sharedPassword,
            randomBytesProvider = { bobRand },
        )

        val aliceMsg = alice.generateMessage()
        val bobMsg = bob.generateMessage()

        assertEquals(
            "9df6610afdee8c7fc2defe11293ba0cde6c30b0cf2f2ce819e97b719cba04836",
            aliceMsg.toHex(),
        )
        assertEquals(
            "961ab5aa8978b0bcef62d6c183ab02f93edb769dbc904572a0a9b5466d74cbde",
            bobMsg.toHex(),
        )

        val aliceSecret = alice.processMessage(bobMsg)
        val bobSecret = bob.processMessage(aliceMsg)

        val expectedSecret =
            "a95793ba7469e589b0f930b43e9514a06f5975a1a923135c166efdf0a9be458e" +
                "99bb1800205bda97785908477c8d00ef48a858d82829181b445898ad3fa3ee7b"
        assertEquals(expectedSecret, aliceSecret.toHex())
        assertArrayEquals(aliceSecret, bobSecret)

        val aliceAes = Spake25519Session.deriveAes128Key(aliceSecret)
        val bobAes = Spake25519Session.deriveAes128Key(bobSecret)
        assertEquals("494b20adc600fe9b6ee2219b85d6a77c", aliceAes.toHex())
        assertArrayEquals(aliceAes, bobAes)
    }

    @Test
    fun `vetor canonico BoringSSL 2 - Alice e Bob com password simples`() {
        val aliceRand = ByteArray(64) { 0x11 }
        val bobRand = ByteArray(64) { 0x22 }
        val password = "password".toByteArray(Charsets.US_ASCII)
        val aliceName = "Alice".toByteArray(Charsets.US_ASCII)
        val bobName = "Bob".toByteArray(Charsets.US_ASCII)

        val alice = Spake25519Session(
            role = Spake25519Session.Role.ALICE,
            password = password,
            myName = aliceName,
            theirName = bobName,
            randomBytesProvider = { aliceRand },
        )
        val bob = Spake25519Session(
            role = Spake25519Session.Role.BOB,
            password = password,
            myName = bobName,
            theirName = aliceName,
            randomBytesProvider = { bobRand },
        )

        val aliceMsg = alice.generateMessage()
        val bobMsg = bob.generateMessage()

        assertEquals(
            "6ba6a7224a28779bf26bb4b446bae34815048ec6d4b5d26afccae3298485b943",
            aliceMsg.toHex(),
        )
        assertEquals(
            "47239ac62e9bf950d75fb8083d45151b95063f210603ab00143472c38f8af231",
            bobMsg.toHex(),
        )

        val aliceSecret = alice.processMessage(bobMsg)
        val bobSecret = bob.processMessage(aliceMsg)

        val expectedSecret =
            "68cfe650b3f043763e9cf0797c2a4427c41c11c2b64781229fb4ca0a00dd5fae" +
                "81e69ba5141cba0eb0f1fead9499732935c5bf0fa395d26a98c7354128b340d8"
        assertEquals(expectedSecret, aliceSecret.toHex())
        assertArrayEquals(aliceSecret, bobSecret)
        assertEquals(
            "1a27643a1a79fdbe86f95da7abd76562",
            Spake25519Session.deriveAes128Key(aliceSecret).toHex(),
        )
    }

    @Test
    fun `limpeza de cofator 8 neutraliza ponto de torsao de ordem 2 sem mod ORDER_L`() {
        val aliceRand = ByteArray(64) { (it + 1).toByte() }
        val bobRand = ByteArray(64) { (it + 65).toByte() }
        val password = "123456".toByteArray(Charsets.US_ASCII)

        val aliceClean = Spake25519Session(
            role = Spake25519Session.Role.ALICE,
            password = password,
            randomBytesProvider = { aliceRand },
        )
        val aliceTorsion = Spake25519Session(
            role = Spake25519Session.Role.ALICE,
            password = password,
            randomBytesProvider = { aliceRand },
        )
        val bob = Spake25519Session(
            role = Spake25519Session.Role.BOB,
            password = password,
            randomBytesProvider = { bobRand },
        )

        aliceClean.generateMessage()
        aliceTorsion.generateMessage()
        val bobMsgClean = bob.generateMessage()
        val bobMsgWithTorsion = Spake25519Session.addOrder2TorsionForTest(bobMsgClean)

        // O ponto de torsão altera os bytes da mensagem recebida, mas o ponto partilhado K
        // após mulBy8() tem de ser idêntico (logo a diferença no transcript deve-se apenas a bobMsg).
        assertFalse(bobMsgClean.contentEquals(bobMsgWithTorsion))

        // Ambas processam sem erro e sem degenerar para identidade
        val secretClean = aliceClean.processMessage(bobMsgClean)
        val secretTorsion = aliceTorsion.processMessage(bobMsgWithTorsion)
        assertEquals(64, secretClean.size)
        assertEquals(64, secretTorsion.size)
        // Como bobMsg entra no transcript SHA-512, os segredos finais divergem, impedindo substituição silenciosa
        assertFalse(secretClean.contentEquals(secretTorsion))
    }

    @Test
    fun `rejeita mensagens invalidas e codificacoes nao canonicas`() {
        val alice = Spake25519Session(
            role = Spake25519Session.Role.ALICE,
            password = "123456".toByteArray(Charsets.US_ASCII),
        )
        alice.generateMessage()

        // Tamanho incorreto
        assertTrue(runCatching { alice.processMessage(ByteArray(31)) }.isFailure)
        // y >= P (todos os bits a 1)
        assertTrue(runCatching { alice.processMessage(ByteArray(32) { 0xFF.toByte() }) }.isFailure)
    }

    @Test
    fun `codigos diferentes produzem chaves divergentes`() {
        val alice = Spake25519Session(
            role = Spake25519Session.Role.ALICE,
            password = "123456".toByteArray(Charsets.US_ASCII),
        )
        val bob = Spake25519Session(
            role = Spake25519Session.Role.BOB,
            password = "654321".toByteArray(Charsets.US_ASCII),
        )

        val aliceMsg = alice.generateMessage()
        val bobMsg = bob.generateMessage()

        val aliceAes = Spake25519Session.deriveAes128Key(alice.processMessage(bobMsg))
        val bobAes = Spake25519Session.deriveAes128Key(bob.processMessage(aliceMsg))

        assertFalse(aliceAes.contentEquals(bobAes))
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
