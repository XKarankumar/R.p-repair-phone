package com.example.util

import com.example.model.Customer
import com.example.model.CustomerLedger
import com.example.model.CustomerPayment
import com.example.model.HisabSummary
import com.example.model.RepairBill
import com.example.model.ServiceRevenueStat
import com.example.model.ShopServiceType
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object HisabCalculator {

    private val indianLocale = Locale("en", "IN")

    fun formatRupees(amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(indianLocale)
        return if (amount < 0) "-₹${formatter.format(-amount)}" else "₹${formatter.format(amount)}"
    }

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "Just now"
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatDateShort(millis: Long): String {
        if (millis <= 0L) return "-"
        val sdf = SimpleDateFormat("dd MMM", indianLocale)
        return sdf.format(Date(millis))
    }

    fun computeCustomerLedger(
        customer: Customer,
        allBills: List<RepairBill>,
        allPayments: List<CustomerPayment>
    ): CustomerLedger {
        val activeBills = allBills
            .filter { !it.softDeleted && it.customerId == customer.id }
            .sortedByDescending { it.billDateMillis }
        val activePayments = allPayments
            .filter { !it.softDeleted && it.customerId == customer.id }
            .sortedByDescending { it.paymentDateMillis }

        val totalBilled = activeBills.sumOf { it.totalAmount }
        val totalPaid = activePayments.sumOf { it.amount }
        val outstanding = totalBilled - totalPaid

        return CustomerLedger(
            customer = customer,
            bills = activeBills,
            payments = activePayments,
            totalBilled = totalBilled,
            totalPaid = totalPaid,
            outstandingBalance = outstanding
        )
    }

    fun computeShopSummary(
        customers: List<Customer>,
        bills: List<RepairBill>,
        payments: List<CustomerPayment>,
        nowMillis: Long = System.currentTimeMillis()
    ): HisabSummary {
        val activeCustomers = customers.filter { !it.softDeleted }
        val activeCustomerIds = activeCustomers.mapTo(HashSet()) { it.id }

        val activeBills = bills.filter { !it.softDeleted && it.customerId in activeCustomerIds }
        val activePayments = payments.filter { !it.softDeleted && it.customerId in activeCustomerIds }

        val totalSales = activeBills.sumOf { it.totalAmount }
        val totalPayments = activePayments.sumOf { it.amount }
        val totalOutstanding = (totalSales - totalPayments).coerceAtLeast(0L)

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val targetYear = cal.get(Calendar.YEAR)
        val targetDayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val targetMonth = cal.get(Calendar.MONTH)

        var todaySales = 0L
        var monthSales = 0L
        for (bill in activeBills) {
            cal.timeInMillis = bill.billDateMillis
            if (cal.get(Calendar.YEAR) == targetYear) {
                if (cal.get(Calendar.MONTH) == targetMonth) {
                    monthSales += bill.totalAmount
                }
                if (cal.get(Calendar.DAY_OF_YEAR) == targetDayOfYear) {
                    todaySales += bill.totalAmount
                }
            }
        }

        var todayPayments = 0L
        var monthPayments = 0L
        for (payment in activePayments) {
            cal.timeInMillis = payment.paymentDateMillis
            if (cal.get(Calendar.YEAR) == targetYear) {
                if (cal.get(Calendar.MONTH) == targetMonth) {
                    monthPayments += payment.amount
                }
                if (cal.get(Calendar.DAY_OF_YEAR) == targetDayOfYear) {
                    todayPayments += payment.amount
                }
            }
        }

        val billedByCustomer = activeBills.groupBy { it.customerId }
            .mapValues { (_, list) -> list.sumOf { it.totalAmount } }
        val paidByCustomer = activePayments.groupBy { it.customerId }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val pendingCount = activeCustomers.count { c ->
            val billed = billedByCustomer[c.id] ?: 0L
            val paid = paidByCustomer[c.id] ?: 0L
            (billed - paid) > 0L
        }

        val serviceStats = ShopServiceType.entries.mapNotNull { service ->
            val matching = activeBills.filter { it.resolvedServiceType() == service }
            if (matching.isEmpty()) null
            else ServiceRevenueStat(
                serviceType = service,
                billCount = matching.size,
                totalAmount = matching.sumOf { it.totalAmount }
            )
        }.sortedByDescending { it.totalAmount }

        return HisabSummary(
            totalSales = totalSales,
            totalPayments = totalPayments,
            totalOutstanding = totalOutstanding,
            todaySales = todaySales,
            todayPayments = todayPayments,
            monthSales = monthSales,
            monthPayments = monthPayments,
            activeCustomerCount = activeCustomers.size,
            pendingUdhaarCustomers = pendingCount,
            serviceStats = serviceStats
        )
    }

    fun filterCustomers(
        customers: List<Customer>,
        query: String
    ): List<Customer> {
        val active = customers.filter { !it.softDeleted }
        val trimmed = query.trim().lowercase(Locale.getDefault())
        if (trimmed.isEmpty()) return active.sortedBy { it.name.lowercase(Locale.getDefault()) }

        return active.filter { c ->
            c.name.lowercase(Locale.getDefault()).contains(trimmed) ||
                c.mobile.lowercase(Locale.getDefault()).contains(trimmed) ||
                (c.altMobile?.lowercase(Locale.getDefault())?.contains(trimmed) == true) ||
                c.mohalla.lowercase(Locale.getDefault()).contains(trimmed)
        }.sortedBy { it.name.lowercase(Locale.getDefault()) }
    }
}
