package com.example.util

import com.example.model.Customer
import com.example.model.CustomerPayment
import com.example.model.PaymentMethod
import com.example.model.RepairBill
import com.example.model.ShopProfile
import com.example.model.ShopServiceType
import org.json.JSONArray
import org.json.JSONObject

data class ShopBackupPayload(
    val exportedAtMillis: Long,
    val shopProfile: ShopProfile?,
    val customers: List<Customer>,
    val bills: List<RepairBill>,
    val payments: List<CustomerPayment>
)

object BackupSerializer {

    private const val BACKUP_VERSION = 1

    fun toJsonString(
        profile: ShopProfile?,
        customers: List<Customer>,
        bills: List<RepairBill>,
        payments: List<CustomerPayment>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject().apply {
            put("app", "R.P Phone Repair")
            put("version", BACKUP_VERSION)
            put("exportedAtMillis", exportedAtMillis)

            if (profile != null) {
                put("shopProfile", JSONObject().apply {
                    put("shopName", profile.shopName)
                    put("ownerName", profile.ownerName)
                    put("registeredMobile", profile.registeredMobile)
                    put("mobileVerified", profile.mobileVerified)
                    put("email", profile.email ?: JSONObject.NULL)
                    put("shopAddress", profile.shopAddress ?: JSONObject.NULL)
                })
            }

            val customersArray = JSONArray()
            customers.forEach { c ->
                customersArray.put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("mobile", c.mobile)
                    put("altMobile", c.altMobile ?: JSONObject.NULL)
                    put("mohalla", c.mohalla)
                    put("totalBilled", c.totalBilled)
                    put("totalPaid", c.totalPaid)
                    put("outstandingBalance", c.outstandingBalance)
                    put("softDeleted", c.softDeleted)
                })
            }
            put("customers", customersArray)

            val billsArray = JSONArray()
            bills.forEach { b ->
                billsArray.put(JSONObject().apply {
                    put("id", b.id)
                    put("customerId", b.customerId)
                    put("customerName", b.customerName)
                    put("customerMobile", b.customerMobile)
                    put("serviceType", b.serviceType)
                    put("serviceTitle", b.serviceTitle)
                    put("deviceModel", b.deviceModel ?: JSONObject.NULL)
                    put("notes", b.notes ?: JSONObject.NULL)
                    put("totalAmount", b.totalAmount)
                    put("paidAmount", b.paidAmount)
                    put("remainingAmount", b.remainingAmount)
                    put("clientRequestId", b.clientRequestId)
                    put("billDateMillis", b.billDateMillis)
                    put("softDeleted", b.softDeleted)
                })
            }
            put("bills", billsArray)

