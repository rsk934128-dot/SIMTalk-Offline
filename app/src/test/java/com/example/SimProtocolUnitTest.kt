package com.example

import com.example.data.PhoneNumberNormalizer
import com.example.data.local.DeliveryStatus
import com.example.data.local.PacketType
import com.example.data.local.PeerContactEntity
import com.example.data.local.SimMessageEntity
import com.example.sim.CellularAudioCodec
import com.example.sim.CellularBandCalculator
import com.example.sim.CellularCodecProfile
import com.example.sim.EncryptedBackupEnvelope
import com.example.sim.P2pWireCodec
import com.example.sim.P2pWireFrame
import com.example.sim.SimBackupManager
import com.example.sim.SimCryptoEngine
import com.example.sim.SimPacketProtocol
import com.example.sim.VoiceUdpPacket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimProtocolUnitTest {

    @Test
    fun packetEncodeDecode_roundTripsMsgPttAndRing() {
        val msgEncoded = SimPacketProtocol.encode(PacketType.MSG, "Reached safely")
        assertEquals(PacketType.MSG to "Reached safely", SimPacketProtocol.decode(msgEncoded))

        val pttEncoded = SimPacketProtocol.encode(PacketType.PTT, "আমি এখন ফ্রি আছি")
        assertEquals(PacketType.PTT to "আমি এখন ফ্রি আছি", SimPacketProtocol.decode(pttEncoded))

        val ringEncoded = SimPacketProtocol.encode(PacketType.RING, "")
        val ringDecoded = SimPacketProtocol.decode(ringEncoded)
        assertEquals(PacketType.RING, ringDecoded?.first)
    }

    @Test
    fun packetDecode_ignoresUnrelatedCarrierMessages() {
        assertNull(SimPacketProtocol.decode("Your balance is 12.50 TK"))
    }

    @Test
    fun e2eeAesGcm_roundTripsWirePacketsAndRejectsWrongKey() {
        val secret = SimCryptoEngine.generateRandomSessionKeyBase64()
        val wrongSecret = SimCryptoEngine.generateRandomSessionKeyBase64()
        val plaintext = "Secret SIM Payload • উত্তর গেটে এসো"

        val encryptedA = SimCryptoEngine.encryptText(plaintext, secret)
        val encryptedB = SimCryptoEngine.encryptText(plaintext, secret)
        assertNotNull(encryptedA)
        assertNotNull(encryptedB)
        // Fresh 96-bit IV guarantees distinct ciphertext on identical plaintext
        assertNotEquals(encryptedA!!.cipherBase64, encryptedB!!.cipherBase64)

        val wirePacket = SimPacketProtocol.encodeEncrypted(PacketType.PTT, encryptedA.cipherBase64)
        val decoded = SimPacketProtocol.decodeDetailed(wirePacket)
        assertTrue(decoded is SimPacketProtocol.DecodedPacket.Encrypted)
        val encPacket = decoded as SimPacketProtocol.DecodedPacket.Encrypted
        assertEquals(PacketType.PTT, encPacket.type)

        assertEquals(plaintext, SimCryptoEngine.decryptText(encPacket.cipherBase64, secret))
        assertNull(SimCryptoEngine.decryptText(encPacket.cipherBase64, wrongSecret))
    }

    @Test
    fun ecdhKeyExchange_derivesMatchingSharedSecretOverSimWire() {
        val aliceKeys = SimCryptoEngine.generateEcKeyPair()
        val bobKeys = SimCryptoEngine.generateEcKeyPair()

        val aliceWire = SimPacketProtocol.encodeKeyExchange(
            SimCryptoEngine.encodePublicKeyBase64(aliceKeys)
        )
        val bobWire = SimPacketProtocol.encodeKeyExchange(
            SimCryptoEngine.encodePublicKeyBase64(bobKeys)
        )

        val decodedAlice = SimPacketProtocol.decodeDetailed(aliceWire) as SimPacketProtocol.DecodedPacket.KeyExchange
        val decodedBob = SimPacketProtocol.decodeDetailed(bobWire) as SimPacketProtocol.DecodedPacket.KeyExchange

        val bobDerived = SimCryptoEngine.deriveEcdhSharedSecretBase64(
            bobKeys.private,
            decodedAlice.publicKeyBase64
        )
        val aliceDerived = SimCryptoEngine.deriveEcdhSharedSecretBase64(
            aliceKeys.private,
            decodedBob.publicKeyBase64
        )

        assertNotNull(bobDerived)
        assertEquals(aliceDerived, bobDerived)
        assertEquals(
            SimCryptoEngine.computeFingerprint(aliceDerived!!),
            SimCryptoEngine.computeFingerprint(bobDerived!!)
        )

        val msg = SimCryptoEngine.encryptText("ECDH confirmed", aliceDerived)!!
        assertEquals("ECDH confirmed", SimCryptoEngine.decryptText(msg.cipherBase64, bobDerived))
    }

    @Test
    fun phoneNumberNormalizer_matchesWithAndWithoutCountryCode() {
        assertEquals("+8801712345678", PhoneNumberNormalizer.clean("+880 1712-345678"))
        assertTrue(PhoneNumberNormalizer.areEquivalent("+8801712345678", "01712345678"))
        assertFalse(PhoneNumberNormalizer.areEquivalent("01712345678", "01812345678"))
    }

    @Test
    fun cellularBandCalculator_decodesLte5gAndGsmFrequencies() {
        val lte = CellularBandCalculator.decodeChannel(
            networkTypeLabel = "4G LTE",
            channelNumber = 1600,
            bandwidthsKhz = intArrayOf(20_000)
        )
        assertEquals("B3 (1800+)", lte.bandLabel)
        assertEquals("EARFCN", lte.channelLabel)
        assertEquals("FDD", lte.duplexMode)
        assertEquals("1845.0 MHz", lte.formattedFrequency)
        assertEquals("20 MHz", lte.formattedBandwidth)

        val nr = CellularBandCalculator.decodeChannel(
            networkTypeLabel = "5G NR",
            channelNumber = 636666,
            bandwidthsKhz = intArrayOf(100_000)
        )
        assertEquals("n78 (3500)", nr.bandLabel)
        assertEquals("NR-ARFCN", nr.channelLabel)
        assertEquals("TDD", nr.duplexMode)
        assertEquals("3550.0 MHz", nr.formattedFrequency)
        assertEquals("100 MHz", nr.formattedBandwidth)

        val gsm = CellularBandCalculator.decodeChannel(
            networkTypeLabel = "2G GSM",
            channelNumber = 50
        )
        assertEquals("GSM 900", gsm.bandLabel)
        assertEquals("945.0 MHz", gsm.formattedFrequency)
    }

    @Test
    fun encryptedBackup_roundTripsAndRejectsWrongPasswordOrTampering() {
        val contacts = listOf(
            PeerContactEntity(
                phoneNumber = "+8801712345678",
                displayName = "Alpha Field",
                deviceAlias = "NORTH-01",
                isE2eeEnabled = true,
                sharedSecretBase64 = SimCryptoEngine.generateRandomSessionKeyBase64(),
                keyFingerprint = "A1B2-C3D4"
            )
        )
        val messages = listOf(
            SimMessageEntity(
                id = 1L,
                peerNumber = "+8801712345678",
                body = "Checkpoint Alpha cleared • নিরাপদে পৌঁছেছি",
                packetType = PacketType.PTT,
                isIncoming = true,
                deliveryStatus = DeliveryStatus.RECEIVED,
                simSlot = 0,
                isEncrypted = true,
                wireCiphertext = "[ST:E2E:PTT] sampleWireCipher",
                timestamp = 1700000000000L
            )
        )

        val exportA = SimBackupManager.createEncryptedBackupJson(
            contacts = contacts,
            messages = messages,
            password = "StrongBackupPass#99",
            iterations = 2_000
        ).getOrThrow()

        val exportB = SimBackupManager.createEncryptedBackupJson(
            contacts = contacts,
            messages = messages,
            password = "StrongBackupPass#99",
            iterations = 2_000
        ).getOrThrow()

        assertNotEquals(exportA.first, exportB.first)
        assertFalse(exportA.first.contains("Checkpoint Alpha cleared"))

        val header = SimBackupManager.inspectBackupHeader(exportA.first)
        assertNotNull(header)
        assertEquals(EncryptedBackupEnvelope.FORMAT_ID, header!!.format)
        assertEquals(1, header.recordHintCount)

        val decrypted = SimBackupManager.decryptBackupJson(
            envelopeJson = exportA.first,
            password = "StrongBackupPass#99"
        ).getOrThrow()
        assertEquals(1, decrypted.messages.size)
        assertEquals("Checkpoint Alpha cleared • নিরাপদে পৌঁছেছি", decrypted.messages.first().body)
        assertEquals("NORTH-01", decrypted.contacts.first().deviceAlias)

        val wrongPw = SimBackupManager.decryptBackupJson(exportA.first, "WrongPass123")
        assertTrue(wrongPw.isFailure)

        val tampered = exportA.first.replace(header.ciphertextBase64.take(8), "AAAAAAAA")
        val tamperResult = SimBackupManager.decryptBackupJson(tampered, "StrongBackupPass#99")
        assertTrue(tamperResult.isFailure)
    }

    @Test
    fun cellularAudioCodec_filtersAndPacketizesWalkieBroadcasts() {
        val raw = ShortArray(16_000) { idx ->
            ((idx % 40) * 350 - 7000).toShort()
        }

        val gsmOut = CellularAudioCodec.processForCellularChannel(
            pcmSamples = raw,
            sourceRateHz = 16_000,
            profile = CellularCodecProfile.GSM_FR,
            signalDbm = -75
        )
        assertEquals(8000, gsmOut.sampleRateHz)
        assertEquals(8000, gsmOut.samples.size)
        assertTrue(gsmOut.frameCount >= 45)
        assertTrue(gsmOut.encodedBytes > 1000)
        assertTrue(gsmOut.estimatedSnrDb >= 20)

        val weakBurst = CellularAudioCodec.synthesizePeerBroadcastBurst(
            profile = CellularCodecProfile.AMR_WB,
            signalDbm = -112,
            durationMs = 1000L
        )
        assertEquals(16000, weakBurst.sampleRateHz)
        assertTrue(weakBurst.samples.isNotEmpty())
        assertTrue(weakBurst.estimatedSnrDb < gsmOut.estimatedSnrDb)
    }

    @Test
    fun p2pWireCodec_roundTripsTextAndPcmAudioFrames() {
        val originalSamples = shortArrayOf(-12345, -1, 0, 512, 16384, 32767)
        val pcmB64 = P2pWireCodec.encodeSamplesToBase64(originalSamples)
        assertTrue(pcmB64.isNotBlank())

        val frame = P2pWireFrame(
            type = "AUDIO",
            nodeId = "node-abc123",
            senderName = "Galaxy Field",
            senderNumber = "99004821",
            channelNumber = 2,
            channelName = "Field Team Bravo",
            codecLabel = "AMR-WB",
            bandLabel = "Wi-Fi P2P Free",
            snrDb = 24,
            sampleRateHz = 16000,
            pcmBase64 = pcmB64
        )
        val encodedJson = P2pWireCodec.encodeFrame(frame)
        val decodedFrame = P2pWireCodec.decodeFrame(encodedJson)
        assertNotNull(decodedFrame)
        assertEquals("AUDIO", decodedFrame!!.type)
        assertEquals("99004821", decodedFrame.senderNumber)
        assertEquals("Field Team Bravo", decodedFrame.channelName)

        val decodedSamples = P2pWireCodec.decodeBase64ToSamples(decodedFrame.pcmBase64)
        assertEquals(originalSamples.size, decodedSamples.size)
        for (i in originalSamples.indices) {
            assertEquals(originalSamples[i], decodedSamples[i])
        }

        val textFrame = P2pWireFrame(
            type = "MSG",
            nodeId = "node-xyz",
            senderName = "Pixel Peer",
            senderNumber = "99001122",
            packetType = PacketType.MSG.name,
            body = "[ST:MSG] হ্যালো, টাকা ছাড়া মেসেজ!"
        )
        val decodedText = P2pWireCodec.decodeFrame(P2pWireCodec.encodeFrame(textFrame))
        assertNotNull(decodedText)
        assertEquals("[ST:MSG] হ্যালো, টাকা ছাড়া মেসেজ!", decodedText!!.body)
    }

    @Test
    fun voiceUdpPacket_andCallSignalingFrames_roundTripCleanly() {
        val frameSamples = shortArrayOf(-30000, -420, 0, 1024, 28000)
        val packed = VoiceUdpPacket.pack(seq = 42, samples = frameSamples)
        val unpacked = VoiceUdpPacket.unpack(packed)
        assertNotNull(unpacked)
        assertEquals(42, unpacked!!.first)
        assertEquals(frameSamples.size, unpacked.second.size)
        for (i in frameSamples.indices) {
            assertEquals(frameSamples[i], unpacked.second[i])
        }
        assertNull(VoiceUdpPacket.unpack(byteArrayOf(1, 2, 3)))

        val invite = P2pWireFrame(
            type = "CALL_INVITE",
            nodeId = "node-1",
            senderName = "SimTalk A",
            senderNumber = "99001234",
            callId = "call-99"
        )
        val decodedInvite = P2pWireCodec.decodeFrame(P2pWireCodec.encodeFrame(invite))
        assertNotNull(decodedInvite)
        assertEquals("CALL_INVITE", decodedInvite!!.type)
        assertEquals("call-99", decodedInvite.callId)
    }
}
