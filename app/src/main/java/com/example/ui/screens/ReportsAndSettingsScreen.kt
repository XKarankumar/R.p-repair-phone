package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.auth.AuthManager
import com.example.model.Customer
import com.example.model.CustomerPayment
import com.example.model.RepairBill
import com.example.ui.ShopDashboardData
import com.example.ui.components.CloudSyncStatusChip
import com.example.ui.components.DeleteConfirmationDialog
import com.example.ui.theme.IceBlue
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PaidEmeraldBg
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SkyBlue
import com.example.ui.theme.UdhaarRed
import com.example.util.HisabCalculator
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReportsAndSettingsScreen(
    data: ShopDashboardData,
    isSubmitting: Boolean,
    onSaveShopProfile: (
        shopName: String,
        ownerName: String,
        registeredMobile: String,
        mobileVerified: Boolean,
        shopAddress: String?
    ) -> Unit,
    onExportJson: () -> String,
    onRestoreJson: (String) -> Unit,
    onRestoreCustomer: (String) -> Unit,
    onRestoreBill: (RepairBill) -> Unit,
    onRestorePayment: (CustomerPayment) -> Unit,
    onPurgeTrashItem: (collection: String, id: String) -> Unit,
    onShowMessage: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = data.profile

    var shopName by remember(profile?.shopName) {
        mutableStateOf(profile?.shopName ?: "R.P Phone Repair")
    }
    var ownerName by remember(profile?.ownerName) {
        mutableStateOf(profile?.ownerName ?: "Shop Owner")
    }
    var registeredMobile by remember(profile?.registeredMobile) {
        mutableStateOf(profile?.registeredMobile ?: "")
    }
    var shopAddress by remember(profile?.shopAddress) {
        mutableStateOf(profile?.shopAddress ?: "")
    }

    // OTP verification state
    var verificationId by remember { mutableStateOf<String?>(null) }
    var otpCode by remember { mutableStateOf("") }
    var otpMessage by remember { mutableStateOf<String?>(null) }
    var isOtpBusy by remember { mutableStateOf(false) }

    var showTrashDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var purgeTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val json = onExportJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                onShowMessage("Cloud backup exported to JSON file")
            } catch (e: Exception) {
                onShowMessage("Export failed: ${e.localizedMessage}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader().readText()
                } ?: ""
                if (json.isBlank()) {
                    onShowMessage("Selected backup file is empty")
                } else {
                    onRestoreJson(json)
                }
            } catch (e: Exception) {
                onShowMessage("Could not read backup file: ${e.localizedMessage}")
            }
        }
    }

    val trashCount = data.deletedCustomers.size + data.deletedBills.size + data.deletedPayments.size
    val maxServiceAmount = (data.summary.serviceStats.maxOfOrNull { it.totalAmount } ?: 1L).coerceAtLeast(1L)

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
                Text("Reports & Cloud Backup", style = MaterialTheme.typography.headlineMedium)
                CloudSyncStatusChip(syncState = data.syncState)
            }
        }

        // Income Analytics Card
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Daily & Monthly Income", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IncomeMetricBox(
                            title = "Today Collected",
                            amount = data.summary.todayPayments,
                            subtitle = "Billed: ${HisabCalculator.formatRupees(data.summary.todaySales)}",
                            modifier = Modifier.weight(1f)
                        )
                        IncomeMetricBox(
                            title = "Month Collected",
                            amount = data.summary.monthPayments,
                            subtitle = "Billed: ${HisabCalculator.formatRupees(data.summary.monthSales)}",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (data.summary.serviceStats.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Service-wise Sales Breakdown", style = MaterialTheme.typography.titleSmall)
                        data.summary.serviceStats.forEach { stat ->
                            val fraction = (stat.totalAmount.toFloat() / maxServiceAmount.toFloat()).coerceIn(0.05f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${stat.serviceType.displayName} (${stat.billCount})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = HisabCalculator.formatRupees(stat.totalAmount),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                ) {
                                    drawRoundRect(
                                        color = IceBlue,
                                        size = Size(size.width, size.height),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                    )
                                    drawRoundRect(
                                        color = RoyalBlue,
                                        size = Size(size.width * fraction, size.height),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Shop Profile & Mobile OTP Verification Card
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Store, contentDescription = null, tint = RoyalBlue)
                            Spacer(Modifier.width(8.dp))
                            Text("Shop Owner & Mobile OTP", style = MaterialTheme.typography.titleMedium)
                        }
                        if (profile?.mobileVerified == true) {
                            Surface(shape = RoundedCornerShape(8.dp), color = PaidEmeraldBg) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, tint = PaidEmerald, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("OTP Verified", style = MaterialTheme.typography.labelSmall, color = PaidEmerald)
                                }
                            }
                        }
                    }

                    if (!profile?.email.isNullOrBlank()) {
                        Text(
                            text = "Cloud Account: ${profile?.email}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = shopName,
                        onValueChange = { if (it.length <= 80) shopName = it },
                        label = { Text("Shop Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ownerName,
                        onValueChange = { if (it.length <= 80) ownerName = it },
                        label = { Text("Owner Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = registeredMobile,
                        onValueChange = { registeredMobile = it.filter { c -> c.isDigit() || c == '+' }.take(15) },
                        label = { Text("Registered Shop Mobile Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("shop_mobile_input")
                    )
                    OutlinedTextField(
                        value = shopAddress,
                        onValueChange = { if (it.length <= 200) shopAddress = it },
                        label = { Text("Shop Address / Mohalla") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (otpMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = otpMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (verificationId != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { otpCode = it.filter { c -> c.isDigit() }.take(6) },
                                label = { Text("Enter 6-digit OTP") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val vId = verificationId ?: return@Button
                                    isOtpBusy = true
                                    scope.launch {
                                        val res = AuthManager.verifyAndLinkPhoneOtp(vId, otpCode)
                                        isOtpBusy = false
                                        res.onSuccess {
                                            verificationId = null
                                            otpCode = ""
                                            otpMessage = "Mobile number verified via Firebase OTP!"
                                            onSaveShopProfile(
                                                shopName,
                                                ownerName,
                                                registeredMobile,
                                                true,
                                                shopAddress
                                            )
                                        }.onFailure { err ->
                                            otpMessage = err.localizedMessage ?: "Invalid OTP code"
                                        }
                                    }
                                },
                                enabled = !isOtpBusy && otpCode.length >= 4
                            ) {
                                Text("Verify")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val act = context as? Activity
                                if (act == null) {
                                    otpMessage = "Activity unavailable for OTP check"
                                    return@OutlinedButton
                                }
                                isOtpBusy = true
                                otpMessage = null
                                AuthManager.sendPhoneOtp(
                                    activity = act,
                                    rawPhone = registeredMobile,
                                    onCodeSent = { vId, _ ->
                                        isOtpBusy = false
                                        verificationId = vId
                                        otpMessage = "OTP sent to $registeredMobile"
                                    },
                                    onAutoVerified = {
                                        isOtpBusy = false
                                        otpMessage = "Mobile auto-verified!"
                                        onSaveShopProfile(shopName, ownerName, registeredMobile, true, shopAddress)
                                    },
                                    onError = { err ->
                                        isOtpBusy = false
                                        otpMessage = err
                                    }
                                )
                            },
                            enabled = !isOtpBusy && registeredMobile.length >= 10,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("send_phone_otp_button")
                        ) {
                            Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Send OTP")
                        }
                        Button(
                            onClick = {
                                onSaveShopProfile(
                                    shopName,
                                    ownerName,
                                    registeredMobile,
                                    profile?.mobileVerified == true,
                                    shopAddress
                                )
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_shop_profile_button")
                        ) {
                            Text("Save Profile")
                        }
                    }
                }
            }
        }

        // Cloud Backup, JSON Export & Restore Card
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = SkyBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("Cloud Backup, Export & Recovery", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "All customers, bills, and payments sync automatically to Cloud Firestore. Reinstalling the app and signing into your account restores 100% of your data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportLauncher.launch("RP_Phone_Repair_Backup_$stamp.json")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_backup_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export JSON")
                        }
                        Button(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("restore_backup_button")
                        ) {
                            Icon(Icons.Default.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore JSON")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Trash & Soft-Delete Recovery", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "$trashCount soft-deleted items safely recoverable",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { showTrashDialog = true },
                            modifier = Modifier.testTag("open_trash_button")
                        ) {
                            Text("Manage")
                        }
                    }
                }
            }
        }

        // Security & Sign Out Card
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = RoyalBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("Account Security", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Protected by Google Authentication & zero-trust Firestore rules. Signing out keeps all shop data safe in the cloud.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { showSignOutConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = UdhaarRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Secure Sign Out")
                    }
                }
            }
        }
    }

    if (showTrashDialog) {
        TrashRecoveryDialog(
            deletedCustomers = data.deletedCustomers,
            deletedBills = data.deletedBills,
            deletedPayments = data.deletedPayments,
            onRestoreCustomer = onRestoreCustomer,
            onRestoreBill = onRestoreBill,
            onRestorePayment = onRestorePayment,
            onRequestPurge = { col, id -> purgeTarget = col to id },
            onDismiss = { showTrashDialog = false }
        )
    }

    purgeTarget?.let { (collection, id) ->
        DeleteConfirmationDialog(
            title = "Permanently Delete Record?",
            message = "This will permanently erase the record from Cloud Firestore and cannot be undone.",
            confirmLabel = "Delete Forever",
            onConfirm = {
                purgeTarget = null
                onPurgeTrashItem(collection, id)
            },
            onDismiss = { purgeTarget = null }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign Out?") },
            text = {
                Text("Your customers, bills, and Udhaar records stay safely backed up in Cloud Firestore. Sign back in anytime to restore everything.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = UdhaarRed),
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showSignOutConfirm = false }) {
                    Text("Stay Signed In")
                }
            }
        )
    }
}

