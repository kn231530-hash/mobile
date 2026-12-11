package com.example.domain

import com.example.data.Companion
import com.example.data.Expense
import com.example.data.ExpenseCategory
import com.example.data.ExpenseItem
import com.example.data.Settlement
import kotlin.math.abs
import kotlin.math.roundToLong

data class CompanionBalance(
    val companion: Companion,
    val totalPaidBaseMinor: Long,
    val totalShareBaseMinor: Long,
    val settlementsSentBaseMinor: Long,
    val settlementsReceivedBaseMinor: Long,
    val netBalanceBaseMinor: Long
)

data class SettleTransfer(
    val fromCompanionId: String,
    val toCompanionId: String,
    val amountBaseMinor: Long
)

data class CategorySpend(
    val category: ExpenseCategory,
    val totalBaseMinor: Long
)

data class CurrencyTotal(
    val currencyCode: String,
    val totalOriginalMinor: Long,
    val totalBaseMinor: Long
)

data class TripSettleSummary(
    val totalSpendBaseMinor: Long,
    val balances: List<CompanionBalance>,
    val suggestedTransfers: List<SettleTransfer>,
    val categoryBreakdown: List<CategorySpend>,
    val currencyTotals: List<CurrencyTotal>
)

object SplitCalculator {

    /**
     * Splits [totalMinor] evenly across [participantIds], distributing remainder units
     * deterministically one by one to the earliest IDs so the sum always equals [totalMinor].
     */
    fun computeEqualAllocations(
        totalMinor: Long,
        participantIds: List<String>
    ): Map<String, Long> {
        val unique = participantIds.distinct().filter { it.isNotBlank() }
        if (unique.isEmpty() || totalMinor <= 0L) return emptyMap()
        val count = unique.size.toLong()
        val base = totalMinor / count
        val remainder = (totalMinor % count).toInt()
        return unique.mapIndexed { index, id ->
            val extra = if (index < remainder) 1L else 0L
            id to (base + extra)
        }.toMap()
    }

    /**
     * Splits [totalMinor] proportionally by [weightsById] (used for both Shares and Percentages)
     * using Hamilton's largest-remainder method so allocations sum strictly to [totalMinor].
     */
    fun computeWeightedAllocations(
        totalMinor: Long,
        weightsById: Map<String, Double>
    ): Map<String, Long> {
        if (totalMinor <= 0L) return emptyMap()
        val positiveEntries = weightsById.entries
            .filter { it.key.isNotBlank() && it.value > 0.0 }
        val totalWeight = positiveEntries.sumOf { it.value }
        if (positiveEntries.isEmpty() || totalWeight <= 0.0) return emptyMap()

        data class FractionPart(val id: String, val floorVal: Long, val remainder: Double)

        val parts = positiveEntries.map { (id, weight) ->
            val exact = (totalMinor.toDouble() * weight) / totalWeight
            val floored = exact.toLong()
            FractionPart(id = id, floorVal = floored, remainder = exact - floored)
        }

        val allocatedSum = parts.sumOf { it.floorVal }
        var remaining = (totalMinor - allocatedSum).toInt()

        val sortedForRemainder = parts.sortedWith(
            compareByDescending<FractionPart> { it.remainder }.thenBy { it.id }
        )

        val result = parts.associate { it.id to it.floorVal }.toMutableMap()
        var idx = 0
        while (remaining > 0 && idx < sortedForRemainder.size) {
            val targetId = sortedForRemainder[idx].id
            result[targetId] = (result[targetId] ?: 0L) + 1L
            remaining--
            idx++
        }
        return result.filterValues { it > 0L }
    }

    /**
     * Computes exact per-companion allocations by summing equal splits of each [ExpenseItem].
     */
    fun computeItemizedAllocations(items: List<ExpenseItem>): Map<String, Long> {
        val totals = linkedMapOf<String, Long>()
        for (item in items) {
            if (item.amountMinor <= 0L) continue
            val itemAlloc = computeEqualAllocations(item.amountMinor, item.assignedCompanionIds)
            for ((companionId, share) in itemAlloc) {
                totals[companionId] = (totals[companionId] ?: 0L) + share
            }
        }
        return totals.filterValues { it > 0L }
    }

    /**
     * Validates that exact allocations are non-negative, have at least one positive share,
     * and sum strictly to [totalMinor].
     */
    fun validateExactAllocations(
        totalMinor: Long,
        exactById: Map<String, Long>
    ): Boolean {
        if (totalMinor <= 0L) return false
        if (exactById.values.any { it < 0L }) return false
        val positive = exactById.filterValues { it > 0L }
        return positive.isNotEmpty() && positive.values.sum() == totalMinor
    }

