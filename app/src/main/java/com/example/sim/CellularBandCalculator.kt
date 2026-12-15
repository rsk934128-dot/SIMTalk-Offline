package com.example.sim

import java.util.Locale

data class RfChannelMetrics(
    val bandLabel: String = "",
    val frequencyMhz: Double? = null,
    val channelNumber: Int? = null,
    val channelLabel: String = "ARFCN",
    val bandwidthMhz: List<Double> = emptyList(),
    val duplexMode: String = "",
    val mccMnc: String = "",
    val rsrpDbm: Int? = null,
    val rsrqDb: Int? = null,
    val sinrDb: Int? = null
) {
    val formattedFrequency: String
        get() = frequencyMhz?.let { String.format(Locale.US, "%.1f MHz", it) } ?: "--"

    val formattedBandwidth: String
        get() = if (bandwidthMhz.isEmpty()) {
            "--"
        } else {
            bandwidthMhz.joinToString(" + ") { bw ->
                if (bw % 1.0 == 0.0) "${bw.toInt()} MHz"
                else String.format(Locale.US, "%.1f MHz", bw)
            }
        }
}

object CellularBandCalculator {

    private data class LteBandSpec(
        val band: Int,
        val name: String,
        val fDlLow: Double,
        val nOffsDl: Int,
        val minEarfcn: Int,
        val maxEarfcn: Int,
        val duplex: String
    )

    private val lteBands = listOf(
        LteBandSpec(1, "B1 (2100)", 2110.0, 0, 0, 599, "FDD"),
        LteBandSpec(2, "B2 (1900 PCS)", 1930.0, 600, 600, 1199, "FDD"),
        LteBandSpec(3, "B3 (1800+)", 1805.0, 1200, 1200, 1949, "FDD"),
        LteBandSpec(4, "B4 (AWS-1)", 2110.0, 1950, 1950, 2399, "FDD"),
        LteBandSpec(5, "B5 (850)", 869.0, 2400, 2400, 2649, "FDD"),
        LteBandSpec(7, "B7 (2600)", 2620.0, 2750, 2750, 3449, "FDD"),
        LteBandSpec(8, "B8 (900)", 925.0, 3450, 3450, 3799, "FDD"),
        LteBandSpec(12, "B12 (700 ac)", 729.0, 5010, 5010, 5179, "FDD"),
        LteBandSpec(13, "B13 (700 c)", 746.0, 5180, 5180, 5279, "FDD"),
        LteBandSpec(17, "B17 (700 bc)", 734.0, 5730, 5730, 5849, "FDD"),
        LteBandSpec(20, "B20 (800 DD)", 791.0, 6150, 6150, 6449, "FDD"),
        LteBandSpec(25, "B25 (1900+)", 1930.0, 8040, 8040, 8689, "FDD"),
        LteBandSpec(26, "B26 (850+)", 859.0, 8690, 8690, 9039, "FDD"),
        LteBandSpec(28, "B28 (700 APT)", 758.0, 9210, 9210, 9659, "FDD"),
        LteBandSpec(38, "B38 (2600 TD)", 2570.0, 37750, 37750, 38249, "TDD"),
        LteBandSpec(40, "B40 (2300 TD)", 2300.0, 38650, 38650, 39649, "TDD"),
        LteBandSpec(41, "B41 (2500 TD)", 2496.0, 39650, 39650, 41589, "TDD"),
        LteBandSpec(66, "B66 (AWS-3)", 2110.0, 66436, 66436, 67335, "FDD"),
        LteBandSpec(71, "B71 (600)", 617.0, 68586, 68586, 68935, "FDD")
    )

