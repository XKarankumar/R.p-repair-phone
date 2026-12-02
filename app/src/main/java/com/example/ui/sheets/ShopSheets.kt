package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.Customer
import com.example.model.PaymentMethod
import com.example.model.RepairBill
import com.example.model.ShopServiceType
import com.example.ui.components.serviceIcon
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PaidEmeraldBg
import com.example.ui.theme.UdhaarRed
import com.example.ui.theme.UdhaarRedBg
import com.example.util.HisabCalculator
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditCustomerSheet(
    existingCustomer: Customer? = null,
    isSubmitting: Boolean,
    onSave: (name: String, mobile: String, altMobile: String?, mohalla: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(existingCustomer) { mutableStateOf(existingCustomer?.name ?: "") }
    var mobile by remember(existingCustomer) { mutableStateOf(existingCustomer?.mobile ?: "") }
    var altMobile by remember(existingCustomer) { mutableStateOf(existingCustomer?.altMobile ?: "") }
    var mohalla by remember(existingCustomer) { mutableStateOf(existingCustomer?.mohalla ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existingCustomer == null) "Add New Customer" else "Edit Customer",
                style = MaterialTheme.typography.headlineSmall
            )

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 100) name = it; validationError = null },
                label = { Text("Customer Name *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_name_input")
            )

            OutlinedTextField(
                value = mobile,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() || it == '+' }.take(15)
                    mobile = filtered
                    validationError = null
                },
                label = { Text("Mobile Number *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_mobile_input")
            )

            OutlinedTextField(
                value = altMobile,
                onValueChange = { input ->
                    altMobile = input.filter { it.isDigit() || it == '+' }.take(15)
                },
                label = { Text("Alternative Mobile (Optional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_alt_mobile_input")
            )

            OutlinedTextField(
                value = mohalla,
                onValueChange = { if (it.length <= 150) mohalla = it },
                label = { Text("Mohalla / Address") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_mohalla_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    enabled = !isSubmitting
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val cleanName = name.trim()
                        val cleanMobile = mobile.trim()
                        val cleanAlt = altMobile.trim().takeIf { it.isNotEmpty() }
                        when {
                            cleanName.isEmpty() -> validationError = "Please enter customer name"
                            cleanMobile.length < 6 -> validationError = "Enter at least 6 digits for mobile number"
                            else -> onSave(cleanName, cleanMobile, cleanAlt, mohalla.trim())
                        }
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_customer_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(if (existingCustomer == null) "Save Customer" else "Update")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewBillSheet(
    customers: List<Customer>,
    initialCustomer: Customer? = null,
    initialService: ShopServiceType = ShopServiceType.MOBILE_GLASS,
    isSubmitting: Boolean,
    onQuickAddCustomer: () -> Unit,
    onCreateBill: (
        customer: Customer,
        serviceType: ShopServiceType,
        deviceModel: String?,
        notes: String?,
        totalAmount: Long,
        paidAmount: Long,
        paymentMethod: PaymentMethod,
        clientRequestId: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Unique idempotency key per sheet session prevents duplicate bills on double-tap or offline retry
    val clientRequestId = remember { "bill_${UUID.randomUUID().toString().replace("-", "").take(20)}" }

    var selectedCustomerId by remember(initialCustomer, customers) {
        mutableStateOf(initialCustomer?.id ?: customers.firstOrNull()?.id ?: "")
    }
    var customerSearch by remember { mutableStateOf("") }
    var selectedService by remember(initialService) { mutableStateOf(initialService) }
    var deviceModel by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var totalText by remember { mutableStateOf("") }
    var paidText by remember { mutableStateOf("0") }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val selectedCustomer = customers.firstOrNull { it.id == selectedCustomerId }
    val totalVal = totalText.toLongOrNull() ?: 0L
    val paidVal = paidText.toLongOrNull() ?: 0L
    val remainingVal = (totalVal - paidVal).coerceAtLeast(0L)

    val filteredCustomers = remember(customers, customerSearch) {
        HisabCalculator.filterCustomers(customers, customerSearch)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Create Repair / Sale Bill",
                style = MaterialTheme.typography.headlineSmall
            )

            // Customer selection section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Select Customer *", style = MaterialTheme.typography.titleSmall)
                TextButton(
                    onClick = onQuickAddCustomer,
                    modifier = Modifier.testTag("bill_quick_add_customer")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Customer")
                }
            }

            if (customers.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "No customers yet. Add one first.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = onQuickAddCustomer) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }
            } else {
                if (customers.size > 4) {
                    OutlinedTextField(
                        value = customerSearch,
                        onValueChange = { customerSearch = it },
                        label = { Text("Search customer name, mobile, mohalla") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredCustomers.take(15).forEach { customer ->
                        val isSelected = customer.id == selectedCustomerId
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCustomerId = customer.id; validationError = null },
                            label = { Text("${customer.name} (${customer.mobile.takeLast(4)})") },
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }
            }

            // 10 Shop Services Selector
            Text("Select Service *", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShopServiceType.entries.forEach { service ->
                    val selected = service == selectedService
                    FilterChip(
                        selected = selected,
                        onClick = { selectedService = service },
                        label = { Text(service.displayName) },
                        leadingIcon = {
                            Icon(
                                imageVector = serviceIcon(service),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = totalText,
                    onValueChange = { input ->
                        totalText = input.filter { it.isDigit() }.take(7)
                        validationError = null
                    },
                    label = { Text("Total Bill (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bill_total_input")
                )
                OutlinedTextField(
                    value = paidText,
                    onValueChange = { input ->
                        paidText = input.filter { it.isDigit() }.take(7)
                        validationError = null
                    },
                    label = { Text("Paid Now (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bill_paid_input")
                )
            }

            // Auto Hisab Preview Box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (remainingVal > 0L) UdhaarRedBg else PaidEmeraldBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto Hisab Remaining Udhaar",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (remainingVal > 0L) UdhaarRed else PaidEmerald
                    )
                    Text(
                        text = HisabCalculator.formatRupees(remainingVal),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = if (remainingVal > 0L) UdhaarRed else PaidEmerald
                    )
                }
            }

            if (paidVal > 0L) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mode:", style = MaterialTheme.typography.labelMedium)
                    PaymentMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method.label) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = deviceModel,
                onValueChange = { if (it.length <= 80) deviceModel = it },
                label = { Text("Phone Model (e.g. Redmi Note 12)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bill_device_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 300) notes = it },
                label = { Text("Repair / Accessory Notes (Optional)") },
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bill_notes_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    enabled = !isSubmitting
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        when {
                            selectedCustomer == null -> validationError = "Please select or create a customer"
                            totalVal <= 0L -> validationError = "Total bill amount must be greater than ₹0"
                            paidVal < 0L -> validationError = "Paid amount cannot be negative"
                            paidVal > totalVal -> validationError = "Paid amount cannot exceed Total Bill"
                            else -> onCreateBill(
                                selectedCustomer,
                                selectedService,
                                deviceModel.trim().takeIf { it.isNotEmpty() },
                                notes.trim().takeIf { it.isNotEmpty() },
                                totalVal,
                                paidVal,
                                selectedMethod,
                                clientRequestId
                            )
                        }
                    },
                    enabled = !isSubmitting && selectedCustomer != null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_bill_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Save Bill")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordPaymentSheet(
    customers: List<Customer>,
    outstandingByCustomer: Map<String, Long>,
    pendingBillsByCustomer: Map<String, List<RepairBill>>,
    initialCustomer: Customer? = null,
    isSubmitting: Boolean,
    onRecordPayment: (
        customer: Customer,
        amount: Long,
        paymentMethod: PaymentMethod,
        notes: String?,
        linkedBill: RepairBill?,
        clientRequestId: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clientRequestId = remember { "pay_${UUID.randomUUID().toString().replace("-", "").take(20)}" }

    var selectedCustomerId by remember(initialCustomer, customers) {
        mutableStateOf(
            initialCustomer?.id ?: customers.firstOrNull { (outstandingByCustomer[it.id] ?: 0L) > 0L }?.id
                ?: customers.firstOrNull()?.id ?: ""
        )
    }
    val selectedCustomer = customers.firstOrNull { it.id == selectedCustomerId }
    val currentOutstanding = selectedCustomer?.let { outstandingByCustomer[it.id] ?: 0L } ?: 0L
    val pendingBills = selectedCustomer?.let { pendingBillsByCustomer[it.id].orEmpty() } ?: emptyList()

    var amountText by remember(selectedCustomerId) {
        mutableStateOf(if (currentOutstanding > 0L) currentOutstanding.toString() else "")
    }
    var selectedBillId by remember(selectedCustomerId) { mutableStateOf<String?>(null) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var notes by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val amountVal = amountText.toLongOrNull() ?: 0L
    val afterPayment = (currentOutstanding - amountVal).coerceAtLeast(0L)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Receive Customer Payment",
                style = MaterialTheme.typography.headlineSmall
            )

            if (customers.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    customers.forEach { customer ->
                        val due = outstandingByCustomer[customer.id] ?: 0L
                        val selected = customer.id == selectedCustomerId
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCustomerId = customer.id; validationError = null },
                            label = {
                                Text(
                                    if (due > 0L) "${customer.name} (₹$due)" else customer.name
                                )
                            }
                        )
                    }
                }
            }

            if (selectedCustomer != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Current Udhaar", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = HisabCalculator.formatRupees(currentOutstanding),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                color = if (currentOutstanding > 0L) UdhaarRed else PaidEmerald
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("After Payment", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = HisabCalculator.formatRupees(afterPayment),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                color = if (afterPayment > 0L) UdhaarRed else PaidEmerald
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    amountText = input.filter { it.isDigit() }.take(7)
                    validationError = null
                },
                label = { Text("Payment Received (₹) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_amount_input")
            )

            if (pendingBills.isNotEmpty()) {
                Text("Link to Specific Bill (Optional)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedBillId == null,
                        onClick = { selectedBillId = null },
                        label = { Text("General Udhaar") }
                    )
                    pendingBills.forEach { bill ->
                        FilterChip(
                            selected = selectedBillId == bill.id,
                            onClick = { selectedBillId = bill.id },
                            label = { Text("${bill.serviceTitle} (₹${bill.remainingAmount})") }
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mode:", style = MaterialTheme.typography.labelMedium)
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        selected = selectedMethod == method,
                        onClick = { selectedMethod = method },
                        label = { Text(method.label) }
                    )
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 200) notes = it },
                label = { Text("Payment Notes (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    enabled = !isSubmitting
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        when {
                            selectedCustomer == null -> validationError = "Select a customer"
                            amountVal <= 0L -> validationError = "Enter an amount greater than ₹0"
                            else -> {
                                val linked = pendingBills.firstOrNull { it.id == selectedBillId }
                                onRecordPayment(
                                    selectedCustomer,
                                    amountVal,
                                    selectedMethod,
                                    notes.trim().takeIf { it.isNotEmpty() },
                                    linked,
                                    clientRequestId
                                )
                            }
                        }
                    },
                    enabled = !isSubmitting && selectedCustomer != null,
                    colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_payment_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Save Payment")
                    }
                }
            }
        }
    }
}
