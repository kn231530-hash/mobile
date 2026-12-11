package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.R
import com.example.data.Companion
import com.example.data.CompanionColor
import com.example.data.Settlement
import com.example.data.Trip
import com.example.domain.CompanionBalance
import com.example.domain.CurrencyCatalog
import com.example.domain.SettleTransfer
import com.example.ui.components.CompanionAvatar
import com.example.ui.components.CurrencyPickerDialog
import com.example.ui.components.categoryAccentColor
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyLargeStyle
import com.example.ui.theme.MoneyMediumStyle
import com.example.ui.theme.MoneySmallStyle
import java.text.DateFormat
import java.util.Date

@Composable
fun SettleUpTab(
    bundle: TripDetailBundle,
    isBusy: Boolean,
    onRecordTransfer: (SettleTransfer) -> Unit,
    onOpenCustomSettlement: () -> Unit,
    onDeleteSettlement: (String) -> Unit
) {
    val trip = bundle.trip
    val summary = bundle.settleSummary
    val companionById = remember(bundle.companions) { bundle.companions.associateBy { it.id } }
    val financeColors = LocalFinanceColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Total Spend & Multi-Currency Breakdown
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "TOTAL GROUP SPEND (${trip.baseCurrency})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = CurrencyCatalog.formatMinor(summary.totalSpendBaseMinor, trip.baseCurrency),
                        style = MoneyLargeStyle,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    if (summary.currencyTotals.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            summary.currencyTotals.forEach { curr ->
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = financeColors.elevatedCard,
                                    border = BorderStroke(1.dp, financeColors.subtleBorder)
                                ) {
                                    Text(
                                        text = "${curr.currencyCode}: ${CurrencyCatalog.formatMinor(curr.totalOriginalMinor, curr.currencyCode)}",
                                        style = MoneySmallStyle,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (summary.categoryBreakdown.isNotEmpty() && summary.totalSpendBaseMinor > 0L) {
                        Spacer(modifier = Modifier.height(14.dp))
                        // Proportional stacked spend bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(999.dp))
                        ) {
                            summary.categoryBreakdown.forEach { item ->
                                val fraction = (item.totalBaseMinor.toFloat() / summary.totalSpendBaseMinor.toFloat())
                                    .coerceAtLeast(0.02f)
                                Box(
                                    modifier = Modifier
                                        .weight(fraction)
                                        .height(10.dp)
                                        .background(categoryAccentColor(item.category))
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            summary.categoryBreakdown.forEach { item ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(categoryAccentColor(item.category))
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "${item.category.label} · ${CurrencyCatalog.formatMinor(item.totalBaseMinor, trip.baseCurrency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Suggested Settle-Up Plan
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Settle-Up Plan",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Minimum transfers to clear every balance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (bundle.companions.size >= 2) {
                    OutlinedButton(
                        onClick = onOpenCustomSettlement,
                        modifier = Modifier.testTag("record_custom_payment_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Log Payment")
                    }
                }
            }
        }

        if (summary.suggestedTransfers.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = financeColors.creditContainer,
                    border = BorderStroke(1.dp, financeColors.creditText.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = financeColors.creditText,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.all_settled_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = financeColors.creditText
                            )
                            Text(
                                text = stringResource(R.string.all_settled_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = financeColors.creditText.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        } else {
            items(
                summary.suggestedTransfers,
                key = { "${it.fromCompanionId}_${it.toCompanionId}" }
            ) { transfer ->
                val fromComp = companionById[transfer.fromCompanionId]
                val toComp = companionById[transfer.toCompanionId]
                SuggestedTransferCard(
                    fromCompanion = fromComp,
                    toCompanion = toComp,
                    amountFormatted = CurrencyCatalog.formatMinor(transfer.amountBaseMinor, trip.baseCurrency),
                    isBusy = isBusy,
                    onRecord = { onRecordTransfer(transfer) }
                )
            }
        }

        // 3. Individual Traveler Balances
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Traveler Balances",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        items(summary.balances, key = { it.companion.id }) { balance ->
            CompanionBalanceCard(
                balance = balance,
                baseCurrency = trip.baseCurrency
            )
        }

        // 4. Recorded Settlements History
        if (bundle.settlements.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Recorded Payments",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            items(bundle.settlements, key = { it.id }) { settlement ->
                SettlementHistoryRow(
                    settlement = settlement,
                    fromName = companionById[settlement.fromCompanionId]?.name ?: "Traveler",
                    toName = companionById[settlement.toCompanionId]?.name ?: "Traveler",
                    baseCurrency = trip.baseCurrency,
                    onDelete = { onDeleteSettlement(settlement.id) }
                )
            }
        }
    }
}

@Composable
private fun SuggestedTransferCard(
    fromCompanion: Companion?,
    toCompanion: Companion?,
    amountFormatted: String,
    isBusy: Boolean,
    onRecord: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val fromName = fromCompanion?.name ?: "Traveler"
    val toName = toCompanion?.name ?: "Traveler"

    Surface(
        shape = MaterialTheme.shapes.large,
        color = financeColors.elevatedCard,
        border = BorderStroke(1.dp, financeColors.subtleBorder),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompanionAvatar(
                name = fromName,
                color = fromCompanion?.colorEnum() ?: CompanionColor.CORAL,
                size = 38.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = fromName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "pays",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 6.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = toName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = amountFormatted,
                    style = MoneyMediumStyle,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onRecord,
                enabled = !isBusy,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.testTag("settle_transfer_button_${fromCompanion?.id}_${toCompanion?.id}")
            ) {
                Text("Settle")
            }
        }
    }
}

@Composable
private fun CompanionBalanceCard(
    balance: CompanionBalance,
    baseCurrency: String
) {
    val financeColors = LocalFinanceColors.current
    val net = balance.netBalanceBaseMinor
    val statusColor = when {
        net > 0L -> financeColors.creditText
        net < 0L -> financeColors.debtText
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusBg = when {
        net > 0L -> financeColors.creditContainer
        net < 0L -> financeColors.debtContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val statusLabel = when {
        net > 0L -> "Gets back ${CurrencyCatalog.formatMinor(net, baseCurrency)}"
        net < 0L -> "Owes ${CurrencyCatalog.formatMinor(kotlin.math.abs(net), baseCurrency)}"
        else -> "Settled"
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = financeColors.elevatedCard,
        border = BorderStroke(1.dp, financeColors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompanionAvatar(
                    name = balance.companion.name,
                    color = balance.companion.colorEnum(),
                    size = 36.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = balance.companion.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusBg
                ) {
                    Text(
                        text = statusLabel,
                        style = MoneySmallStyle,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = financeColors.subtleBorder)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Paid: ${CurrencyCatalog.formatMinor(balance.totalPaidBaseMinor, baseCurrency)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Share: ${CurrencyCatalog.formatMinor(balance.totalShareBaseMinor, baseCurrency)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (balance.settlementsSentBaseMinor > 0L || balance.settlementsReceivedBaseMinor > 0L) {
                    val settledNet = balance.settlementsSentBaseMinor - balance.settlementsReceivedBaseMinor
                    Text(
                        text = "Settled: ${CurrencyCatalog.formatMinor(settledNet, baseCurrency, includeSign = true)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SettlementHistoryRow(
    settlement: Settlement,
    fromName: String,
    toName: String,
    baseCurrency: String,
    onDelete: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val dateStr = remember(settlement.settledAtMillis) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(settlement.settledAtMillis))
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = financeColors.elevatedCard,
        border = BorderStroke(1.dp, financeColors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$fromName paid $toName",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val primaryAmt = CurrencyCatalog.formatMinor(settlement.amountMinor, settlement.currencyCode)
                val baseHint = if (!settlement.currencyCode.equals(baseCurrency, ignoreCase = true)) {
                    " (${CurrencyCatalog.formatMinor(settlement.baseAmountMinor, baseCurrency)})"
                } else ""
                Text(
                    text = "$primaryAmt$baseHint · $dateStr" +
                        if (settlement.note.isNotBlank()) " · ${settlement.note}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete payment",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun RecordSettlementDialog(
    trip: Trip,
    companions: List<Companion>,
    prefillTransfer: SettleTransfer?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        fromCompanionId: String,
        toCompanionId: String,
        currencyCode: String,
        amountMinor: Long,
        exchangeRateToBase: Double,
        baseAmountMinor: Long,
        note: String
    ) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var fromId by remember {
        mutableStateOf(prefillTransfer?.fromCompanionId ?: companions.firstOrNull()?.id.orEmpty())
    }
    var toId by remember {
        mutableStateOf(
            prefillTransfer?.toCompanionId
                ?: companions.firstOrNull { it.id != fromId }?.id
                ?: companions.firstOrNull()?.id.orEmpty()
        )
    }
    var currencyCode by remember { mutableStateOf(trip.baseCurrency) }
    var amountText by remember {
        mutableStateOf(
            if (prefillTransfer != null) {
                CurrencyCatalog.minorToEditableMajor(prefillTransfer.amountBaseMinor, trip.baseCurrency)
            } else ""
        )
    }
    var note by remember { mutableStateOf("") }
    var showCurrencyPicker by remember { mutableStateOf(false) }

    val amountMinor = CurrencyCatalog.parseMajorToMinor(amountText, currencyCode) ?: 0L
    val rateToBase = CurrencyCatalog.getRateToBase(currencyCode, trip.baseCurrency, trip.customRates)
    val baseAmountMinor = CurrencyCatalog.convertMinorToBaseMinor(
        amountMinor = amountMinor,
        fromCode = currencyCode,
        toCode = trip.baseCurrency,
        rateToBase = rateToBase
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, financeColors.subtleBorder)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Record Settlement",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(14.dp))

                Text("From (Payer)", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    companions.forEach { comp ->
                        val selected = comp.id == fromId
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { fromId = comp.id },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else financeColors.elevatedCard,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else financeColors.subtleBorder
                            )
                        ) {
                            Text(
                                text = comp.name,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("To (Recipient)", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    companions.forEach { comp ->
                        val selected = comp.id == toId
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { toId = comp.id },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else financeColors.elevatedCard,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else financeColors.subtleBorder
                            )
                        ) {
                            Text(
                                text = comp.name,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showCurrencyPicker = true },
                        modifier = Modifier.height(54.dp),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(currencyCode, style = MoneySmallStyle)
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settlement_amount_input"),
                        shape = MaterialTheme.shapes.small
                    )
                }

                if (!currencyCode.equals(trip.baseCurrency, ignoreCase = true) && baseAmountMinor > 0L) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Applies ${CurrencyCatalog.formatMinor(baseAmountMinor, trip.baseCurrency)} toward ${trip.baseCurrency} balance",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 200) note = it },
                    label = { Text("Method / Note (optional)") },
                    placeholder = { Text("Wise, Venmo, Cash…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                )

                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(fromId, toId, currencyCode, amountMinor, rateToBase, baseAmountMinor, note)
                        },
                        enabled = fromId != toId && amountMinor > 0L && baseAmountMinor > 0L && !isBusy,
                        modifier = Modifier.testTag("confirm_settlement_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Record")
                        }
                    }
                }
            }
        }
    }

    if (showCurrencyPicker) {
        CurrencyPickerDialog(
            selectedCode = currencyCode,
            title = "Payment Currency",
            onSelect = { info -> currencyCode = info.code },
            onDismiss = { showCurrencyPicker = false }
        )
    }
}
