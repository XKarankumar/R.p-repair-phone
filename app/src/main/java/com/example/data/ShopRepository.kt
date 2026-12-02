package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.R
import com.example.model.Customer
import com.example.model.CustomerPayment
import com.example.model.PaymentMethod
import com.example.model.RepairBill
import com.example.model.ShopProfile
import com.example.model.ShopServiceType
import com.example.util.ShopBackupPayload
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class SyncMetadataState(
    val hasPendingWrites: Boolean = false,
    val isFromCache: Boolean = false
)

object FirestoreProvider {
    fun getDatabase(context: Context): FirebaseFirestore {
        val dbId = context.applicationContext.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(dbId)
        try {
            val settings = firestoreSettings {
                setLocalCacheSettings(
                    PersistentCacheSettings.newBuilder()
                        .setSizeBytes(100L * 1024L * 1024L)
                        .build()
                )
            }
            db.firestoreSettings = settings
        } catch (_: IllegalStateException) {
            // Firestore settings already configured on this instance
        }
        return db
    }

    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

class ShopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val isNetworkAvailable: () -> Boolean = { true }
) {
    constructor(context: Context) : this(
        db = FirestoreProvider.getDatabase(context),
        auth = Firebase.auth,
        isNetworkAvailable = { FirestoreProvider.isNetworkConnected(context.applicationContext) }
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private suspend fun <T> awaitWithOfflineSupport(
        task: Task<T>,
        operationType: OperationType,
        path: String
    ): Result<Boolean> {
        task.addOnFailureListener { e ->
            handleFirestoreError(e, operationType, path)
        }
        return try {
            if (!isNetworkAvailable()) {
                // Offline: local Firestore disk cache already accepted the write & will auto-sync.
                Result.success(false)
            } else {
                val completed = withTimeoutOrNull(3500L) {
                    task.await()
                    true
                }
                Result.success(completed == true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, operationType, path)
            Result.failure(e)
        }
    }

    fun observeShopProfile(userId: String): Flow<ShopProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        ShopProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeCustomers(userId: String): Flow<Pair<List<Customer>, SyncMetadataState>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/customers"
        emitAll(
            db.collection("users").document(userId).collection("customers")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val list = snapshot.toObjects(
                        Customer::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val sync = SyncMetadataState(
                        hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                        isFromCache = snapshot.metadata.isFromCache
                    )
                    list to sync
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeBills(userId: String): Flow<Pair<List<RepairBill>, SyncMetadataState>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/bills"
        emitAll(
            db.collection("users").document(userId).collection("bills")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val list = snapshot.toObjects(
                        RepairBill::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val sync = SyncMetadataState(
                        hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                        isFromCache = snapshot.metadata.isFromCache
                    )
                    list to sync
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePayments(userId: String): Flow<Pair<List<CustomerPayment>, SyncMetadataState>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/payments"
        emitAll(
            db.collection("users").document(userId).collection("payments")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val list = snapshot.toObjects(
                        CustomerPayment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val sync = SyncMetadataState(
                        hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                        isFromCache = snapshot.metadata.isFromCache
                    )
                    list to sync
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureOrUpdateShopProfile(
        shopName: String,
        ownerName: String,
        registeredMobile: String,
        mobileVerified: Boolean,
        email: String?,
        shopAddress: String?
    ): Result<Boolean> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            val safeShopName = shopName.trim().ifBlank { "R.P Phone Repair" }.take(80)
            val safeOwnerName = ownerName.trim().ifBlank { "Shop Owner" }.take(80)
            val safeMobile = registeredMobile.trim().take(20)
            val safeEmail = email?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
            val safeAddress = shopAddress?.trim()?.takeIf { it.isNotEmpty() }?.take(200)

            val existingSnap = if (isNetworkAvailable()) {
                withTimeoutOrNull(2500L) { docRef.get().await() }
            } else {
                null
            }

            if (existingSnap != null && existingSnap.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "shopName" to safeShopName,
                    "ownerName" to safeOwnerName,
                    "registeredMobile" to safeMobile,
                    "mobileVerified" to mobileVerified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) updates["email"] = safeEmail
                if (safeAddress != null) updates["shopAddress"] = safeAddress
                awaitWithOfflineSupport(docRef.update(updates), OperationType.UPDATE, docPath)
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "shopName" to safeShopName,
                    "ownerName" to safeOwnerName,
                    "registeredMobile" to safeMobile,
                    "mobileVerified" to mobileVerified,
                    "email" to safeEmail,
                    "shopAddress" to safeAddress,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                awaitWithOfflineSupport(docRef.set(payload), OperationType.CREATE, docPath)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCustomer(
        name: String,
        mobile: String,
        altMobile: String?,
        mohalla: String,
        customerIdOverride: String? = null
    ): Result<String> {
        var docPath = "users/unauthenticated/customers"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            val cleanMobile = mobile.trim().take(15)
            val cleanAlt = altMobile?.trim()?.takeIf { it.isNotEmpty() }?.take(15)
            val cleanMohalla = mohalla.trim().take(150)

            require(cleanName.isNotEmpty()) { "Customer name is required" }
            require(cleanMobile.length >= 6) { "Enter a valid mobile number (at least 6 digits)" }

            val colRef = db.collection("users").document(uid).collection("customers")
            val docRef = if (customerIdOverride != null && customerIdOverride.isNotBlank()) {
                colRef.document(customerIdOverride)
            } else {
                colRef.document()
            }
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "mobile" to cleanMobile,
                "altMobile" to cleanAlt,
                "mohalla" to cleanMohalla,
                "totalBilled" to 0L,
                "totalPaid" to 0L,
                "outstandingBalance" to 0L,
                "softDeleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val writeResult = awaitWithOfflineSupport(docRef.set(payload), OperationType.CREATE, docPath)
            writeResult.map { docRef.id }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCustomer(
        customerId: String,
        name: String,
        mobile: String,
        altMobile: String?,
        mohalla: String
    ): Result<Boolean> {
        var docPath = "users/unauthenticated/customers/$customerId"
        return try {
            val uid = requireUserId()
            require(customerId.isNotBlank()) { "Customer ID is required" }
            val cleanName = name.trim().take(100)
            val cleanMobile = mobile.trim().take(15)
            val cleanAlt = altMobile?.trim()?.take(15)
            val cleanMohalla = mohalla.trim().take(150)

            require(cleanName.isNotEmpty()) { "Customer name is required" }
            require(cleanMobile.length >= 6) { "Enter a valid mobile number" }

            val docRef = db.collection("users").document(uid)
                .collection("customers").document(customerId)
            docPath = docRef.path

            val updates = mutableMapOf<String, Any>(
                "name" to cleanName,
                "mobile" to cleanMobile,
                "mohalla" to cleanMohalla,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanAlt.isNullOrEmpty()) {
                updates["altMobile"] = FieldValue.delete()
            } else {
                updates["altMobile"] = cleanAlt
            }

            awaitWithOfflineSupport(docRef.update(updates), OperationType.UPDATE, docPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createBill(
        customer: Customer,
        serviceType: ShopServiceType,
        deviceModel: String?,
        notes: String?,
        totalAmount: Long,
        paidAmount: Long,
        paymentMethod: PaymentMethod,
        clientRequestId: String
    ): Result<Pair<RepairBill, Boolean>> {
        var batchPath = "users/unauthenticated/bills/$clientRequestId"
        return try {
            val uid = requireUserId()
            require(customer.id.isNotBlank()) { "Please select a valid customer" }
            require(totalAmount in 1L..10_000_000L) { "Bill amount must be between ₹1 and ₹1,00,00,000" }
            require(paidAmount in 0L..totalAmount) { "Paid amount cannot exceed total bill" }
            require(clientRequestId.isNotBlank()) { "Request ID missing" }

            val remaining = totalAmount - paidAmount
            val nowMillis = System.currentTimeMillis()
            val cleanDevice = deviceModel?.trim()?.takeIf { it.isNotEmpty() }?.take(80)
            val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

            val userDoc = db.collection("users").document(uid)
            val billRef = userDoc.collection("bills").document(clientRequestId)
            val customerRef = userDoc.collection("customers").document(customer.id)
            batchPath = billRef.path

            val billPayload = mapOf(
                "userId" to uid,
                "customerId" to customer.id,
                "customerName" to customer.name.take(100),
                "customerMobile" to customer.mobile.take(15),
                "serviceType" to serviceType.name,
                "serviceTitle" to serviceType.displayName,
                "deviceModel" to cleanDevice,
                "notes" to cleanNotes,
                "totalAmount" to totalAmount,
                "paidAmount" to paidAmount,
                "remainingAmount" to remaining,
                "clientRequestId" to clientRequestId.take(64),
                "billDateMillis" to nowMillis,
                "softDeleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(billRef, billPayload)
            batch.update(
                customerRef,
                mapOf(
                    "totalBilled" to FieldValue.increment(totalAmount),
                    "totalPaid" to FieldValue.increment(paidAmount),
                    "outstandingBalance" to FieldValue.increment(remaining),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (paidAmount > 0L) {
                val initPaymentId = "${clientRequestId}_init".take(64)
                val payRef = userDoc.collection("payments").document(initPaymentId)
                val payPayload = mapOf(
                    "userId" to uid,
                    "customerId" to customer.id,
                    "customerName" to customer.name.take(100),
                    "customerMobile" to customer.mobile.take(15),
                    "billId" to clientRequestId,
                    "amount" to paidAmount,
                    "paymentMethod" to paymentMethod.name,
                    "notes" to "Paid with ${serviceType.displayName} bill",
                    "clientRequestId" to initPaymentId,
                    "paymentDateMillis" to nowMillis,
                    "softDeleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(payRef, payPayload)
            }

            val result = awaitWithOfflineSupport(batch.commit(), OperationType.CREATE, batchPath)
            val createdBill = RepairBill(
                id = clientRequestId,
                userId = uid,
                customerId = customer.id,
                customerName = customer.name,
                customerMobile = customer.mobile,
                serviceType = serviceType.name,
                serviceTitle = serviceType.displayName,
                deviceModel = cleanDevice,
                notes = cleanNotes,
                totalAmount = totalAmount,
                paidAmount = paidAmount,
                remainingAmount = remaining,
                clientRequestId = clientRequestId,
                billDateMillis = nowMillis,
                softDeleted = false
            )
            result.map { synced -> createdBill to synced }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, batchPath)
            Result.failure(e)
        }
    }

    suspend fun recordPayment(
        customer: Customer,
        amount: Long,
        paymentMethod: PaymentMethod,
        notes: String?,
        linkedBill: RepairBill? = null,
        clientRequestId: String
    ): Result<Pair<CustomerPayment, Boolean>> {
        var batchPath = "users/unauthenticated/payments/$clientRequestId"
        return try {
            val uid = requireUserId()
            require(customer.id.isNotBlank()) { "Customer is required" }
            require(amount in 1L..10_000_000L) { "Payment amount must be greater than ₹0" }
            require(clientRequestId.isNotBlank()) { "Request ID missing" }

            val nowMillis = System.currentTimeMillis()
            val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
            val userDoc = db.collection("users").document(uid)
            val payRef = userDoc.collection("payments").document(clientRequestId)
            val customerRef = userDoc.collection("customers").document(customer.id)
            batchPath = payRef.path

            val validBill = linkedBill?.takeIf {
                it.id.isNotBlank() && !it.softDeleted && it.remainingAmount >= amount
            }

            val payPayload = mapOf(
                "userId" to uid,
                "customerId" to customer.id,
                "customerName" to customer.name.take(100),
                "customerMobile" to customer.mobile.take(15),
                "billId" to validBill?.id,
                "amount" to amount,
                "paymentMethod" to paymentMethod.name,
                "notes" to cleanNotes,
                "clientRequestId" to clientRequestId.take(64),
                "paymentDateMillis" to nowMillis,
                "softDeleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(payRef, payPayload)
            batch.update(
                customerRef,
                mapOf(
                    "totalPaid" to FieldValue.increment(amount),
                    "outstandingBalance" to FieldValue.increment(-amount),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (validBill != null) {
                val billRef = userDoc.collection("bills").document(validBill.id)
                batch.update(
                    billRef,
                    mapOf(
                        "paidAmount" to FieldValue.increment(amount),
                        "remainingAmount" to FieldValue.increment(-amount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val result = awaitWithOfflineSupport(batch.commit(), OperationType.CREATE, batchPath)
            val payment = CustomerPayment(
                id = clientRequestId,
                userId = uid,
                customerId = customer.id,
                customerName = customer.name,
                customerMobile = customer.mobile,
                billId = validBill?.id,
                amount = amount,
                paymentMethod = paymentMethod.name,
                notes = cleanNotes,
                clientRequestId = clientRequestId,
                paymentDateMillis = nowMillis,
                softDeleted = false
            )
            result.map { synced -> payment to synced }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, batchPath)
            Result.failure(e)
        }
    }

    suspend fun setCustomerSoftDeleted(customerId: String, deleted: Boolean): Result<Boolean> {
        var docPath = "users/unauthenticated/customers/$customerId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("customers").document(customerId)
            docPath = docRef.path
            val updates = if (deleted) {
                mapOf(
                    "softDeleted" to true,
                    "deletedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "softDeleted" to false,
                    "deletedAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            awaitWithOfflineSupport(docRef.update(updates), OperationType.UPDATE, docPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setBillSoftDeleted(bill: RepairBill, deleted: Boolean): Result<Boolean> {
        var docPath = "users/unauthenticated/bills/${bill.id}"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            val billRef = userDoc.collection("bills").document(bill.id)
            val customerRef = userDoc.collection("customers").document(bill.customerId)
            docPath = billRef.path

            val batch = db.batch()
            if (deleted) {
                batch.update(
                    billRef,
                    mapOf(
                        "softDeleted" to true,
                        "deletedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    customerRef,
                    mapOf(
                        "totalBilled" to FieldValue.increment(-bill.totalAmount),
                        "outstandingBalance" to FieldValue.increment(-bill.totalAmount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    billRef,
                    mapOf(
                        "softDeleted" to false,
                        "deletedAt" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    customerRef,
                    mapOf(
                        "totalBilled" to FieldValue.increment(bill.totalAmount),
                        "outstandingBalance" to FieldValue.increment(bill.totalAmount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            awaitWithOfflineSupport(batch.commit(), OperationType.UPDATE, docPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setPaymentSoftDeleted(payment: CustomerPayment, deleted: Boolean): Result<Boolean> {
        var docPath = "users/unauthenticated/payments/${payment.id}"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            val payRef = userDoc.collection("payments").document(payment.id)
            val customerRef = userDoc.collection("customers").document(payment.customerId)
            docPath = payRef.path

            val batch = db.batch()
            if (deleted) {
                batch.update(
                    payRef,
                    mapOf(
                        "softDeleted" to true,
                        "deletedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    customerRef,
                    mapOf(
                        "totalPaid" to FieldValue.increment(-payment.amount),
                        "outstandingBalance" to FieldValue.increment(payment.amount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    payRef,
                    mapOf(
                        "softDeleted" to false,
                        "deletedAt" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    customerRef,
                    mapOf(
                        "totalPaid" to FieldValue.increment(payment.amount),
                        "outstandingBalance" to FieldValue.increment(-payment.amount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            awaitWithOfflineSupport(batch.commit(), OperationType.UPDATE, docPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun permanentlyDeleteFromTrash(
        collection: String,
        documentId: String
    ): Result<Boolean> {
        var docPath = "users/unauthenticated/$collection/$documentId"
        return try {
            val uid = requireUserId()
            require(collection in listOf("customers", "bills", "payments"))
            val docRef = db.collection("users").document(uid).collection(collection).document(documentId)
            docPath = docRef.path
            awaitWithOfflineSupport(docRef.delete(), OperationType.DELETE, docPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun restoreFromBackup(
        payload: ShopBackupPayload,
        existingCustomerIds: Set<String>,
        existingBillIds: Set<String>,
        existingPaymentIds: Set<String>
    ): Result<Int> {
        var batchPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            batchPath = userDoc.path

            val operations = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

            payload.shopProfile?.let { profile ->
                operations.add { batch ->
                    val existing = isNetworkAvailable() // handled gracefully via ensureOrUpdateShopProfile outside or update
                    // We restore profile separately via ensureOrUpdateShopProfile
                }
            }
            operations.clear()

            payload.customers.forEach { c ->
                val ref = userDoc.collection("customers").document(c.id)
                if (c.id in existingCustomerIds) {
                    val map = mutableMapOf<String, Any>(
                        "name" to c.name,
                        "mobile" to c.mobile,
                        "mohalla" to c.mohalla,
                        "totalBilled" to c.totalBilled,
                        "totalPaid" to c.totalPaid,
                        "outstandingBalance" to c.outstandingBalance,
                        "softDeleted" to c.softDeleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!c.altMobile.isNullOrBlank()) map["altMobile"] = c.altMobile
                    if (!c.softDeleted) map["deletedAt"] = FieldValue.delete()
                    operations.add { it.update(ref, map) }
                } else {
                    val map = mapOf(
                        "userId" to uid,
                        "name" to c.name,
                        "mobile" to c.mobile,
                        "altMobile" to c.altMobile?.takeIf { it.isNotBlank() },
                        "mohalla" to c.mohalla,
                        "totalBilled" to c.totalBilled,
                        "totalPaid" to c.totalPaid,
                        "outstandingBalance" to c.outstandingBalance,
                        "softDeleted" to c.softDeleted,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    operations.add { it.set(ref, map) }
                }
            }

            payload.bills.forEach { b ->
                val ref = userDoc.collection("bills").document(b.id)
                if (b.id in existingBillIds) {
                    val map = mutableMapOf<String, Any>(
                        "customerName" to b.customerName,
                        "customerMobile" to b.customerMobile,
                        "serviceType" to b.serviceType,
                        "serviceTitle" to b.serviceTitle,
                        "totalAmount" to b.totalAmount,
                        "paidAmount" to b.paidAmount,
                        "remainingAmount" to b.remainingAmount,
                        "billDateMillis" to b.billDateMillis,
                        "softDeleted" to b.softDeleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!b.deviceModel.isNullOrBlank()) map["deviceModel"] = b.deviceModel
                    if (!b.notes.isNullOrBlank()) map["notes"] = b.notes
                    if (!b.softDeleted) map["deletedAt"] = FieldValue.delete()
                    operations.add { it.update(ref, map) }
                } else {
                    val map = mapOf(
                        "userId" to uid,
                        "customerId" to b.customerId,
                        "customerName" to b.customerName,
                        "customerMobile" to b.customerMobile,
                        "serviceType" to b.serviceType,
                        "serviceTitle" to b.serviceTitle,
                        "deviceModel" to b.deviceModel?.takeIf { it.isNotBlank() },
                        "notes" to b.notes?.takeIf { it.isNotBlank() },
                        "totalAmount" to b.totalAmount,
                        "paidAmount" to b.paidAmount,
                        "remainingAmount" to b.remainingAmount,
                        "clientRequestId" to b.clientRequestId,
                        "billDateMillis" to b.billDateMillis,
                        "softDeleted" to b.softDeleted,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    operations.add { it.set(ref, map) }
                }
            }

            payload.payments.forEach { p ->
                val ref = userDoc.collection("payments").document(p.id)
                if (p.id in existingPaymentIds) {
                    val map = mutableMapOf<String, Any>(
                        "customerName" to p.customerName,
                        "customerMobile" to p.customerMobile,
                        "amount" to p.amount,
                        "paymentMethod" to p.paymentMethod,
                        "paymentDateMillis" to p.paymentDateMillis,
                        "softDeleted" to p.softDeleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!p.billId.isNullOrBlank()) map["billId"] = p.billId
                    if (!p.notes.isNullOrBlank()) map["notes"] = p.notes
                    if (!p.softDeleted) map["deletedAt"] = FieldValue.delete()
                    operations.add { it.update(ref, map) }
                } else {
                    val map = mapOf(
                        "userId" to uid,
                        "customerId" to p.customerId,
                        "customerName" to p.customerName,
                        "customerMobile" to p.customerMobile,
                        "billId" to p.billId?.takeIf { it.isNotBlank() },
                        "amount" to p.amount,
                        "paymentMethod" to p.paymentMethod,
                        "notes" to p.notes?.takeIf { it.isNotBlank() },
                        "clientRequestId" to p.clientRequestId,
                        "paymentDateMillis" to p.paymentDateMillis,
                        "softDeleted" to p.softDeleted,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    operations.add { it.set(ref, map) }
                }
            }

            // Commit in chunks of 400 to respect Firestore 500-write batch limit
            for (chunk in operations.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { op -> op(batch) }
                awaitWithOfflineSupport(batch.commit(), OperationType.WRITE, batchPath).getOrThrow()
            }

            payload.shopProfile?.let { profile ->
                ensureOrUpdateShopProfile(
                    shopName = profile.shopName,
                    ownerName = profile.ownerName,
                    registeredMobile = profile.registeredMobile,
                    mobileVerified = profile.mobileVerified,
                    email = profile.email,
                    shopAddress = profile.shopAddress
                )
            }

            Result.success(operations.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, batchPath)
            Result.failure(e)
        }
    }
}
