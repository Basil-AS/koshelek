package app.koshelek.retail

/** Official OtpAuthBody.number is nullable and maps to the optional stored card number. */
internal data class VkusVillOtpAuthPayload(val phone: String, val number: String?)

internal fun vkusVillOtpAuthPayload(phone: String, storedCardNumber: String?): VkusVillOtpAuthPayload =
    VkusVillOtpAuthPayload(phone, storedCardNumber?.takeIf(String::isNotBlank))

/** Preserve only the guest-card material needed to request another OTP after account auth expires. */
internal fun vkusVillSessionAfterAuthExpiry(values: Map<String, String?>): Map<String, String> =
    listOf("anonymousNumber", "anonymousToken").mapNotNull { key ->
        values[key]?.takeIf(String::isNotBlank)?.let { key to it }
    }.toMap()