            val paymentsArray = JSONArray()
            payments.forEach { p ->
                paymentsArray.put(JSONObject().apply {
                    put("id", p.id)
                    put("customerId", p.customerId)
                    put("customerName", p.customerName)
                    put("customerMobile", p.customerMobile)
                    put("billId", p.billId ?: JSONObject.NULL)
                    put("amount", p.amount)
                    put("paymentMethod", p.paymentMethod)
                    put("notes", p.notes ?: JSONObject.NULL)
                    put("clientRequestId", p.clientRequestId)
                    put("paymentDateMillis", p.paymentDateMillis)
                    put("softDeleted", p.softDeleted)
                })
            }
            put("payments", paymentsArray)
        }
        return root.toString(2)
    }

    fun fromJsonString(json: String, targetUserId: String): Result<ShopBackupPayload> = try {
        val root = JSONObject(json)
        val exportedAt = root.optLong("exportedAtMillis", System.currentTimeMillis())

        val profileObj = root.optJSONObject("shopProfile")
        val profile = profileObj?.let { p ->
            ShopProfile(
                userId = targetUserId,
                shopName = p.optString("shopName", "R.P Phone Repair").ifBlank { "R.P Phone Repair" },
                ownerName = p.optString("ownerName", "Shop Owner").ifBlank { "Shop Owner" },
                registeredMobile = p.optString("registeredMobile", ""),
                mobileVerified = p.optBoolean("mobileVerified", false),
                email = p.optNullableString("email"),
                shopAddress = p.optNullableString("shopAddress")
            )
        }

        val customers = mutableListOf<Customer>()
        val customersArr = root.optJSONArray("customers") ?: JSONArray()
        for (i in 0 until customersArr.length()) {
            val obj = customersArr.getJSONObject(i)
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
            val mobile = obj.optString("mobile").takeIf { it.length >= 6 } ?: continue
            customers.add(
                Customer(
                    id = id,
                    userId = targetUserId,
                    name = name.take(100),
                    mobile = mobile.take(15),
                    altMobile = obj.optNullableString("altMobile")?.take(15),
                    mohalla = obj.optString("mohalla", "").take(150),
                    totalBilled = obj.optLong("totalBilled", 0L).coerceAtLeast(0L),
                    totalPaid = obj.optLong("totalPaid", 0L).coerceAtLeast(0L),
                    outstandingBalance = obj.optLong("outstandingBalance", 0L),
                    softDeleted = obj.optBoolean("softDeleted", false)
                )
            )
        }

        val bills = mutableListOf<RepairBill>()
        val billsArr = root.optJSONArray("bills") ?: JSONArray()
        for (i in 0 until billsArr.length()) {
            val obj = billsArr.getJSONObject(i)
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val customerId = obj.optString("customerId").takeIf { it.isNotBlank() } ?: continue
            val total = obj.optLong("totalAmount", 0L).coerceAtLeast(1L)
            val paid = obj.optLong("paidAmount", 0L).coerceIn(0L, total)
            val service = ShopServiceType.fromName(obj.optString("serviceType"))
            bills.add(
                RepairBill(
                    id = id,
                    userId = targetUserId,
                    customerId = customerId,
                    customerName = obj.optString("customerName", "Customer").ifBlank { "Customer" }.take(100),
                    customerMobile = obj.optString("customerMobile", "0000000000").ifBlank { "0000000000" }.take(15),
                    serviceType = service.name,
                    serviceTitle = obj.optString("serviceTitle", service.displayName).ifBlank { service.displayName }.take(100),
                    deviceModel = obj.optNullableString("deviceModel")?.take(80),
                    notes = obj.optNullableString("notes")?.take(300),
                    totalAmount = total,
                    paidAmount = paid,
                    remainingAmount = total - paid,
                    clientRequestId = obj.optString("clientRequestId", id).ifBlank { id }.take(64),
                    billDateMillis = obj.optLong("billDateMillis", System.currentTimeMillis()).coerceAtLeast(0L),
                    softDeleted = obj.optBoolean("softDeleted", false)
                )
            )
        }

        val payments = mutableListOf<CustomerPayment>()
        val paymentsArr = root.optJSONArray("payments") ?: JSONArray()
        for (i in 0 until paymentsArr.length()) {
            val obj = paymentsArr.getJSONObject(i)
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val customerId = obj.optString("customerId").takeIf { it.isNotBlank() } ?: continue
            val amount = obj.optLong("amount", 0L).coerceAtLeast(1L)
            val method = PaymentMethod.fromName(obj.optString("paymentMethod"))
            payments.add(
                CustomerPayment(
                    id = id,
                    userId = targetUserId,
                    customerId = customerId,
                    customerName = obj.optString("customerName", "Customer").ifBlank { "Customer" }.take(100),
                    customerMobile = obj.optString("customerMobile", "0000000000").ifBlank { "0000000000" }.take(15),
                    billId = obj.optNullableString("billId"),
                    amount = amount,
                    paymentMethod = method.name,
                    notes = obj.optNullableString("notes")?.take(200),
                    clientRequestId = obj.optString("clientRequestId", id).ifBlank { id }.take(64),
                    paymentDateMillis = obj.optLong("paymentDateMillis", System.currentTimeMillis()).coerceAtLeast(0L),
                    softDeleted = obj.optBoolean("softDeleted", false)
                )
            )
        }

        Result.success(
            ShopBackupPayload(
                exportedAtMillis = exportedAt,
                shopProfile = profile,
                customers = customers,
                bills = bills,
                payments = payments
            )
        )
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key, "").trim()
        return value.takeIf { it.isNotEmpty() }
    }
}