@Composable
private fun IncomeMetricBox(
    title: String,
    amount: Long,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = HisabCalculator.formatRupees(amount),
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                color = RoyalBlue,
                fontWeight = FontWeight.Bold
            )
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TrashRecoveryDialog(
    deletedCustomers: List<Customer>,
    deletedBills: List<RepairBill>,
    deletedPayments: List<CustomerPayment>,
    onRestoreCustomer: (String) -> Unit,
    onRestoreBill: (RepairBill) -> Unit,
    onRestorePayment: (CustomerPayment) -> Unit,
    onRequestPurge: (collection: String, id: String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trash & Recovery") },
        text = {
            if (deletedCustomers.isEmpty() && deletedBills.isEmpty() && deletedPayments.isEmpty()) {
                Text("Trash is empty. Soft-deleted customers, bills, and payments appear here for safe recovery.")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    deletedCustomers.forEach { c ->
                        item(key = "tc_${c.id}") {
                            TrashRow(
                                label = "Customer: ${c.name}",
                                sub = c.mobile,
                                onRestore = { onRestoreCustomer(c.id) },
                                onPurge = { onRequestPurge("customers", c.id) }
                            )
                        }
                    }
                    deletedBills.forEach { b ->
                        item(key = "tb_${b.id}") {
                            TrashRow(
                                label = "Bill: ${b.customerName} (${b.serviceTitle})",
                                sub = HisabCalculator.formatRupees(b.totalAmount),
                                onRestore = { onRestoreBill(b) },
                                onPurge = { onRequestPurge("bills", b.id) }
                            )
                        }
                    }
                    deletedPayments.forEach { p ->
                        item(key = "tp_${p.id}") {
                            TrashRow(
                                label = "Payment: ${p.customerName}",
                                sub = HisabCalculator.formatRupees(p.amount),
                                onRestore = { onRestorePayment(p) },
                                onPurge = { onRequestPurge("payments", p.id) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun TrashRow(
    label: String,
    sub: String,
    onRestore: () -> Unit,
    onPurge: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row {
                IconButton(onClick = onRestore, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.RestoreFromTrash, contentDescription = "Restore", tint = PaidEmerald)
                }
                IconButton(onClick = onPurge, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.DeleteForever, contentDescription = "Delete forever", tint = UdhaarRed)
                }
            }
        }
    }
}
