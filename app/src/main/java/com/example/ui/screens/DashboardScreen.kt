package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.Customer
import com.example.model.RepairBill
import com.example.ui.ShopDashboardData
import com.example.ui.components.CloudSyncStatusChip
import com.example.ui.components.CustomerSummaryCard
import com.example.ui.components.HisabHeroCard
import com.example.ui.components.serviceIcon
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PaidEmeraldBg
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SkyBlue
import com.example.ui.theme.UdhaarRed
import com.example.ui.theme.UdhaarRedBg
import com.example.util.HisabCalculator

@Composable
fun DashboardScreen(
    data: ShopDashboardData,
    onOpenNewBill: (Customer?) -> Unit,
    onOpenReceivePayment: (Customer?) -> Unit,
    onOpenAddCustomer: () -> Unit,
    onOpenCustomerDetail: (String) -> Unit,
    onViewAllCustomers: () -> Unit,
    onSendBillSms: (RepairBill) -> Unit,
    onSendReminderSms: (Customer, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val shopName = data.profile?.shopName?.ifBlank { "R.P Phone Repair" } ?: "R.P Phone Repair"
    val pendingCustomers = data.activeCustomers
        .mapNotNull { c ->
            val ledger = data.ledgersByCustomerId[c.id]
            val due = ledger?.outstandingBalance ?: 0L
            if (due > 0L) c to due else null
        }
        .sortedByDescending { it.second }
        .take(5)

    val recentBills = data.activeBills.take(6)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = shopName,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = data.profile?.ownerName?.takeIf { it.isNotBlank() }?.let { "Welcome, $it" }
                            ?: "Shop Cloud Ledger",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CloudSyncStatusChip(syncState = data.syncState)
            }
        }

        item {
            HisabHeroCard(summary = data.summary)
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    icon = Icons.Default.AddCard,
                    label = "New Bill",
                    tint = RoyalBlue,
                    onClick = { onOpenNewBill(null) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_new_bill_button")
                )
                QuickActionTile(
                    icon = Icons.Default.Payments,
                    label = "Receive Pay",
                    tint = PaidEmerald,
                    onClick = { onOpenReceivePayment(null) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_receive_payment_button")
                )
                QuickActionTile(
                    icon = Icons.Default.PersonAdd,
                    label = "Add Customer",
                    tint = SkyBlue,
                    onClick = onOpenAddCustomer,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_add_customer_button")
                )
            }
        }

        if (pendingCustomers.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pending Udhaar Recovery",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onViewAllCustomers) {
                        Text("View All")
                    }
                }
            }

            items(pendingCustomers, key = { "pending_${it.first.id}" }) { (customer, due) ->
                val ledger = data.ledgersByCustomerId[customer.id]
                CustomerSummaryCard(
                    customer = customer,
                    totalBilled = ledger?.totalBilled ?: 0L,
                    totalPaid = ledger?.totalPaid ?: 0L,
                    outstanding = due,
                    onClick = { onOpenCustomerDetail(customer.id) },
                    onNewBill = { onOpenNewBill(customer) },
                    onReceivePayment = { onOpenReceivePayment(customer) },
                    onSendSms = { onSendReminderSms(customer, due) }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Bills & Repairs",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${data.activeBills.size} total",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (recentBills.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No Repair Bills Yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Tap New Bill to record a Mobile Glass, Battery, Folder, Display, or Repair entry with automatic Udhaar tracking.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(recentBills, key = { "dash_bill_${it.id}" }) { bill ->
                RecentBillCard(
                    bill = bill,
                    onOpenCustomer = { onOpenCustomerDetail(bill.customerId) },
                    onSendSms = { onSendBillSms(bill) }
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecentBillCard(
    bill: RepairBill,
    onOpenCustomer: () -> Unit,
    onSendSms: () -> Unit
) {
    val hasDue = bill.remainingAmount > 0L
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenCustomer),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = serviceIcon(bill.resolvedServiceType()),
                    contentDescription = bill.serviceTitle,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${bill.customerName} • ${bill.serviceTitle}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (!bill.deviceModel.isNullOrBlank()) {
                            append(bill.deviceModel)
                            append(" • ")
                        }
                        append(HisabCalculator.formatDateTime(bill.billDateMillis))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (hasDue) UdhaarRedBg else PaidEmeraldBg
                    ) {
                        Text(
                            text = if (hasDue) "Due ₹${bill.remainingAmount}" else "Paid Full",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasDue) UdhaarRed else PaidEmerald,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = HisabCalculator.formatRupees(bill.totalAmount),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onSendSms,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Sms,
                        contentDescription = "Send bill SMS",
                        tint = SkyBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
