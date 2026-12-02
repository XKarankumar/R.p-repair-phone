package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ShopRepository
import com.example.data.SyncMetadataState
import com.example.model.Customer
import com.example.model.CustomerLedger
import com.example.model.CustomerPayment
import com.example.model.HisabSummary
import com.example.model.PaymentMethod
import com.example.model.RepairBill
import com.example.model.ShopProfile
import com.example.model.ShopServiceType
import com.example.util.BackupSerializer
import com.example.util.HisabCalculator
import com.example.util.SmsHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class CustomerFilter {
    ALL,
    UDHAAR_PENDING,
    SETTLED
}

data class SmsPromptData(
    val title: String,
    val customerName: String,
    val mobile: String,
    val message: String,
    val syncedToCloud: Boolean
)

data class ShopDashboardData(
    val profile: ShopProfile?,
    val allCustomers: List<Customer>,
    val activeCustomers: List<Customer>,
    val activeBills: List<RepairBill>,
    val activePayments: List<CustomerPayment>,
    val deletedCustomers: List<Customer>,
    val deletedBills: List<RepairBill>,
    val deletedPayments: List<CustomerPayment>,
    val summary: HisabSummary,
    val ledgersByCustomerId: Map<String, CustomerLedger>,
    val syncState: SyncMetadataState
)

