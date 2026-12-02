package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Customer
import com.example.ui.CustomerFilter
import com.example.ui.ShopDashboardData
import com.example.ui.components.CustomerSummaryCard
import com.example.util.HisabCalculator

@Composable
fun CustomersScreen(
    data: ShopDashboardData,
    searchQuery: String,
    selectedFilter: CustomerFilter,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (CustomerFilter) -> Unit,
    onOpenAddCustomer: () -> Unit,
    onOpenCustomerDetail: (String) -> Unit,
    onOpenNewBill: (Customer) -> Unit,
    onOpenReceivePayment: (Customer) -> Unit,
    onSendReminderSms: (Customer, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val displayedCustomers = remember(data.activeCustomers, data.ledgersByCustomerId, searchQuery, selectedFilter) {
        val searched = HisabCalculator.filterCustomers(data.activeCustomers, searchQuery)
        when (selectedFilter) {
            CustomerFilter.ALL -> searched
            CustomerFilter.UDHAAR_PENDING -> searched.filter {
                (data.ledgersByCustomerId[it.id]?.outstandingBalance ?: 0L) > 0L
            }
            CustomerFilter.SETTLED -> searched.filter {
                (data.ledgersByCustomerId[it.id]?.outstandingBalance ?: 0L) <= 0L
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenAddCustomer,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_customer_fab")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Add customer")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Customers (${data.activeCustomers.size})",
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search name, mobile, or mohalla...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_search_input")
            )

            Spacer(Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = selectedFilter == CustomerFilter.ALL,
                    onClick = { onFilterChange(CustomerFilter.ALL) },
                    label = { Text("All") }
                )
                FilterChip(
                    selected = selectedFilter == CustomerFilter.UDHAAR_PENDING,
                    onClick = { onFilterChange(CustomerFilter.UDHAAR_PENDING) },
                    label = { Text("Udhaar Due") }
                )
                FilterChip(
                    selected = selectedFilter == CustomerFilter.SETTLED,
                    onClick = { onFilterChange(CustomerFilter.SETTLED) },
                    label = { Text("Settled") }
                )
            }

            if (displayedCustomers.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_customers_1796205374676),
                        contentDescription = stringResource(R.string.cd_empty_customers),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(180.dp)
                            .clip(RoundedCornerShape(18.dp))
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (searchQuery.isNotBlank()) "No matching customers found" else "No customers added yet",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Save customer mobile numbers and mohalla addresses to track every repair bill and Udhaar balance in the cloud.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onOpenAddCustomer) {
                        Text("Add First Customer")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(displayedCustomers, key = { it.id }) { customer ->
                        val ledger = data.ledgersByCustomerId[customer.id]
                        val due = ledger?.outstandingBalance ?: 0L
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
            }
        }
    }
}
