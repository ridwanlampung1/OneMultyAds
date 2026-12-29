package com.ridwanlampung1.onemultyads

object AdPolicyHelper {

    private val ADMOB_UNIT_ID_REGEX = Regex("^ca-app-pub-\\d+/\\d+$")

    fun isValidAdMobUnitId(adUnitId: String): Boolean {
        return ADMOB_UNIT_ID_REGEX.matches(adUnitId.trim())
    }

    fun resolveAdMobUnitId(
        requestedUnitId: String,
        defaultUnitId: String,
        isBackup: Boolean
    ): String {
        val rawUnitId = if (requestedUnitId.isBlank() || !requestedUnitId.startsWith("ca-app-pub")) {
            defaultUnitId
        } else {
            requestedUnitId
        }
        return if (isBackup && rawUnitId.endsWith("x", ignoreCase = true)) {
            rawUnitId.dropLast(1).trim()
        } else {
            rawUnitId.trim()
        }
    }

    fun resolvePangleSlotId(
        requestedSlotId: String,
        backupSlotId: String,
        defaultSlotId: String
    ): String {
        val rawSlotId = when {
            requestedSlotId.isNotBlank() && !requestedSlotId.startsWith("ca-app-pub") -> requestedSlotId
            backupSlotId.isNotBlank() && !backupSlotId.startsWith("ca-app-pub") -> backupSlotId
            else -> defaultSlotId
        }
        var cleanSlotId = rawSlotId.trim()
        if (cleanSlotId.endsWith("x", ignoreCase = true)) {
            cleanSlotId = cleanSlotId.dropLast(1).trim()
        }
        return cleanSlotId
    }

    fun canFallbackToBackup(
        isBackup: Boolean,
        failedNetwork: String,
        failedUnitId: String,
        backupNetwork: String,
        backupUnitId: String
    ): Boolean {
        if (isBackup || !AdInitializer.isNetworkEnabled(backupNetwork)) {
            return false
        }
        val failedNet = failedNetwork.trim().uppercase()
        val backupNet = backupNetwork.trim().uppercase()
        if (backupNet != failedNet) {
            return true
        }

        val normalizedFailedUnit = normalizeUnitIdForComparison(failedNet, failedUnitId, isBackup = false)
        val normalizedBackupUnit = normalizeUnitIdForComparison(backupNet, backupUnitId, isBackup = true)
        return normalizedBackupUnit.isNotBlank() && normalizedBackupUnit != normalizedFailedUnit
    }

    private fun normalizeUnitIdForComparison(
        network: String,
        unitId: String,
        isBackup: Boolean
    ): String {
        var normalized = unitId.trim()
        val shouldStripTrailingX = when (network) {
            "ADMOB" -> isBackup
            "PANGLE" -> true
            else -> false
        }
        if (shouldStripTrailingX && normalized.endsWith("x", ignoreCase = true)) {
            normalized = normalized.dropLast(1).trim()
        }
        return normalized
    }
}
