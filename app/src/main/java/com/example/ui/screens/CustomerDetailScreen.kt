package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.Customer
import com.example.model.CustomerLedger
import com.example.model.CustomerPayment
import com.example.model.RepairBill
import com.example.ui.components.DeleteConfirmationDialog
import com.example.ui.components.serviceIcon
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.MidnightBlue
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PaidEmeraldBg
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SkyBlue
import com.example.ui.theme.UdhaarRed
import com.example.ui.theme.UdhaarRedBg
import com.example.util.HisabCalculator

private enum class LedgerTab { ALL, BILLS, PAYMENTS }

private sealed interface LedgerTimelineItem {
    val dateMillis: Long
    data class BillItem(val bill: RepairBill) : LedgerTimelineItem {
        override val dateMillis: Long get() = bill.billDateMillis
    }
    data class PaymentItem(val payment: CustomerPayment) : LedgerTimelineItem {
        override val dateMillis: Long get() = payment.paymentDateMillis
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerDetailScreen(
    ledger: CustomerLedger,
    onBack: () -> Unit,
    onEditCustomer: (Customer) -> Unit,
    onNewBill: (Customer) -> Unit,
    onReceivePayment: (Customer) -> Unit,
    onSendBillSms: (RepairBill, Long) -> Unit,
    onSendPaymentSms: (CustomerPayment, Long) -> Unit,
    onSendReminderSms: (Customer, Long) -> Unit,
    onSoftDeleteCustomer: (Customer) -> Unit,
    onSoftDeleteBill: (RepairBill) -> Unit,
    onSoftDeletePayment: (CustomerPayment) -> Unit
) {
    val context = LocalContext.current
    val customer = ledger.customer
    var selectedTab by remember { mutableStateOf(LedgerTab.ALL) }
    var confirmDeleteCustomer by remember { mutableStateOf(false) }
    var billPendingDelete by remember { mutableStateOf<RepairBill?>(null) }
    var paymentPendingDelete by remember { mutableStateOf<CustomerPayment?>(null) }

    val timeline = remember(ledger.bills, ledger.payments, selectedTab) {
        when (selectedTab) {
            LedgerTab.ALL -> {
                (ledger.bills.map { LedgerTimelineItem.BillItem(it) } +
                    ledger.payments.map { LedgerTimelineItem.PaymentItem(it) })
                    .sortedByDescending { it.dateMillis }
            }
            LedgerTab.BILLS -> ledger.bills.map { LedgerTimelineItem.BillItem(it) }
            LedgerTab.PAYMENTS -> ledger.payments.map { LedgerTimelineItem.PaymentItem(it) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(customer.name, maxLines = 1) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onEditCustomer(customer) },
                        modifier = Modifier.testTag("detail_edit_customer_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit customer")
                    }
                    IconButton(
                        onClick = { confirmDeleteCustomer = true },
                        modifier = Modifier.testTag("detail_delete_customer_button")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Move customer to trash")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Phone, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = customer.mobile,
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily)
                                    )
                                }
                                if (!customer.altMobile.isNullOrBlank()) {
                                    Text(
                                        text = "Alt: ${customer.altMobile}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = {
                                        val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(customer.mobile)}"))
                                        runCatching { context.startActivity(callIntent) }
                                    }
                                ) {
                                    Icon(Icons.Default.Call, contentDescription = "Call customer", tint = RoyalBlue)
                                }
                                IconButton(
                                    onClick = { onSendReminderSms(customer, ledger.outstandingBalance) }
                                ) {
                                    Icon(Icons.Default.Sms, contentDescription = "Send SMS", tint = SkyBlue)
                                }
                            }
                        }

                        if (customer.mohalla.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LocationOn, contentDescription = null, tint = SkyBlue, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = customer.mohalla,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(MidnightBlue, DeepNavy, RoyalBlue)))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "REMAINING UDHAAR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = HisabCalculator.formatRupees(ledger.outstandingBalance),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
                                    color = Color.White
                                )
                            }
                            if (ledger.outstandingBalance > 0L) {
                                OutlinedButton(
                                    onClick = { onSendReminderSms(customer, ledger.outstandingBalance) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                ) {
                                    Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Remind SMS")
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Total Billed", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                                Text(
                                    HisabCalculator.formatRupees(ledger.totalBilled),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                    color = Color.White
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Total Paid", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                                Text(
                                    HisabCalculator.formatRupees(ledger.totalPaid),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onNewBill(customer) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_new_bill_button")
                    ) {
                        Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Bill")
                    }
                    Button(
                        onClick = { onReceivePayment(customer) },
                        colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_receive_pay_button")
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Receive Pay")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedTab == LedgerTab.ALL,
                        onClick = { selectedTab = LedgerTab.ALL },
                        label = { Text("All (${ledger.bills.size + ledger.payments.size})") }
                    )
                    FilterChip(
                        selected = selectedTab == LedgerTab.BILLS,
                        onClick = { selectedTab = LedgerTab.BILLS },
                        label = { Text("Bills (${ledger.bills.size})") }
                    )
                    FilterChip(
                        selected = selectedTab == LedgerTab.PAYMENTS,
                        onClick = { selectedTab = LedgerTab.PAYMENTS },
                        label = { Text("Payments (${ledger.payments.size})") }
                    )
                }
            }

            if (timeline.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No transactions recorded for ${customer.name} yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(
                    items = timeline,
                    key = {
                        when (it) {
                            is LedgerTimelineItem.BillItem -> "bill_${it.bill.id}"
                            is LedgerTimelineItem.PaymentItem -> "pay_${it.payment.id}"
                        }
                    }
                ) { entry ->
                    when (entry) {
                        is LedgerTimelineItem.BillItem -> {
                            val b = entry.bill
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(
                                                imageVector = serviceIcon(b.resolvedServiceType()),
                                                contentDescription = null,
                                                tint = RoyalBlue,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(b.serviceTitle, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    HisabCalculator.formatDateTime(b.billDateMillis),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = HisabCalculator.formatRupees(b.totalAmount),
                                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (!b.deviceModel.isNullOrBlank() || !b.notes.isNullOrBlank()) {
                                        Text(
                                            text = listOfNotNull(b.deviceModel, b.notes).joinToString(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (b.remainingAmount > 0) UdhaarRedBg else PaidEmeraldBg
                                        ) {
                                            Text(
                                                text = "Paid ₹${b.paidAmount} • Remaining ₹${b.remainingAmount}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (b.remainingAmount > 0) UdhaarRed else PaidEmerald,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Row {
                                            IconButton(
                                                onClick = { onSendBillSms(b, ledger.outstandingBalance) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Sms, contentDescription = "Send Bill SMS", tint = SkyBlue, modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(
                                                onClick = { billPendingDelete = b },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Move bill to trash", tint = UdhaarRed, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        is LedgerTimelineItem.PaymentItem -> {
                            val p = entry.payment
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, PaidEmerald.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.Payments, contentDescription = null, tint = PaidEmerald, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "Payment Received (${p.resolvedMethod().label})",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = PaidEmerald
                                            )
                                            Text(
                                                text = HisabCalculator.formatDateTime(p.paymentDateMillis),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!p.notes.isNullOrBlank()) {
                                                Text(
                                                    text = p.notes,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "+${HisabCalculator.formatRupees(p.amount)}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                            color = PaidEmerald,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(
                                            onClick = { onSendPaymentSms(p, ledger.outstandingBalance) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Default.Sms, contentDescription = "Send Payment SMS", tint = SkyBlue, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { paymentPendingDelete = p },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Move payment to trash", tint = UdhaarRed, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDeleteCustomer) {
        DeleteConfirmationDialog(
            title = "Move ${customer.name} to Trash?",
            message = "Their bills and payment history stay safely preserved in Cloud Firestore and can be restored anytime from Reports -> Trash & Recovery.",
            onConfirm = {
                confirmDeleteCustomer = false
                onSoftDeleteCustomer(customer)
            },
            onDismiss = { confirmDeleteCustomer = false }
        )
    }

    billPendingDelete?.let { bill ->
        DeleteConfirmationDialog(
            title = "Move Bill to Trash?",
            message = "Move ${bill.serviceTitle} (${HisabCalculator.formatRupees(bill.totalAmount)}) to Trash? You can restore it anytime from Trash & Recovery.",
            onConfirm = {
                val target = bill
                billPendingDelete = null
                onSoftDeleteBill(target)
            },
            onDismiss = { billPendingDelete = null }
        )
    }

    paymentPendingDelete?.let { pay ->
        DeleteConfirmationDialog(
            title = "Move Payment to Trash?",
            message = "Move ${HisabCalculator.formatRupees(pay.amount)} payment to Trash? Customer Udhaar will recalculate automatically, and you can restore it anytime.",
            onConfirm = {
                val target = pay
                paymentPendingDelete = null
                onSoftDeletePayment(target)
            },
            onDismiss = { paymentPendingDelete = null }
        )
    }
}