    /**
     * Aggregates all trip expenses and settlements into exact base-currency balances,
     * category totals, currency totals, and a greedy minimum-transfer settle-up plan.
     */
    fun computeSettleUpSummary(
        companions: List<Companion>,
        expenses: List<Expense>,
        settlements: List<Settlement>
    ): TripSettleSummary {
        val paidMap = companions.associate { it.id to 0L }.toMutableMap()
        val shareMap = companions.associate { it.id to 0L }.toMutableMap()
        val sentMap = companions.associate { it.id to 0L }.toMutableMap()
        val receivedMap = companions.associate { it.id to 0L }.toMutableMap()

        val categoryTotals = linkedMapOf<ExpenseCategory, Long>()
        val currencyTotalsMap = linkedMapOf<String, Pair<Long, Long>>() // code -> (orig, base)

        var totalSpendBase = 0L

        for (expense in expenses) {
            totalSpendBase += expense.baseAmountMinor

            // Paid credit
            paidMap[expense.paidByCompanionId] =
                (paidMap[expense.paidByCompanionId] ?: 0L) + expense.baseAmountMinor

            // Distribute expense.baseAmountMinor proportionally across expense.allocationsMinor
            // so total shares == expense.baseAmountMinor with zero rounding drift.
            val baseAllocations = computeWeightedAllocations(
                totalMinor = expense.baseAmountMinor,
                weightsById = expense.allocationsMinor.mapValues { it.value.toDouble() }
            )
            for ((companionId, baseShare) in baseAllocations) {
                shareMap[companionId] = (shareMap[companionId] ?: 0L) + baseShare
            }

            val category = expense.categoryEnum()
            categoryTotals[category] = (categoryTotals[category] ?: 0L) + expense.baseAmountMinor

            val prevCurr = currencyTotalsMap[expense.currencyCode] ?: (0L to 0L)
            currencyTotalsMap[expense.currencyCode] =
                (prevCurr.first + expense.amountMinor) to (prevCurr.second + expense.baseAmountMinor)
        }

        for (settlement in settlements) {
            sentMap[settlement.fromCompanionId] =
                (sentMap[settlement.fromCompanionId] ?: 0L) + settlement.baseAmountMinor
            receivedMap[settlement.toCompanionId] =
                (receivedMap[settlement.toCompanionId] ?: 0L) + settlement.baseAmountMinor
        }

        // Also include any companionId referenced in expenses/settlements even if removed, safely
        val knownIds = companions.map { it.id }.toSet()
        val extraCompanions = (paidMap.keys + shareMap.keys + sentMap.keys + receivedMap.keys)
            .filter { it !in knownIds && it.isNotBlank() }
            .map { orphanId -> Companion(id = orphanId, name = "Former Member") }

        val allCompanions = companions + extraCompanions

        val balances = allCompanions.map { companion ->
            val paid = paidMap[companion.id] ?: 0L
            val share = shareMap[companion.id] ?: 0L
            val sent = sentMap[companion.id] ?: 0L
            val received = receivedMap[companion.id] ?: 0L
            // Positive = is owed money; Negative = owes money
            val net = (paid - share) + (sent - received)
            CompanionBalance(
                companion = companion,
                totalPaidBaseMinor = paid,
                totalShareBaseMinor = share,
                settlementsSentBaseMinor = sent,
                settlementsReceivedBaseMinor = received,
                netBalanceBaseMinor = net
            )
        }.sortedByDescending { it.netBalanceBaseMinor }

        val transfers = simplifyDebts(balances)

        val categoryBreakdown = categoryTotals.entries
            .map { CategorySpend(it.key, it.value) }
            .sortedByDescending { it.totalBaseMinor }

        val currencyTotals = currencyTotalsMap.entries
            .map { CurrencyTotal(it.key, it.value.first, it.value.second) }
            .sortedByDescending { it.totalBaseMinor }

        return TripSettleSummary(
            totalSpendBaseMinor = totalSpendBase,
            balances = balances,
            suggestedTransfers = transfers,
            categoryBreakdown = categoryBreakdown,
            currencyTotals = currencyTotals
        )
    }

    /**
     * Greedy minimum-cash-flow matching between net debtors and net creditors.
     */
    fun simplifyDebts(balances: List<CompanionBalance>): List<SettleTransfer> {
        data class MutableNode(val id: String, var amount: Long)

        val debtors = balances
            .filter { it.netBalanceBaseMinor < 0L }
            .map { MutableNode(it.companion.id, abs(it.netBalanceBaseMinor)) }
            .sortedByDescending { it.amount }
            .toMutableList()

        val creditors = balances
            .filter { it.netBalanceBaseMinor > 0L }
            .map { MutableNode(it.companion.id, it.netBalanceBaseMinor) }
            .sortedByDescending { it.amount }
            .toMutableList()

        val transfers = mutableListOf<SettleTransfer>()
        var dIdx = 0
        var cIdx = 0

        while (dIdx < debtors.size && cIdx < creditors.size) {
            val debtor = debtors[dIdx]
            val creditor = creditors[cIdx]
            val transferAmount = minOf(debtor.amount, creditor.amount)

            if (transferAmount > 0L) {
                transfers += SettleTransfer(
                    fromCompanionId = debtor.id,
                    toCompanionId = creditor.id,
                    amountBaseMinor = transferAmount
                )
            }

            debtor.amount -= transferAmount
            creditor.amount -= transferAmount

            if (debtor.amount == 0L) dIdx++
            if (creditor.amount == 0L) cIdx++
        }

        return transfers
    }
}
