package app.koshelek.retail

internal data class MagnitQr(val payload: String, val secondsRemaining: Int)

/** Missing or invalid dynamic parameters must never become an unverified static QR. */
internal fun buildMagnitQr(number: String, key: String?, stepSeconds: Int?, digits: Int?, timeMillis: Long?): MagnitQr? {
    if (number.isBlank() || number == "null" || key.isNullOrBlank() || stepSeconds == null || digits == null || timeMillis == null) return null
    if (stepSeconds !in 1..300 || digits !in 4..10 || timeMillis < 0) return null
    val code = MagnitTotp.generate(key, timeMillis, stepSeconds, digits) ?: return null
    val remaining = stepSeconds - ((timeMillis / 1000L) % stepSeconds).toInt()
    return MagnitQr("E${number}T$code", remaining)
}

internal object MagnitTotp {
    fun generate(hexKey: String, timeMillis: Long, stepSeconds: Int, digits: Int): String? = runCatching {
        require(hexKey.isNotEmpty() && hexKey.length % 2 == 0 && hexKey.all { it.digitToIntOrNull(16) != null })
        require(timeMillis >= 0 && stepSeconds > 0 && digits in 1..10)
        val key = ByteArray(hexKey.length / 2) { index -> hexKey.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
        val counter = (timeMillis / 1000L) / stepSeconds
        val message = ByteArray(8) { index -> (counter ushr (56 - index * 8)).toByte() }
        val mac = javax.crypto.Mac.getInstance("HmacSHA1")
        mac.init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA1"))
        val hash = mac.doFinal(message)
        val offset = hash.last().toInt() and 0x0f
        val binary = ((hash[offset].toInt() and 0x7f) shl 24) or
            ((hash[offset + 1].toInt() and 0xff) shl 16) or
            ((hash[offset + 2].toInt() and 0xff) shl 8) or
            (hash[offset + 3].toInt() and 0xff)
        val modulus = (0 until digits).fold(1L) { value, _ -> value * 10L }
        (binary.toLong() % modulus).toString().padStart(digits, '0')
    }.getOrNull()
}
