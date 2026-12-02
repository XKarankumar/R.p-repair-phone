package com.example

import com.example.auth.AuthManager
import com.example.model.Customer
import com.example.model.CustomerPayment
import com.example.model.PaymentMethod
import com.example.model.RepairBill
import com.example.model.ShopServiceType
import com.example.util.HisabCalculator
import com.example.util.SmsHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShopBusinessLogicTest {

    @Test
    fun `sms bill message matches expected format for mobile glass 70`() {
        val sms = SmsHelper.buildBillSmsMessage(
            shopName = "R.P Phone Repair",
            billAmount = 70L,
            serviceType = ShopServiceType.MOBILE_GLASS,
            paidAmount = 0L,
            remainingUdhaar = 70L
        )
        assertEquals(
            "Namaste! R.P Phone Repair par aapka ₹70 ka mobile glass bill bana hai. Paid ₹0, Remaining ₹70. Dhanyavaad!",
            sms
        )
    }

    @Test
    fun `sms payment and reminder messages format correctly`() {
        val paySms = SmsHelper.buildPaymentSmsMessage(
            shopName = "R.P Phone Repair",
            paidAmount = 50L,
            remainingUdhaar = 20L
        )
        assertEquals(
            "Namaste! R.P Phone Repair par aapka ₹50 ka payment receive hua hai. Remaining Udhaar ₹20. Dhanyavaad!",
            paySms
        )

        val reminderSms = SmsHelper.buildReminderSmsMessage(
            shopName = "R.P Phone Repair",
            customerName = "Rohan",
            remainingUdhaar = 70L
        )
        assertEquals(
            "Namaste Rohan ji! R.P Phone Repair par aapka ₹70 Udhaar baaki hai. Kripya jaldi jama karein. Dhanyavaad!",
            reminderSms
        )
    }

    @Test
    fun `automatic hisab calculates sales, payments, udhaar, and ignores soft deleted records`() {
        val now = System.currentTimeMillis()
        val customers = listOf(
            Customer(id = "c1", userId = "u1", name = "Rohan", mobile = "9876543210", mohalla = "Station Road"),
            Customer(id = "c2", userId = "u1", name = "Mohan", mobile = "9123456789", mohalla = "Main Bazar"),
            Customer(id = "c3", userId = "u1", name = "Deleted", mobile = "9000000000", mohalla = "Old", softDeleted = true)
        )
        val bills = listOf(
            RepairBill(
                id = "b1", userId = "u1", customerId = "c1", customerName = "Rohan", customerMobile = "9876543210",
                serviceType = ShopServiceType.MOBILE_GLASS.name, serviceTitle = "Mobile Glass",
                totalAmount = 70L, paidAmount = 0L, remainingAmount = 70L, billDateMillis = now
            ),
            RepairBill(
                id = "b2", userId = "u1", customerId = "c2", customerName = "Mohan", customerMobile = "9123456789",
                serviceType = ShopServiceType.DISPLAY.name, serviceTitle = "Display",
                totalAmount = 1500L, paidAmount = 1000L, remainingAmount = 500L, billDateMillis = now
            ),
            RepairBill(
                id = "b_del", userId = "u1", customerId = "c1", customerName = "Rohan", customerMobile = "9876543210",
                serviceType = ShopServiceType.SPEAKER.name, serviceTitle = "Speaker",
                totalAmount = 200L, paidAmount = 0L, remainingAmount = 200L, billDateMillis = now, softDeleted = true
            )
        )
        val payments = listOf(
            CustomerPayment(
                id = "p1", userId = "u1", customerId = "c2", customerName = "Mohan", customerMobile = "9123456789",
                amount = 1000L, paymentMethod = PaymentMethod.UPI.name, paymentDateMillis = now
            ),
            CustomerPayment(
                id = "p2", userId = "u1", customerId = "c1", customerName = "Rohan", customerMobile = "9876543210",
                amount = 20L, paymentMethod = PaymentMethod.CASH.name, paymentDateMillis = now
            )
        )

        val summary = HisabCalculator.computeShopSummary(customers, bills, payments, now)
        assertEquals(1570L, summary.totalSales)
        assertEquals(1020L, summary.totalPayments)
        assertEquals(550L, summary.totalOutstanding)
        assertEquals(2, summary.activeCustomerCount)
        assertEquals(2, summary.pendingUdhaarCustomers)
        assertEquals(1570L, summary.todaySales)
        assertEquals(1020L, summary.todayPayments)

        val rohanLedger = HisabCalculator.computeCustomerLedger(customers[0], bills, payments)
        assertEquals(70L, rohanLedger.totalBilled)
        assertEquals(20L, rohanLedger.totalPaid)
        assertEquals(50L, rohanLedger.outstandingBalance)
    }

    @Test
    fun `customer search matches name, mobile, altMobile, and mohalla`() {
        val customers = listOf(
            Customer(id = "1", name = "Amit Verma", mobile = "9876543210", altMobile = "8888877777", mohalla = "Gandhi Nagar"),
            Customer(id = "2", name = "Suresh Yadav", mobile = "9911223344", mohalla = "Station Road")
        )
        assertEquals(1, HisabCalculator.filterCustomers(customers, "gandhi").size)
        assertEquals(1, HisabCalculator.filterCustomers(customers, "88888").size)
        assertEquals(1, HisabCalculator.filterCustomers(customers, "suresh").size)
        assertEquals(1, HisabCalculator.filterCustomers(customers, "9911").size)
    }

    @Test
    fun `indian phone normalization handles 10 digit and e164 formats`() {
        assertEquals("+919876543210", AuthManager.normalizeIndianPhone("9876543210"))
        assertEquals("+919876543210", AuthManager.normalizeIndianPhone("91 98765-43210"))
        assertEquals("+919876543210", AuthManager.normalizeIndianPhone("+919876543210"))
        assertNull(AuthManager.normalizeIndianPhone("12345"))
    }

    @Test
    fun `all 10 shop services exist`() {
        assertEquals(10, ShopServiceType.entries.size)
    }
}
