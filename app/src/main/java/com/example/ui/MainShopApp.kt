package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import com.example.R
import com.example.auth.AuthManager
import com.example.data.ShopRepository
import com.example.model.Customer
import com.example.model.ShopServiceType
import com.example.ui.components.SmsNotificationDialog
import com.example.ui.screens.CustomerDetailScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ReportsAndSettingsScreen
import com.example.ui.screens.ServicesScreen
import com.example.ui.sheets.AddEditCustomerSheet
import com.example.ui.sheets.NewBillSheet
import com.example.ui.sheets.RecordPaymentSheet
import com.example.util.SmsHelper

object ShopRoutes {
    const val DASHBOARD = "dashboard"
    const val CUSTOMERS = "customers"
    const val SERVICES = "services"
    const val REPORTS = "reports"
    const val CUSTOMER_DETAIL = "customer_detail/{customerId}"

    fun customerDetail(customerId: String): String = "customer_detail/$customerId"
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopLevelTabs = listOf(
    NavTab(ShopRoutes.DASHBOARD, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    NavTab(ShopRoutes.CUSTOMERS, R.string.nav_customers, Icons.Filled.People, Icons.Outlined.People, "nav_customers"),
    NavTab(ShopRoutes.SERVICES, R.string.nav_services, Icons.Filled.Build, Icons.Outlined.Build, "nav_services"),
    NavTab(ShopRoutes.REPORTS, R.string.nav_reports, Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_reports")
)

@Composable
fun MainShopApp(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ShopViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                ShopViewModel(
                    repository = ShopRepository(app),
                    currentUserId = currentUserId,
                    userEmail = userEmail,
                    userDisplayName = userDisplayName
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val customerFilter by viewModel.customerFilter.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val smsPrompt by viewModel.smsPrompt.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isDetailRoute = currentDestination?.route == ShopRoutes.CUSTOMER_DETAIL

    // Sheet modal states
    var showAddCustomerSheet by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var showNewBillSheet by remember { mutableStateOf(false) }
    var billInitialCustomer by remember { mutableStateOf<Customer?>(null) }
    var billInitialService by remember { mutableStateOf(ShopServiceType.MOBILE_GLASS) }
    var showReceivePaymentSheet by remember { mutableStateOf(false) }
    var paymentInitialCustomer by remember { mutableStateOf<Customer?>(null) }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail && !isDetailRoute) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        TopLevelTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && !isDetailRoute) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(12.dp))
                        TopLevelTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 860.dp).fillMaxSize()) {
                        when (val state = uiState) {
                            is UiState.Loading -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                                ) {
                                    CircularProgressIndicator()
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "Syncing R.P Phone Repair Cloud Ledger...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            is UiState.Error -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                                ) {
                                    Text(
                                        text = "Cloud Sync Issue",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    Button(
                                        onClick = {
                                            AuthManager.signOut(credentialManager, scope)
                                        }
                                    ) {
                                        Text("Switch Account / Sign Out")
                                    }
                                }
                            }

                            is UiState.Success -> {
                                val data = state.data
                                val shopName = data.profile?.shopName?.ifBlank { "R.P Phone Repair" }
                                    ?: "R.P Phone Repair"

                                NavHost(
                                    navController = navController,
                                    startDestination = ShopRoutes.DASHBOARD
                                ) {
                                    composable(ShopRoutes.DASHBOARD) {
                                        DashboardScreen(
                                            data = data,
                                            onOpenNewBill = { cust ->
                                                billInitialCustomer = cust
                                                billInitialService = ShopServiceType.MOBILE_GLASS
                                                showNewBillSheet = true
                                            },
                                            onOpenReceivePayment = { cust ->
                                                paymentInitialCustomer = cust
                                                showReceivePaymentSheet = true
                                            },
                                            onOpenAddCustomer = {
                                                editingCustomer = null
                                                showAddCustomerSheet = true
                                            },
                                            onOpenCustomerDetail = { id ->
                                                navController.navigate(ShopRoutes.customerDetail(id))
                                            },
                                            onViewAllCustomers = { navigateTab(ShopRoutes.CUSTOMERS) },
                                            onSendBillSms = { bill ->
                                                val custRemaining = data.ledgersByCustomerId[bill.customerId]?.outstandingBalance
                                                    ?: bill.remainingAmount
                                                val msg = SmsHelper.buildBillSmsMessage(
                                                    shopName = shopName,
                                                    billAmount = bill.totalAmount,
                                                    serviceType = bill.resolvedServiceType(),
                                                    paidAmount = bill.paidAmount,
                                                    remainingUdhaar = custRemaining
                                                )
                                                if (!SmsHelper.openSmsComposer(context, bill.customerMobile, msg)) {
                                                    // No SMS app available on device
                                                }
                                            },
                                            onSendReminderSms = { cust, due ->
                                                val msg = SmsHelper.buildReminderSmsMessage(
                                                    shopName = shopName,
                                                    customerName = cust.name,
                                                    remainingUdhaar = due
                                                )
                                                SmsHelper.openSmsComposer(context, cust.mobile, msg)
                                            }
                                        )
                                    }

                                    composable(ShopRoutes.CUSTOMERS) {
                                        CustomersScreen(
                                            data = data,
                                            searchQuery = searchQuery,
                                            selectedFilter = customerFilter,
                                            onSearchQueryChange = viewModel::updateSearchQuery,
                                            onFilterChange = viewModel::updateCustomerFilter,
                                            onOpenAddCustomer = {
                                                editingCustomer = null
                                                showAddCustomerSheet = true
                                            },
                                            onOpenCustomerDetail = { id ->
                                                navController.navigate(ShopRoutes.customerDetail(id))
                                            },
                                            onOpenNewBill = { cust ->
                                                billInitialCustomer = cust
                                                billInitialService = ShopServiceType.MOBILE_GLASS
                                                showNewBillSheet = true
                                            },
                                            onOpenReceivePayment = { cust ->
                                                paymentInitialCustomer = cust
                                                showReceivePaymentSheet = true
                                            },
                                            onSendReminderSms = { cust, due ->
                                                val msg = SmsHelper.buildReminderSmsMessage(
                                                    shopName = shopName,
                                                    customerName = cust.name,
                                                    remainingUdhaar = due
                                                )
                                                SmsHelper.openSmsComposer(context, cust.mobile, msg)
                                            }
                                        )
                                    }

                                    composable(ShopRoutes.SERVICES) {
                                        ServicesScreen(
                                            data = data,
                                            onSelectServiceForBill = { service ->
                                                billInitialCustomer = null
                                                billInitialService = service
                                                showNewBillSheet = true
                                            }
                                        )
                                    }

                                    composable(ShopRoutes.REPORTS) {
                                        ReportsAndSettingsScreen(
                                            data = data,
                                            isSubmitting = isSubmitting,
                                            onSaveShopProfile = viewModel::saveShopProfile,
                                            onExportJson = { viewModel.exportBackupJson(data) },
                                            onRestoreJson = { json -> viewModel.restoreBackupJson(json, data) },
                                            onRestoreCustomer = viewModel::restoreCustomer,
                                            onRestoreBill = viewModel::restoreBill,
                                            onRestorePayment = viewModel::restorePayment,
                                            onPurgeTrashItem = viewModel::purgeFromTrash,
                                            onShowMessage = { msg ->
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            },
                                            onSignOut = {
                                                AuthManager.signOut(credentialManager, scope)
                                            }
                                        )
                                    }

                                    composable(
                                        route = ShopRoutes.CUSTOMER_DETAIL,
                                        arguments = listOf(navArgument("customerId") { type = NavType.StringType })
                                    ) { backStackEntry ->
                                        val customerId = backStackEntry.arguments?.getString("customerId") ?: ""
                                        val ledger = data.ledgersByCustomerId[customerId]
                                        if (ledger == null) {
                                            LaunchedEffect(Unit) {
                                                navController.popBackStack()
                                            }
                                        } else {
                                            CustomerDetailScreen(
                                                ledger = ledger,
                                                onBack = { navController.popBackStack() },
                                                onEditCustomer = { cust ->
                                                    editingCustomer = cust
                                                    showAddCustomerSheet = true
                                                },
                                                onNewBill = { cust ->
                                                    billInitialCustomer = cust
                                                    billInitialService = ShopServiceType.MOBILE_GLASS
                                                    showNewBillSheet = true
                                                },
                                                onReceivePayment = { cust ->
                                                    paymentInitialCustomer = cust
                                                    showReceivePaymentSheet = true
                                                },
                                                onSendBillSms = { bill, custRemaining ->
                                                    val msg = SmsHelper.buildBillSmsMessage(
                                                        shopName = shopName,
                                                        billAmount = bill.totalAmount,
                                                        serviceType = bill.resolvedServiceType(),
                                                        paidAmount = bill.paidAmount,
                                                        remainingUdhaar = custRemaining
                                                    )
                                                    SmsHelper.openSmsComposer(context, bill.customerMobile, msg)
                                                },
                                                onSendPaymentSms = { payment, custRemaining ->
                                                    val msg = SmsHelper.buildPaymentSmsMessage(
                                                        shopName = shopName,
                                                        paidAmount = payment.amount,
                                                        remainingUdhaar = custRemaining
                                                    )
                                                    SmsHelper.openSmsComposer(context, payment.customerMobile, msg)
                                                },
                                                onSendReminderSms = { cust, due ->
                                                    val msg = SmsHelper.buildReminderSmsMessage(
                                                        shopName = shopName,
                                                        customerName = cust.name,
                                                        remainingUdhaar = due
                                                    )
                                                    SmsHelper.openSmsComposer(context, cust.mobile, msg)
                                                },
                                                onSoftDeleteCustomer = { cust ->
                                                    viewModel.softDeleteCustomer(cust.id)
                                                    navController.popBackStack()
                                                },
                                                onSoftDeleteBill = viewModel::softDeleteBill,
                                                onSoftDeletePayment = viewModel::softDeletePayment
                                            )
                                        }
                                    }
                                }

                                // Sheets
                                if (showAddCustomerSheet) {
                                    AddEditCustomerSheet(
                                        existingCustomer = editingCustomer,
                                        isSubmitting = isSubmitting,
                                        onSave = { name, mobile, altMobile, mohalla ->
                                            val target = editingCustomer
                                            if (target == null) {
                                                viewModel.addCustomer(name, mobile, altMobile, mohalla) {
                                                    showAddCustomerSheet = false
                                                }
                                            } else {
                                                viewModel.updateCustomer(target.id, name, mobile, altMobile, mohalla) {
                                                    showAddCustomerSheet = false
                                                    editingCustomer = null
                                                }
                                            }
                                        },
                                        onDismiss = {
                                            showAddCustomerSheet = false
                                            editingCustomer = null
                                        }
                                    )
                                }

                                if (showNewBillSheet) {
                                    NewBillSheet(
                                        customers = data.activeCustomers,
                                        initialCustomer = billInitialCustomer,
                                        initialService = billInitialService,
                                        isSubmitting = isSubmitting,
                                        onQuickAddCustomer = {
                                            showNewBillSheet = false
                                            editingCustomer = null
                                            showAddCustomerSheet = true
                                        },
                                        onCreateBill = { customer, service, deviceModel, notes, total, paid, method, reqId ->
                                            val currentDue = data.ledgersByCustomerId[customer.id]?.outstandingBalance ?: 0L
                                            viewModel.createBill(
                                                customer = customer,
                                                currentCustomerOutstanding = currentDue,
                                                serviceType = service,
                                                deviceModel = deviceModel,
                                                notes = notes,
                                                totalAmount = total,
                                                paidAmount = paid,
                                                paymentMethod = method,
                                                clientRequestId = reqId,
                                                shopName = shopName,
                                                onDone = { showNewBillSheet = false }
                                            )
                                        },
                                        onDismiss = { showNewBillSheet = false }
                                    )
                                }

                                if (showReceivePaymentSheet) {
                                    val outstandingMap = data.ledgersByCustomerId.mapValues { it.value.outstandingBalance }
                                    val pendingBillsMap = data.ledgersByCustomerId.mapValues { (_, ledger) ->
                                        ledger.bills.filter { it.remainingAmount > 0L }
                                    }
                                    RecordPaymentSheet(
                                        customers = data.activeCustomers,
                                        outstandingByCustomer = outstandingMap,
                                        pendingBillsByCustomer = pendingBillsMap,
                                        initialCustomer = paymentInitialCustomer,
                                        isSubmitting = isSubmitting,
                                        onRecordPayment = { customer, amount, method, notes, linkedBill, reqId ->
                                            val currentDue = outstandingMap[customer.id] ?: 0L
                                            viewModel.recordPayment(
                                                customer = customer,
                                                currentCustomerOutstanding = currentDue,
                                                amount = amount,
                                                paymentMethod = method,
                                                notes = notes,
                                                linkedBill = linkedBill,
                                                clientRequestId = reqId,
                                                shopName = shopName,
                                                onDone = { showReceivePaymentSheet = false }
                                            )
                                        },
                                        onDismiss = { showReceivePaymentSheet = false }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    smsPrompt?.let { prompt ->
        SmsNotificationDialog(
            prompt = prompt,
            onSendSms = {
                SmsHelper.openSmsComposer(context, prompt.mobile, prompt.message)
                viewModel.dismissSmsPrompt()
            },
            onDismiss = { viewModel.dismissSmsPrompt() }
        )
    }
}
