package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.model.ShopServiceType

object SmsHelper {

    fun buildBillSmsMessage(
        shopName: String = "R.P Phone Repair",
        billAmount: Long,
        serviceType: ShopServiceType,
        paidAmount: Long,
        remainingUdhaar: Long
    ): String {
        val safeRemaining = remainingUdhaar.coerceAtLeast(0L)
        return "Namaste! $shopName par aapka ₹$billAmount ka ${serviceType.smsLabel} bill bana hai. Paid ₹$paidAmount, Remaining ₹$safeRemaining. Dhanyavaad!"
    }

    fun buildPaymentSmsMessage(
        shopName: String = "R.P Phone Repair",
        paidAmount: Long,
        remainingUdhaar: Long
    ): String {
        val safeRemaining = remainingUdhaar.coerceAtLeast(0L)
        return "Namaste! $shopName par aapka ₹$paidAmount ka payment receive hua hai. Remaining Udhaar ₹$safeRemaining. Dhanyavaad!"
    }

    fun buildReminderSmsMessage(
        shopName: String = "R.P Phone Repair",
        customerName: String,
        remainingUdhaar: Long
    ): String {
        val safeRemaining = remainingUdhaar.coerceAtLeast(0L)
        return "Namaste $customerName ji! $shopName par aapka ₹$safeRemaining Udhaar baaki hai. Kripya jaldi jama karein. Dhanyavaad!"
    }

    fun openSmsComposer(context: Context, mobileNumber: String, message: String): Boolean {
        val cleanNumber = mobileNumber.trim()
        if (cleanNumber.isEmpty()) return false
        val uri = Uri.parse("smsto:${Uri.encode(cleanNumber)}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