class ShopViewModel(
    private val repository: ShopRepository,
    val currentUserId: String,
    private val userEmail: String?,
    private val userDisplayName: String?
) : ViewModel() {

    private var ensuredProfile = false

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _customerFilter = MutableStateFlow(CustomerFilter.ALL)
    val customerFilter: StateFlow<CustomerFilter> = _customerFilter.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _smsPrompt = MutableStateFlow<SmsPromptData?>(null)
    val smsPrompt: StateFlow<SmsPromptData?> = _smsPrompt.asStateFlow()

    private val profileFlow = repository.observeShopProfile(currentUserId)
    private val customersFlow = repository.observeCustomers(currentUserId)
    private val billsFlow = repository.observeBills(currentUserId)
    private val paymentsFlow = repository.observePayments(currentUserId)

    val uiState: StateFlow<UiState<ShopDashboardData>> = combine(
        profileFlow,
        customersFlow,
        billsFlow,
        paymentsFlow
    ) { profile, customersPair, billsPair, paymentsPair ->
        val (customers, cSync) = customersPair
        val (bills, bSync) = billsPair
        val (payments, pSync) = paymentsPair

        val activeCustomers = customers.filter { !it.softDeleted }
            .sortedBy { it.name.lowercase() }
        val activeCustomerIds = activeCustomers.mapTo(HashSet()) { it.id }

        val activeBills = bills.filter { !it.softDeleted && it.customerId in activeCustomerIds }
            .sortedByDescending { it.billDateMillis }
        val activePayments = payments.filter { !it.softDeleted && it.customerId in activeCustomerIds }
            .sortedByDescending { it.paymentDateMillis }

        val ledgers = activeCustomers.associate { customer ->
            customer.id to HisabCalculator.computeCustomerLedger(customer, activeBills, activePayments)
        }
        val summary = HisabCalculator.computeShopSummary(activeCustomers, activeBills, activePayments)

        val mergedSync = SyncMetadataState(
            hasPendingWrites = cSync.hasPendingWrites || bSync.hasPendingWrites || pSync.hasPendingWrites,
            isFromCache = cSync.isFromCache || bSync.isFromCache || pSync.isFromCache
        )

        ShopDashboardData(
            profile = profile,
            allCustomers = customers,
            activeCustomers = activeCustomers,
            activeBills = activeBills,
            activePayments = activePayments,
            deletedCustomers = customers.filter { it.softDeleted },
            deletedBills = bills.filter { it.softDeleted },
            deletedPayments = payments.filter { it.softDeleted },
            summary = summary,
            ledgersByCustomerId = ledgers,
            syncState = mergedSync
        )
    }
        .map<ShopDashboardData, UiState<ShopDashboardData>> { data ->
            if (data.profile == null && !ensuredProfile) {
                ensuredProfile = true
                initializeDefaultShopProfile()
            }
            UiState.Success(data)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing shop data", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to sync shop ledger"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private fun initializeDefaultShopProfile() {
        viewModelScope.launch {
            repository.ensureOrUpdateShopProfile(
                shopName = "R.P Phone Repair",
                ownerName = userDisplayName?.takeIf { it.isNotBlank() } ?: "Shop Owner",
                registeredMobile = "",
                mobileVerified = false,
                email = userEmail,
                shopAddress = null
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateCustomerFilter(filter: CustomerFilter) {
        _customerFilter.value = filter
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun dismissSmsPrompt() {
        _smsPrompt.value = null
    }

    fun saveShopProfile(
        shopName: String,
        ownerName: String,
        registeredMobile: String,
        mobileVerified: Boolean,
        shopAddress: String?
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.ensureOrUpdateShopProfile(
                shopName = shopName,
                ownerName = ownerName,
                registeredMobile = registeredMobile,
                mobileVerified = mobileVerified,
                email = userEmail,
                shopAddress = shopAddress
            )
            _isSubmitting.value = false
            result.onSuccess { synced ->
                _statusMessage.value = if (synced) {
                    "Shop profile updated in cloud"
                } else {
                    "Shop profile saved offline — will sync automatically"
                }
            }.onFailure { e ->
                _statusMessage.value = e.localizedMessage ?: "Failed to update shop profile"
            }
        }
    }

    fun addCustomer(
        name: String,
        mobile: String,
        altMobile: String?,
        mohalla: String,
        onCreated: (String) -> Unit = {}
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.addCustomer(
                name = name,
                mobile = mobile,
                altMobile = altMobile,
                mohalla = mohalla
            )
            _isSubmitting.value = false
            result.onSuccess { newId ->
                _statusMessage.value = "Customer saved to cloud"
                onCreated(newId)
            }.onFailure { e ->
                _statusMessage.value = e.localizedMessage ?: "Failed to add customer"
            }
        }
    }

    fun updateCustomer(
        customerId: String,
        name: String,
        mobile: String,
        altMobile: String?,
        mohalla: String,
        onDone: () -> Unit = {}
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.updateCustomer(
                customerId = customerId,
                name = name,
                mobile = mobile,
                altMobile = altMobile,
                mohalla = mohalla
            )
            _isSubmitting.value = false
            result.onSuccess {
                _statusMessage.value = "Customer updated"
                onDone()
            }.onFailure { e ->
                _statusMessage.value = e.localizedMessage ?: "Failed to update customer"
            }
        }
    }

    fun createBill(
        customer: Customer,
        currentCustomerOutstanding: Long,
        serviceType: ShopServiceType,
        deviceModel: String?,
        notes: String?,
        totalAmount: Long,
        paidAmount: Long,
        paymentMethod: PaymentMethod,
        clientRequestId: String,
        shopName: String,
        onDone: () -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.createBill(
                customer = customer,
                serviceType = serviceType,
                deviceModel = deviceModel,
                notes = notes,
                totalAmount = totalAmount,
                paidAmount = paidAmount,
                paymentMethod = paymentMethod,
                clientRequestId = clientRequestId
            )
            _isSubmitting.value = false
            result.onSuccess { (bill, synced) ->
                val newRemaining = (currentCustomerOutstanding + bill.remainingAmount).coerceAtLeast(0L)
                val smsText = SmsHelper.buildBillSmsMessage(
                    shopName = shopName,
                    billAmount = bill.totalAmount,
                    serviceType = serviceType,
                    paidAmount = bill.paidAmount,
                    remainingUdhaar = newRemaining
                )
                _smsPrompt.value = SmsPromptData(
                    title = "Bill Created (${serviceType.displayName})",
                    customerName = customer.name,
                    mobile = customer.mobile,
                    message = smsText,
                    syncedToCloud = synced
                )
                onDone()
            }.onFailure { e ->
                _statusMessage.value = e.localizedMessage ?: "Could not save bill"
            }
        }
    }

    fun recordPayment(
        customer: Customer,
        currentCustomerOutstanding: Long,
        amount: Long,
        paymentMethod: PaymentMethod,
        notes: String?,
        linkedBill: RepairBill?,
        clientRequestId: String,
        shopName: String,
        onDone: () -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.recordPayment(
                customer = customer,
                amount = amount,
                paymentMethod = paymentMethod,
                notes = notes,
                linkedBill = linkedBill,
                clientRequestId = clientRequestId
            )
            _isSubmitting.value = false
            result.onSuccess { (payment, synced) ->
                val newRemaining = (currentCustomerOutstanding - payment.amount).coerceAtLeast(0L)
                val smsText = SmsHelper.buildPaymentSmsMessage(
                    shopName = shopName,
                    paidAmount = payment.amount,
                    remainingUdhaar = newRemaining
                )
                _smsPrompt.value = SmsPromptData(
                    title = "Payment Recorded (${HisabCalculator.formatRupees(payment.amount)})",
                    customerName = customer.name,
                    mobile = customer.mobile,
                    message = smsText,
                    syncedToCloud = synced
                )
                onDone()
            }.onFailure { e ->
                _statusMessage.value = e.localizedMessage ?: "Could not record payment"
            }
        }
    }

    fun softDeleteCustomer(customerId: String) {
        viewModelScope.launch {
            repository.setCustomerSoftDeleted(customerId, true)
                .onSuccess { _statusMessage.value = "Customer moved to Trash (recoverable)" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to move to trash" }
        }
    }

    fun restoreCustomer(customerId: String) {
        viewModelScope.launch {
            repository.setCustomerSoftDeleted(customerId, false)
                .onSuccess { _statusMessage.value = "Customer restored from Trash" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to restore customer" }
        }
    }

    fun softDeleteBill(bill: RepairBill) {
        viewModelScope.launch {
            repository.setBillSoftDeleted(bill, true)
                .onSuccess { _statusMessage.value = "Bill moved to Trash (recoverable)" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to move bill to trash" }
        }
    }

    fun restoreBill(bill: RepairBill) {
        viewModelScope.launch {
            repository.setBillSoftDeleted(bill, false)
                .onSuccess { _statusMessage.value = "Bill restored from Trash" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to restore bill" }
        }
    }

    fun softDeletePayment(payment: CustomerPayment) {
        viewModelScope.launch {
            repository.setPaymentSoftDeleted(payment, true)
                .onSuccess { _statusMessage.value = "Payment moved to Trash (recoverable)" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to move payment to trash" }
        }
    }

    fun restorePayment(payment: CustomerPayment) {
        viewModelScope.launch {
            repository.setPaymentSoftDeleted(payment, false)
                .onSuccess { _statusMessage.value = "Payment restored from Trash" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to restore payment" }
        }
    }

    fun purgeFromTrash(collection: String, documentId: String) {
        viewModelScope.launch {
            repository.permanentlyDeleteFromTrash(collection, documentId)
                .onSuccess { _statusMessage.value = "Record permanently deleted" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    fun exportBackupJson(data: ShopDashboardData): String {
        return BackupSerializer.toJsonString(
            profile = data.profile,
            customers = data.allCustomers,
            bills = data.activeBills + data.deletedBills,
            payments = data.activePayments + data.deletedPayments
        )
    }

    fun restoreBackupJson(json: String, currentData: ShopDashboardData) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val parsed = BackupSerializer.fromJsonString(json, currentUserId)
            parsed.onFailure { err ->
                _isSubmitting.value = false
                _statusMessage.value = "Invalid backup file: ${err.localizedMessage}"
            }.onSuccess { payload ->
                val existingCust = currentData.allCustomers.mapTo(HashSet()) { it.id }
                val existingBills = (currentData.activeBills + currentData.deletedBills).mapTo(HashSet()) { it.id }
                val existingPayments = (currentData.activePayments + currentData.deletedPayments).mapTo(HashSet()) { it.id }

                val res = repository.restoreFromBackup(
                    payload = payload,
                    existingCustomerIds = existingCust,
                    existingBillIds = existingBills,
                    existingPaymentIds = existingPayments
                )
                _isSubmitting.value = false
                res.onSuccess { count ->
                    _statusMessage.value = "Restored $count records to Cloud Firestore"
                }.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Restore failed"
                }
            }
        }
    }

    private companion object {
        const val TAG = "ShopViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
