package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ShopServiceType(
    val displayName: String,
    val smsLabel: String,
    val categoryHint: String
) {
    MOBILE_GLASS("Mobile Glass", "mobile glass", "Tempered / UV Glass"),
    MOBILE_BATTERY("Mobile Battery", "mobile battery", "Original / High-Capacity"),
    MOBILE_FOLDER("Mobile Folder", "mobile folder", "Touch + Combo Folder"),
    DISPLAY("Display", "display", "LCD / AMOLED Replacement"),
    CHARGING_JACK("Charging Jack", "charging jack", "USB-C / Micro Pin Port"),
    MOBILE_REPAIRING("Mobile Repairing", "mobile repairing", "Hardware & Board Service"),
    SPEAKER("Speaker", "speaker", "Ringer / Ear Speaker"),
    MIC("Mic", "mic", "Microphone IC / Strip"),
    SOFTWARE_REPAIR("Software Repair", "software repair", "Flashing / FRP / Unlock"),
    OTHER_ACCESSORIES("Other Accessories", "accessories", "Charger / Cable / Cover");

    companion object {
        fun fromName(raw: String?): ShopServiceType =
            entries.firstOrNull { it.name == raw } ?: MOBILE_REPAIRING
    }
}

enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    CARD("Card"),
    OTHER("Other");

    companion object {
        fun fromName(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

@Keep
@IgnoreExtraProperties
data class ShopProfile(
    val userId: String = "",
    val shopName: String = "R.P Phone Repair",
    val ownerName: String = "",
    val registeredMobile: String = "",
    val mobileVerified: Boolean = false,
    val email: String? = null,
    val shopAddress: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val mobile: String = "",
    val altMobile: String? = null,
    val mohalla: String = "",
    val totalBilled: Long = 0L,
    val totalPaid: Long = 0L,
    val outstandingBalance: Long = 0L,
    val softDeleted: Boolean = false,
    val deletedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RepairBill(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerMobile: String = "",
    val serviceType: String = ShopServiceType.MOBILE_REPAIRING.name,
    val serviceTitle: String = ShopServiceType.MOBILE_REPAIRING.displayName,
    val deviceModel: String? = null,
    val notes: String? = null,
    val totalAmount: Long = 0L,
    val paidAmount: Long = 0L,
    val remainingAmount: Long = 0L,
    val clientRequestId: String = "",
    val billDateMillis: Long = 0L,
    val softDeleted: Boolean = false,
    val deletedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedServiceType(): ShopServiceType = ShopServiceType.fromName(serviceType)
}

@Keep
@IgnoreExtraProperties
data class CustomerPayment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerMobile: String = "",
    val billId: String? = null,
    val amount: Long = 0L,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val notes: String? = null,
    val clientRequestId: String = "",
    val paymentDateMillis: Long = 0L,
    val softDeleted: Boolean = false,
    val deletedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedMethod(): PaymentMethod = PaymentMethod.fromName(paymentMethod)
}

data class CustomerLedger(
    val customer: Customer,
    val bills: List<RepairBill>,
    val payments: List<CustomerPayment>,
    val totalBilled: Long,
    val totalPaid: Long,
    val outstandingBalance: Long
)

data class ServiceRevenueStat(
    val serviceType: ShopServiceType,
    val billCount: Int,
    val totalAmount: Long
)

data class HisabSummary(
    val totalSales: Long = 0L,
    val totalPayments: Long = 0L,
    val totalOutstanding: Long = 0L,
    val todaySales: Long = 0L,
    val todayPayments: Long = 0L,
    val monthSales: Long = 0L,
    val monthPayments: Long = 0L,
    val activeCustomerCount: Int = 0,
    val pendingUdhaarCustomers: Int = 0,
    val serviceStats: List<ServiceRevenueStat> = emptyList()
)
