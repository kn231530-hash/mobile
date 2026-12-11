package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.Companion
import com.example.data.CompanionColor
import com.example.data.Expense
import com.example.data.ExpenseItem
import com.example.data.SplitMode
import com.example.data.Trip
import com.example.domain.CurrencyCatalog
import com.example.domain.SettleTransfer
import com.example.ui.components.CompanionAvatar
import com.example.ui.components.CurrencyPickerDialog
import com.example.ui.components.categoryAccentColor
import com.example.ui.components.categoryIcon
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyMediumStyle
import com.example.ui.theme.MoneySmallStyle
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(
    currentUserId: String,
    viewModel: TripDetailViewModel,
    onNavigateBack: () -> Unit
) {
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showExpenseSheet by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<Expense?>(null) }
    var editingItems by remember { mutableStateOf<List<ExpenseItem>>(emptyList()) }

    var showSettlementDialog by remember { mutableStateOf(false) }
    var prefillTransfer by remember { mutableStateOf<SettleTransfer?>(null) }
    var showDeleteTripConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }

    val currentTrip = (detailState as? UiState.Success)?.data?.trip

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("back_to_trips_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to trips"
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = currentTrip?.title ?: "Trip Ledger",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (currentTrip != null) {
                                val subtitle = listOfNotNull(
                                    currentTrip.destination.takeIf { it.isNotBlank() },
                                    "Base ${currentTrip.baseCurrency}"
                                ).joinToString(" · ")
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail && detailState is UiState.Success) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_expenses)) },
                            modifier = Modifier.testTag("tab_expenses")
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_settle_up)) },
                            modifier = Modifier.testTag("tab_settle_up")
                        )
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            icon = { Icon(Icons.Rounded.Group, contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_group)) },
                            modifier = Modifier.testTag("tab_group")
                        )
                    }
                }
            },
            floatingActionButton = {
                val bundle = (detailState as? UiState.Success)?.data
                if (bundle != null && selectedTab == 0 && bundle.companions.isNotEmpty()) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            editingExpense = null
                            editingItems = emptyList()
                            showExpenseSheet = true
                        },
                        modifier = Modifier.testTag("add_expense_fab"),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.add_expense)) }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && detailState is UiState.Success) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.background
                    ) {
                        NavigationRailItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_expenses)) }
                        )
                        NavigationRailItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_settle_up)) }
                        )
                        NavigationRailItem(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            icon = { Icon(Icons.Rounded.Group, contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_group)) }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 780.dp)
                            .fillMaxSize()
                    ) {
                        when (val state = detailState) {
                            is UiState.Loading -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }

                            is UiState.Error -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = MaterialTheme.shapes.large,
                                        color = MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            text = state.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(18.dp)
                                        )
                                    }
                                }
                            }

                            is UiState.Success -> {
                                val bundle = state.data
                                when (selectedTab) {
                                    0 -> ExpensesTab(
                                        bundle = bundle,
                                        onAddExpense = {
                                            editingExpense = null
                                            editingItems = emptyList()
                                            showExpenseSheet = true
                                        },
                                        onEditExpense = { expense ->
                                            editingExpense = expense
                                            editingItems = emptyList()
                                            showExpenseSheet = true
                                            if (expense.splitModeEnum() == SplitMode.ITEMIZED) {
                                                scope.launch {
                                                    editingItems = viewModel.loadExpenseItems(expense.id)
                                                }
                                            }
                                        }
                                    )

                                    1 -> SettleUpTab(
                                        bundle = bundle,
                                        isBusy = isBusy,
                                        onRecordTransfer = { transfer ->
                                            prefillTransfer = transfer
                                            showSettlementDialog = true
                                        },
                                        onOpenCustomSettlement = {
                                            prefillTransfer = null
                                            showSettlementDialog = true
                                        },
                                        onDeleteSettlement = { settlementId ->
                                            viewModel.deleteSettlement(settlementId)
                                        }
                                    )

                                    else -> GroupAndFxTab(
                                        bundle = bundle,
                                        currentUserId = currentUserId,
                                        isBusy = isBusy,
                                        onAddCompanion = { name, color, done ->
                                            viewModel.addCompanion(bundle.trip, name, color, done)
                                        },
                                        onRemoveCompanion = { id -> viewModel.removeCompanion(id) },
                                        onUpdateRate = { code, rate -> viewModel.updateCustomRate(bundle.trip, code, rate) },
                                        onInviteCollaborator = { uid, done ->
                                            viewModel.addCollaborator(bundle.trip, uid, done)
                                        },
                                        onDeleteTrip = { showDeleteTripConfirm = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val successBundle = (detailState as? UiState.Success)?.data

    if (showExpenseSheet && successBundle != null) {
        AddEditExpenseSheet(
            trip = successBundle.trip,
            companions = successBundle.companions,
            editingExpense = editingExpense,
            existingItems = editingItems,
            isBusy = isBusy,
            onDismiss = { showExpenseSheet = false },
            onSave = { title, category, curr, amountMinor, rate, baseMinor, paidBy, splitMode, allocations, weights, notes, dateMillis, itemDrafts ->
                viewModel.saveExpense(
                    trip = successBundle.trip,
                    existingExpenseId = editingExpense?.id,
                    title = title,
                    category = category,
                    currencyCode = curr,
                    amountMinor = amountMinor,
                    exchangeRateToBase = rate,
                    baseAmountMinor = baseMinor,
                    paidByCompanionId = paidBy,
                    splitMode = splitMode,
                    allocationsMinor = allocations,
                    splitWeights = weights,
                    notes = notes,
                    expenseDateMillis = dateMillis,
                    itemizedDrafts = itemDrafts,
                    onSaved = { showExpenseSheet = false }
                )
            },
            onDelete = editingExpense?.let { exp ->
                {
                    viewModel.deleteExpense(exp.id) {
                        showExpenseSheet = false
                    }
                }
            }
        )
    }

    if (showSettlementDialog && successBundle != null) {
        RecordSettlementDialog(
            trip = successBundle.trip,
            companions = successBundle.companions,
            prefillTransfer = prefillTransfer,
            isBusy = isBusy,
            onDismiss = { showSettlementDialog = false },
            onSave = { fromId, toId, curr, amountMinor, rate, baseMinor, note ->
                viewModel.recordSettlement(
                    trip = successBundle.trip,
                    fromCompanionId = fromId,
                    toCompanionId = toId,
                    currencyCode = curr,
                    amountMinor = amountMinor,
                    exchangeRateToBase = rate,
                    baseAmountMinor = baseMinor,
                    note = note,
                    onSaved = { showSettlementDialog = false }
                )
            }
        )
    }

    if (showDeleteTripConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteTripConfirm = false },
            title = { Text("Delete this trip?") },
            text = { Text("This permanently removes the trip, all logged expenses, and settle-up history.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteTripConfirm = false
                        viewModel.deleteTrip(onDeleted = onNavigateBack)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteTripConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ExpensesTab(
    bundle: TripDetailBundle,
    onAddExpense: () -> Unit,
    onEditExpense: (Expense) -> Unit
) {
    val companionById = remember(bundle.companions) { bundle.companions.associateBy { it.id } }
    val financeColors = LocalFinanceColors.current

    if (bundle.expenses.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = financeColors.elevatedCard,
                border = BorderStroke(1.dp, financeColors.subtleBorder),
                modifier = Modifier.widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        modifier = Modifier.size(56.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.empty_expenses_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.empty_expenses_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onAddExpense,
                        enabled = bundle.companions.isNotEmpty(),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Log First Expense")
                    }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(bundle.expenses, key = { it.id }) { expense ->
                ExpenseCard(
                    expense = expense,
                    baseCurrency = bundle.trip.baseCurrency,
                    payer = companionById[expense.paidByCompanionId],
                    onClick = { onEditExpense(expense) }
                )
            }
        }
    }
}

@Composable
private fun ExpenseCard(
    expense: Expense,
    baseCurrency: String,
    payer: Companion?,
    onClick: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val category = expense.categoryEnum()
    val splitMode = expense.splitModeEnum()
    val accent = categoryAccentColor(category)
    val dateStr = remember(expense.expenseDateMillis) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(expense.expenseDateMillis))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("expense_card_${expense.id}"),
        shape = MaterialTheme.shapes.large,
        color = financeColors.elevatedCard,
        border = BorderStroke(1.dp, financeColors.subtleBorder),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = MaterialTheme.shapes.medium,
                color = accent.copy(alpha = 0.14f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = category.label,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${payer?.name ?: "Someone"} paid · $dateStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "${splitMode.shortLabel} · ${expense.allocationsMinor.size} ways",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (!expense.currencyCode.equals(baseCurrency, ignoreCase = true)) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = expense.currencyCode,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = CurrencyCatalog.formatMinor(expense.amountMinor, expense.currencyCode),
                    style = MoneyMediumStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!expense.currencyCode.equals(baseCurrency, ignoreCase = true)) {
                    Text(
                        text = "≈ ${CurrencyCatalog.formatMinor(expense.baseAmountMinor, baseCurrency)}",
                        style = MoneySmallStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupAndFxTab(
    bundle: TripDetailBundle,
    currentUserId: String,
    isBusy: Boolean,
    onAddCompanion: (String, CompanionColor, () -> Unit) -> Unit,
    onRemoveCompanion: (String) -> Unit,
    onUpdateRate: (String, Double) -> Unit,
    onInviteCollaborator: (String, () -> Unit) -> Unit,
    onDeleteTrip: () -> Unit
) {
    val trip = bundle.trip
    val financeColors = LocalFinanceColors.current

    var newTravelerName by remember { mutableStateOf("") }
    var showRatePicker by remember { mutableStateOf(false) }
    var rateCurrencyCode by remember { mutableStateOf("EUR") }
    var showEditRateDialog by remember { mutableStateOf(false) }
    var collaboratorUidInput by remember { mutableStateOf("") }

    val activeCurrencies = remember(bundle.expenses, trip.customRates, trip.baseCurrency) {
        (bundle.expenses.map { it.currencyCode } + trip.customRates.keys)
            .distinct()
            .filter { !it.equals(trip.baseCurrency, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Travelers section
        item {
            Text(
                text = "Travelers (${bundle.companions.size})",
                style = MaterialTheme.typography.titleLarge
            )
        }

        items(bundle.companions, key = { it.id }) { comp ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = financeColors.elevatedCard,
                border = BorderStroke(1.dp, financeColors.subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompanionAvatar(comp.name, comp.colorEnum(), size = 34.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = comp.name,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    if (bundle.companions.size > 1) {
                        IconButton(onClick = { onRemoveCompanion(comp.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove ${comp.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newTravelerName,
                    onValueChange = { if (it.length <= 40) newTravelerName = it },
                    placeholder = { Text("Add another traveler…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small
                )
                Button(
                    onClick = {
                        val trimmed = newTravelerName.trim()
                        if (trimmed.isNotEmpty()) {
                            val nextColor = CompanionColor.entries[bundle.companions.size % CompanionColor.entries.size]
                            onAddCompanion(trimmed, nextColor) { newTravelerName = "" }
                        }
                    },
                    enabled = newTravelerName.trim().isNotEmpty() && !isBusy,
                    modifier = Modifier.height(54.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "Add")
                }
            }
        }

        // Trip FX Rates section
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Trip Exchange Rates", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Base currency: ${trip.baseCurrency}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { showRatePicker = true },
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Rounded.CurrencyExchange, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Set Rate")
                }
            }
        }

        if (activeCurrencies.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Foreign currency rates appear here automatically when you log expenses in another currency or add a custom FX rate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(activeCurrencies, key = { it }) { code ->
                val rate = CurrencyCatalog.getRateToBase(code, trip.baseCurrency, trip.customRates)
                val isCustom = trip.customRates.containsKey(code)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = financeColors.elevatedCard,
                    border = BorderStroke(1.dp, financeColors.subtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable {
                            rateCurrencyCode = code
                            showEditRateDialog = true
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "1 $code = ${CurrencyCatalog.formatRate(rate)} ${trip.baseCurrency}",
                                style = MoneySmallStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isCustom) "Custom trip rate" else "Default reference rate",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Collaborator Access (only trip owner)
        if (trip.ownerId == currentUserId) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text("Cloud Collaborators (${trip.memberUids.size})", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = collaboratorUidInput,
                        onValueChange = { collaboratorUidInput = it },
                        placeholder = { Text("Paste friend's User ID…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small
                    )
                    OutlinedButton(
                        onClick = {
                            onInviteCollaborator(collaboratorUidInput) {
                                collaboratorUidInput = ""
                            }
                        },
                        enabled = collaboratorUidInput.trim().isNotEmpty() && !isBusy,
                        modifier = Modifier.height(54.dp),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text("Invite")
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onDeleteTrip,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete Trip")
                }
            }
        }
    }

    if (showRatePicker) {
        CurrencyPickerDialog(
            selectedCode = rateCurrencyCode,
            title = "Choose Currency to Set Rate",
            onSelect = { info ->
                if (!info.code.equals(trip.baseCurrency, ignoreCase = true)) {
                    rateCurrencyCode = info.code
                    showEditRateDialog = true
                }
            },
            onDismiss = { showRatePicker = false }
        )
    }

    if (showEditRateDialog) {
        EditRateDialog(
            currencyCode = rateCurrencyCode,
            baseCurrency = trip.baseCurrency,
            initialRate = CurrencyCatalog.getRateToBase(rateCurrencyCode, trip.baseCurrency, trip.customRates),
            onSave = { newRate ->
                showEditRateDialog = false
                onUpdateRate(rateCurrencyCode, newRate)
            },
            onDismiss = { showEditRateDialog = false }
        )
    }
}

@Composable
private fun EditRateDialog(
    currencyCode: String,
    baseCurrency: String,
    initialRate: Double,
    onSave: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var rateText by remember { mutableStateOf(CurrencyCatalog.formatRate(initialRate)) }
    val parsed = rateText.toDoubleOrNull()?.takeIf { it > 0.0 }
    val financeColors = LocalFinanceColors.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, financeColors.subtleBorder)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Set $currencyCode → $baseCurrency Rate",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it },
                    label = { Text("1 $currencyCode in $baseCurrency") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { parsed?.let(onSave) },
                        enabled = parsed != null
                    ) {
                        Text("Save Rate")
                    }
                }
            }
        }
    }
}
