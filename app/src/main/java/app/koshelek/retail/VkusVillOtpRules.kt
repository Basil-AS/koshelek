package app.koshelek.retail

/** Official OtpAuthBody.number is nullable and maps to the optional stored card number. */
internal data class VkusVillOtpAuthPayload(val phone: String, val number: String?)

internal fun vkusVillOtpAuthPayload(phone: String, storedCardNumber: String?): VkusVillOtpAuthPayload =
    VkusVillOtpAuthPayload(phone, storedCardNumber?.takeIf(String::isNotBlank))
