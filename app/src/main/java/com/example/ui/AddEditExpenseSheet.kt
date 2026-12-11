package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.Companion
import com.example.data.Expense
import com.example.data.ExpenseCategory
import com.example.data.ExpenseItem
import com.example.data.ExpenseItemDraft
import com.example.data.SplitMode
import com.example.data.Trip
import com.example.domain.CurrencyCatalog
import com.example.domain.SplitCalculator
import com.example.ui.components.CompanionAvatar
import com.example.ui.components.CurrencyPickerDialog
import com.example.ui.components.categoryIcon
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyMediumStyle
import com.example.ui.theme.MoneySmallStyle
import kotlin.math.abs

private data class ItemRowUiState(
    val id: Int,
    val label: String,
    val amountText: String,
    val assignedIds: Set<String>
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditExpenseSheet(
    trip: Trip,
    companions: List<Companion>,
    editingExpense: Expense?,
    existingItems: List<ExpenseItem>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        category: ExpenseCategory,
        currencyCode: String,
        amountMinor: Long,
        exchangeRateToBase: Double,
        baseAmountMinor: Long,
        paidByCompanionId: String,
        splitMode: SplitMode,
        allocationsMinor: Map<String, Long>,
        splitWeights: Map<String, Double>,
        notes: String,
        expenseDateMillis: Long,
        itemizedDrafts: List<ExpenseItemDraft>
    ) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val financeColors = LocalFinanceColors.current

    var title by remember { mutableStateOf(editingExpense?.title ?: "") }
    var category by remember { mutableStateOf(editingExpense?.categoryEnum() ?: ExpenseCategory.FOOD) }
    var currencyCode by remember { mutableStateOf(editingExpense?.currencyCode ?: trip.baseCurrency) }
    var amountText by remember {
        mutableStateOf(
            if (editingExpense != null) {
                CurrencyCatalog.minorToEditableMajor(editingExpense.amountMinor, editingExpense.currencyCode)
            } else ""
        )
    }
    var exchangeRateText by remember {
        mutableStateOf(
            if (editingExpense != null) {
                CurrencyCatalog.formatRate(editingExpense.exchangeRateToBase)
            } else {
                CurrencyCatalog.formatRate(
                    CurrencyCatalog.getRateToBase(currencyCode, trip.baseCurrency, trip.customRates)
                )
            }
        )
    }
    var isEditingRate by remember { mutableStateOf(false) }
    var showCurrencyPicker by remember { mutableStateOf(false) }

    var paidByCompanionId by remember {
        mutableStateOf(editingExpense?.paidByCompanionId ?: companions.firstOrNull()?.id.orEmpty())
    }
    var splitMode by remember { mutableStateOf(editingExpense?.splitModeEnum() ?: SplitMode.EQUAL) }
    var notes by remember { mutableStateOf(editingExpense?.notes ?: "") }

    // Equal split participants
    val equalSelectedIds = remember {
        mutableStateMapOf<String, Boolean>().apply {
            val initialSet = editingExpense?.allocationsMinor?.keys ?: companions.map { it.id }.toSet()
            companions.forEach { put(it.id, it.id in initialSet) }
        }
    }

    // Exact split text per companion
    val exactTexts = remember {
        mutableStateMapOf<String, String>().apply {
            companions.forEach { comp ->
                val initial = editingExpense?.allocationsMinor?.get(comp.id)
                put(
                    comp.id,
                    if (initial != null && editingExpense.splitModeEnum() == SplitMode.EXACT) {
                        CurrencyCatalog.minorToEditableMajor(initial, currencyCode)
                    } else ""
                )
            }
        }
    }

    // Shares weights
    val shareWeights = remember {
        mutableStateMapOf<String, Double>().apply {
            companions.forEach { comp ->
                val existing = if (editingExpense?.splitModeEnum() == SplitMode.SHARES) {
                    editingExpense.splitWeights[comp.id]
                } else null
                put(comp.id, existing ?: 1.0)
            }
        }
    }

    // Percentage inputs
    val percentTexts = remember {
        mutableStateMapOf<String, String>().apply {
            val defaultPct = if (companions.isNotEmpty()) 100.0 / companions.size else 100.0
            companions.forEach { comp ->
                val existing = if (editingExpense?.splitModeEnum() == SplitMode.PERCENT) {
                    editingExpense.splitWeights[comp.id]
                } else null
                put(
                    comp.id,
                    String.format(java.util.Locale.US, "%.1f", existing ?: defaultPct).removeSuffix(".0")
                )
            }
        }
    }

    // Itemized receipt rows
    var nextItemId by remember { mutableStateOf(1) }
    val itemRows = remember {
        mutableStateListOf<ItemRowUiState>().apply {
            if (existingItems.isNotEmpty()) {
                existingItems.forEachIndexed { index, item ->
                    add(
                        ItemRowUiState(
                            id = index + 1,
                            label = item.label,
                            amountText = CurrencyCatalog.minorToEditableMajor(item.amountMinor, currencyCode),
                            assignedIds = item.assignedCompanionIds.toSet()
                        )
                    )
                }
                nextItemId = existingItems.size + 1
            } else {
                add(
                    ItemRowUiState(
                        id = 1,
                        label = "",
                        amountText = "",
                        assignedIds = companions.map { it.id }.toSet()
                    )
                )
                nextItemId = 2
            }
        }
    }

    LaunchedEffect(existingItems) {
        if (existingItems.isNotEmpty() && itemRows.size == 1 && itemRows.first().label.isBlank()) {
            itemRows.clear()
            existingItems.forEachIndexed { idx, item ->
                itemRows.add(
                    ItemRowUiState(
                        id = idx + 1,
                        label = item.label,
                        amountText = CurrencyCatalog.minorToEditableMajor(item.amountMinor, currencyCode),
                        assignedIds = item.assignedCompanionIds.toSet()
                    )
                )
            }
            nextItemId = existingItems.size + 1
        }
    }

    // Derived itemized drafts & total
    val itemizedDrafts: List<ExpenseItemDraft> = itemRows.mapNotNull { row ->
        val minor = CurrencyCatalog.parseMajorToMinor(row.amountText, currencyCode) ?: return@mapNotNull null
        val lbl = row.label.trim().ifEmpty { "Item #${row.id}" }
        val assigned = row.assignedIds.filter { id -> companions.any { it.id == id } }
        if (assigned.isEmpty()) return@mapNotNull null
        ExpenseItemDraft(label = lbl.take(80), amountMinor = minor, assignedCompanionIds = assigned)
    }

    val effectiveAmountMinor: Long = if (splitMode == SplitMode.ITEMIZED) {
        itemizedDrafts.sumOf { it.amountMinor }
    } else {
        CurrencyCatalog.parseMajorToMinor(amountText, currencyCode) ?: 0L
    }

    val effectiveRate = if (currencyCode.equals(trip.baseCurrency, ignoreCase = true)) {
        1.0
    } else {
        exchangeRateText.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: CurrencyCatalog.getRateToBase(currencyCode, trip.baseCurrency, trip.customRates)
    }

    val convertedBaseMinor = CurrencyCatalog.convertMinorToBaseMinor(
        amountMinor = effectiveAmountMinor,
        fromCode = currencyCode,
        toCode = trip.baseCurrency,
        rateToBase = effectiveRate
    )

    // Compute live allocations & validity for current SplitMode
    val (allocationsMinor, splitWeightsToSave, splitValidationMessage) = remember(
        splitMode,
        effectiveAmountMinor,
        companions,
        equalSelectedIds.toMap(),
        exactTexts.toMap(),
        shareWeights.toMap(),
        percentTexts.toMap(),
        itemizedDrafts
    ) {
        when (splitMode) {
            SplitMode.EQUAL -> {
                val selected = companions.filter { equalSelectedIds[it.id] == true }.map { it.id }
                val alloc = SplitCalculator.computeEqualAllocations(effectiveAmountMinor, selected)
                val msg = if (selected.isEmpty()) "Select at least one person" else null
                Triple(alloc, emptyMap<String, Double>(), msg)
            }

            SplitMode.EXACT -> {
                val parsed = companions.associate { comp ->
                    comp.id to (CurrencyCatalog.parseMajorToMinor(exactTexts[comp.id].orEmpty(), currencyCode) ?: 0L)
                }.filterValues { it > 0L }
                val sum = parsed.values.sum()
                val diff = effectiveAmountMinor - sum
                val msg = when {
                    effectiveAmountMinor <= 0L -> "Enter total expense amount first"
                    diff != 0L -> if (diff > 0L) {
                        "${CurrencyCatalog.formatMinor(diff, currencyCode)} remaining to assign"
                    } else {
                        "${CurrencyCatalog.formatMinor(abs(diff), currencyCode)} over total"
                    }
                    else -> null
                }
                Triple(parsed, emptyMap(), msg)
            }

            SplitMode.SHARES -> {
                val activeWeights = shareWeights.filterValues { it > 0.0 }
                val alloc = SplitCalculator.computeWeightedAllocations(effectiveAmountMinor, activeWeights)
                val msg = if (activeWeights.isEmpty()) "Assign at least 1 share" else null
                Triple(alloc, activeWeights.toMap(), msg)
            }

            SplitMode.PERCENT -> {
                val pcts = companions.associate { comp ->
                    comp.id to (percentTexts[comp.id]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0)
                }.filterValues { it > 0.0 }
                val sumPct = pcts.values.sum()
                val alloc = if (abs(sumPct - 100.0) <= 0.15) {
                    SplitCalculator.computeWeightedAllocations(effectiveAmountMinor, pcts)
                } else emptyMap()
                val msg = if (abs(sumPct - 100.0) > 0.15) {
                    String.format(java.util.Locale.US, "Percentages total %.1f%% (must equal 100%%)", sumPct)
                } else null
                Triple(alloc, pcts, msg)
            }

            SplitMode.ITEMIZED -> {
                val tempItems = itemizedDrafts.map {
                    ExpenseItem(
                        label = it.label,
                        amountMinor = it.amountMinor,
                        assignedCompanionIds = it.assignedCompanionIds
                    )
                }
                val alloc = SplitCalculator.computeItemizedAllocations(tempItems)
                val msg = if (itemizedDrafts.isEmpty() || alloc.isEmpty()) {
                    "Add at least one receipt item with amount & assigned travelers"
                } else null
                Triple(alloc, emptyMap(), msg)
            }
        }
    }

    val canSave = title.trim().isNotEmpty() &&
        effectiveAmountMinor > 0L &&
        paidByCompanionId.isNotBlank() &&
        allocationsMinor.isNotEmpty() &&
        splitValidationMessage == null &&
        !isBusy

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
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingExpense == null) "Log Shared Expense" else "Edit Expense",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (editingExpense != null && onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_expense_button")) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete expense",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 100) title = it },
                label = { Text("What was it for? *") },
                placeholder = { Text("e.g., Shinjuku Izakaya, Bullet Train") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_title_input"),
                shape = MaterialTheme.shapes.small
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Category horizontal chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpenseCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        leadingIcon = {
                            Icon(
                                imageVector = categoryIcon(cat),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(cat.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Currency + Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .height(56.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { showCurrencyPicker = true }
                        .testTag("expense_currency_button"),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currencyCode,
                            style = MoneyMediumStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.CurrencyExchange,
                            contentDescription = "Change currency",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (splitMode == SplitMode.ITEMIZED) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, financeColors.subtleBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Itemized Total",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = CurrencyCatalog.formatMinor(effectiveAmountMinor, currencyCode),
                                style = MoneyMediumStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount ($currencyCode) *") },
                        placeholder = { Text(if (CurrencyCatalog.getOrDefault(currencyCode).decimalDigits == 0) "4500" else "45.00") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("expense_amount_input"),
                        shape = MaterialTheme.shapes.small
                    )
                }
            }

            // Multi-currency FX conversion card
            if (!currencyCode.equals(trip.baseCurrency, ignoreCase = true)) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, financeColors.subtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "1 $currencyCode = ${CurrencyCatalog.formatRate(effectiveRate)} ${trip.baseCurrency}",
                                    style = MoneySmallStyle,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Converted: ${CurrencyCatalog.formatMinor(convertedBaseMinor, trip.baseCurrency)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            TextButton(onClick = { isEditingRate = !isEditingRate }) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isEditingRate) "Done" else "Edit FX")
                            }
                        }
                        if (isEditingRate) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = exchangeRateText,
                                onValueChange = { exchangeRateText = it },
                                label = { Text("Custom rate (1 $currencyCode in ${trip.baseCurrency})") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Paid By",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                companions.forEach { comp ->
                    val selected = comp.id == paidByCompanionId
                    FilterChip(
                        selected = selected,
                        onClick = { paidByCompanionId = comp.id },
                        leadingIcon = {
                            CompanionAvatar(
                                name = comp.name,
                                color = comp.colorEnum(),
                                size = 22.dp
                            )
                        },
                        label = { Text(comp.name) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "How to Split",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SplitMode.entries.forEach { mode ->
                    FilterChip(
                        selected = splitMode == mode,
                        onClick = { splitMode = mode },
                        modifier = Modifier.testTag("split_mode_${mode.name}"),
                        label = { Text(mode.shortLabel) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Mode-specific unequal / itemized UI
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = financeColors.elevatedCard,
                border = BorderStroke(1.dp, financeColors.subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    when (splitMode) {
                        SplitMode.EQUAL -> {
                            companions.forEach { comp ->
                                val checked = equalSelectedIds[comp.id] == true
                                val shareMinor = allocationsMinor[comp.id] ?: 0L
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { equalSelectedIds[comp.id] = !checked }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { equalSelectedIds[comp.id] = it }
                                    )
                                    CompanionAvatar(comp.name, comp.colorEnum(), size = 28.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = comp.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = CurrencyCatalog.formatMinor(shareMinor, currencyCode),
                                        style = MoneySmallStyle,
                                        color = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        SplitMode.EXACT -> {
                            companions.forEach { comp ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompanionAvatar(comp.name, comp.colorEnum(), size = 30.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = comp.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = exactTexts[comp.id].orEmpty(),
                                        onValueChange = { exactTexts[comp.id] = it },
                                        placeholder = { Text("0") },
                                        prefix = { Text(CurrencyCatalog.getOrDefault(currencyCode).symbol) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .width(130.dp)
                                            .testTag("exact_input_${comp.id}"),
                                        shape = MaterialTheme.shapes.small
                                    )
                                }
                            }
                        }

                        SplitMode.SHARES -> {
                            companions.forEach { comp ->
                                val weight = shareWeights[comp.id] ?: 1.0
                                val shareMinor = allocationsMinor[comp.id] ?: 0L
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompanionAvatar(comp.name, comp.colorEnum(), size = 28.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(comp.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = CurrencyCatalog.formatMinor(shareMinor, currencyCode),
                                            style = MoneySmallStyle,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            shareWeights[comp.id] = (weight - 0.5).coerceAtLeast(0.0)
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease share")
                                    }
                                    Text(
                                        text = "${String.format(java.util.Locale.US, "%.1f", weight).removeSuffix(".0")}x",
                                        style = MoneySmallStyle
                                    )
                                    IconButton(
                                        onClick = {
                                            shareWeights[comp.id] = (weight + 0.5).coerceAtMost(20.0)
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Increase share")
                                    }
                                }
                            }
                        }

                        SplitMode.PERCENT -> {
                            companions.forEach { comp ->
                                val shareMinor = allocationsMinor[comp.id] ?: 0L
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompanionAvatar(comp.name, comp.colorEnum(), size = 28.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(comp.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = CurrencyCatalog.formatMinor(shareMinor, currencyCode),
                                            style = MoneySmallStyle,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    OutlinedTextField(
                                        value = percentTexts[comp.id].orEmpty(),
                                        onValueChange = { percentTexts[comp.id] = it },
                                        suffix = { Text("%") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.width(104.dp),
                                        shape = MaterialTheme.shapes.small
                                    )
                                }
                            }
                        }

                        SplitMode.ITEMIZED -> {
                            itemRows.forEachIndexed { idx, row ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = row.label,
                                            onValueChange = { newVal ->
                                                if (newVal.length <= 80) itemRows[idx] = row.copy(label = newVal)
                                            },
                                            placeholder = { Text("Item ${idx + 1} (e.g., Sashimi)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                            shape = MaterialTheme.shapes.small
                                        )
                                        OutlinedTextField(
                                            value = row.amountText,
                                            onValueChange = { newVal ->
                                                itemRows[idx] = row.copy(amountText = newVal)
                                            },
                                            placeholder = { Text("0") },
                                            prefix = { Text(CurrencyCatalog.getOrDefault(currencyCode).symbol) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier.width(112.dp),
                                            shape = MaterialTheme.shapes.small
                                        )
                                        if (itemRows.size > 1) {
                                            IconButton(onClick = { itemRows.removeAt(idx) }) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Remove item")
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        companions.forEach { comp ->
                                            val isAssigned = comp.id in row.assignedIds
                                            FilterChip(
                                                selected = isAssigned,
                                                onClick = {
                                                    val updated = if (isAssigned) {
                                                        row.assignedIds - comp.id
                                                    } else {
                                                        row.assignedIds + comp.id
                                                    }
                                                    itemRows[idx] = row.copy(assignedIds = updated)
                                                },
                                                label = { Text(comp.name, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    if (idx < itemRows.lastIndex) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        HorizontalDivider(color = financeColors.subtleBorder)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    itemRows.add(
                                        ItemRowUiState(
                                            id = nextItemId++,
                                            label = "",
                                            amountText = "",
                                            assignedIds = companions.map { it.id }.toSet()
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Receipt Item")
                            }
                        }
                    }

                    if (splitValidationMessage != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = splitValidationMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else if (allocationsMinor.isNotEmpty() && effectiveAmountMinor > 0L) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = financeColors.creditContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = financeColors.creditText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Split balanced (${CurrencyCatalog.formatMinor(effectiveAmountMinor, currencyCode)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = financeColors.creditText
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 300) notes = it },
                label = { Text("Note (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small
            )

            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = {
                    onSave(
                        title,
                        category,
                        currencyCode,
                        effectiveAmountMinor,
                        effectiveRate,
                        convertedBaseMinor,
                        paidByCompanionId,
                        splitMode,
                        allocationsMinor,
                        splitWeightsToSave,
                        notes,
                        editingExpense?.expenseDateMillis ?: System.currentTimeMillis(),
                        itemizedDrafts
                    )
                },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_expense_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(if (editingExpense == null) "Save Expense" else "Update Expense")
                }
            }
        }
    }

    if (showCurrencyPicker) {
        CurrencyPickerDialog(
            selectedCode = currencyCode,
            title = "Expense Currency",
            onSelect = { info ->
                currencyCode = info.code
                val newRate = CurrencyCatalog.getRateToBase(info.code, trip.baseCurrency, trip.customRates)
                exchangeRateText = CurrencyCatalog.formatRate(newRate)
            },
            onDismiss = { showCurrencyPicker = false }
        )
    }
}