    fun decodeChannel(
        networkTypeLabel: String,
        channelNumber: Int?,
        explicitBand: String? = null,
        duplexOverride: String = "",
        bandwidthsKhz: IntArray? = null,
        mccMnc: String = "",
        rsrpDbm: Int? = null,
        rsrqDb: Int? = null,
        sinrDb: Int? = null
    ): RfChannelMetrics {
        val bwMhz = bandwidthsKhz
            ?.filter { it > 0 }
            ?.map { it / 1000.0 }
            .orEmpty()

        if (channelNumber == null || channelNumber <= 0) {
            return RfChannelMetrics(
                bandLabel = explicitBand.orEmpty().ifBlank { defaultBandHint(networkTypeLabel) },
                channelLabel = channelCodeName(networkTypeLabel),
                bandwidthMhz = bwMhz,
                duplexMode = duplexOverride,
                mccMnc = mccMnc,
                rsrpDbm = rsrpDbm,
                rsrqDb = rsrqDb,
                sinrDb = sinrDb
            )
        }

        return when {
            networkTypeLabel.contains("5G", ignoreCase = true) -> {
                val freq = nrArfcnToMhz(channelNumber)
                val band = explicitBand?.takeIf { it.isNotBlank() } ?: nrFreqToBand(freq)
                RfChannelMetrics(
                    bandLabel = band,
                    frequencyMhz = freq,
                    channelNumber = channelNumber,
                    channelLabel = "NR-ARFCN",
                    bandwidthMhz = bwMhz,
                    duplexMode = duplexOverride.ifBlank { nrDuplexHint(band) },
                    mccMnc = mccMnc,
                    rsrpDbm = rsrpDbm,
                    rsrqDb = rsrqDb,
                    sinrDb = sinrDb
                )
            }
            networkTypeLabel.contains("4G", ignoreCase = true) ||
                networkTypeLabel.contains("LTE", ignoreCase = true) -> {
                val spec = lteBands.firstOrNull { channelNumber in it.minEarfcn..it.maxEarfcn }
                val freq = spec?.let { it.fDlLow + 0.1 * (channelNumber - it.nOffsDl) }
                RfChannelMetrics(
                    bandLabel = explicitBand?.takeIf { it.isNotBlank() } ?: spec?.name ?: "LTE Band",
                    frequencyMhz = freq,
                    channelNumber = channelNumber,
                    channelLabel = "EARFCN",
                    bandwidthMhz = bwMhz,
                    duplexMode = duplexOverride.ifBlank { spec?.duplex.orEmpty() },
                    mccMnc = mccMnc,
                    rsrpDbm = rsrpDbm,
                    rsrqDb = rsrqDb,
                    sinrDb = sinrDb
                )
            }
            networkTypeLabel.contains("3G", ignoreCase = true) ||
                networkTypeLabel.contains("UMTS", ignoreCase = true) -> {
                val (band, freq) = umtsUarfcnToBandAndFreq(channelNumber)
                RfChannelMetrics(
                    bandLabel = explicitBand?.takeIf { it.isNotBlank() } ?: band,
                    frequencyMhz = freq,
                    channelNumber = channelNumber,
                    channelLabel = "UARFCN",
                    bandwidthMhz = if (bwMhz.isEmpty()) listOf(5.0) else bwMhz,
                    duplexMode = duplexOverride.ifBlank { "FDD" },
                    mccMnc = mccMnc,
                    rsrpDbm = rsrpDbm,
                    rsrqDb = rsrqDb,
                    sinrDb = sinrDb
                )
            }
            else -> {
                val (band, freq) = gsmArfcnToBandAndFreq(channelNumber)
                RfChannelMetrics(
                    bandLabel = explicitBand?.takeIf { it.isNotBlank() } ?: band,
                    frequencyMhz = freq,
                    channelNumber = channelNumber,
                    channelLabel = "ARFCN",
                    bandwidthMhz = if (bwMhz.isEmpty()) listOf(0.2) else bwMhz,
                    duplexMode = duplexOverride.ifBlank { "FDD/TDMA" },
                    mccMnc = mccMnc,
                    rsrpDbm = rsrpDbm,
                    rsrqDb = rsrqDb,
                    sinrDb = sinrDb
                )
            }
        }
    }

    private fun nrArfcnToMhz(nRef: Int): Double? = when (nRef) {
        in 0..599_999 -> 0.005 * nRef
        in 600_000..2_016_666 -> 3000.0 + 0.015 * (nRef - 600_000)
        in 2_016_667..3_279_165 -> 24250.08 + 0.060 * (nRef - 2_016_667)
        else -> null
    }

    private fun nrFreqToBand(freqMhz: Double?): String {
        if (freqMhz == null) return "5G NR"
        return when {
            freqMhz in 617.0..652.0 -> "n71 (600)"
            freqMhz in 758.0..803.0 -> "n28 (700)"
            freqMhz in 869.0..894.0 -> "n5 (850)"
            freqMhz in 925.0..960.0 -> "n8 (900)"
            freqMhz in 1805.0..1880.0 -> "n3 (1800)"
            freqMhz in 2110.0..2170.0 -> "n1 (2100)"
            freqMhz in 2300.0..2400.0 -> "n40 (2300)"
            freqMhz in 2496.0..2690.0 -> "n41 (2500)"
            freqMhz in 3300.0..3800.0 -> "n78 (3500)"
            freqMhz in 3800.0..4200.0 -> "n77 (3700)"
            else -> "5G NR"
        }
    }

    private fun nrDuplexHint(band: String): String =
        if (band.startsWith("n40") || band.startsWith("n41") ||
            band.startsWith("n77") || band.startsWith("n78")
        ) "TDD" else "FDD"

    private fun umtsUarfcnToBandAndFreq(uarfcn: Int): Pair<String, Double?> = when (uarfcn) {
        in 10562..10838 -> "Band I (2100)" to (uarfcn * 0.2)
        in 9662..9938 -> "Band II (1900)" to (uarfcn * 0.2)
        in 4357..4458 -> "Band V (850)" to (uarfcn * 0.2 + 670.1)
        in 2937..3088 -> "Band VIII (900)" to (uarfcn * 0.2 + 340.0)
        else -> "3G UMTS" to null
    }

    private fun gsmArfcnToBandAndFreq(arfcn: Int): Pair<String, Double?> = when (arfcn) {
        in 0..124 -> "GSM 900" to (935.0 + 0.2 * arfcn)
        in 975..1023 -> "E-GSM 900" to (935.0 + 0.2 * (arfcn - 1024))
        in 512..885 -> "DCS 1800" to (1805.2 + 0.2 * (arfcn - 512))
        in 128..251 -> "GSM 850" to (869.2 + 0.2 * (arfcn - 128))
        else -> "2G GSM" to null
    }

    private fun defaultBandHint(networkTypeLabel: String): String =
        if (networkTypeLabel.isBlank() || networkTypeLabel == "No Service") "--" else networkTypeLabel

    private fun channelCodeName(networkTypeLabel: String): String = when {
        networkTypeLabel.contains("5G", ignoreCase = true) -> "NR-ARFCN"
        networkTypeLabel.contains("4G", ignoreCase = true) ||
            networkTypeLabel.contains("LTE", ignoreCase = true) -> "EARFCN"
        networkTypeLabel.contains("3G", ignoreCase = true) ||
            networkTypeLabel.contains("UMTS", ignoreCase = true) -> "UARFCN"
        else -> "ARFCN"
    }
}
