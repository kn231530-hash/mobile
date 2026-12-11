package com.example

import com.example.data.Companion
import com.example.data.Expense
import com.example.data.ExpenseCategory
import com.example.data.ExpenseItem
import com.example.data.Settlement
import com.example.data.SplitMode
import com.example.domain.CurrencyCatalog
import com.example.domain.SplitCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitCalculatorTest {

    @Test
    fun equalSplit_distributesRemainderExactly() {
        val alloc = SplitCalculator.computeEqualAllocations(1000L, listOf("a", "b", "c"))
        assertEquals(mapOf("a" to 334L, "b" to 333L, "c" to 333L), alloc)
        assertEquals(1000L, alloc.values.sum())
    }

    @Test
    fun weightedSplit_sharesAndPercentsPreserveExactTotal() {
        val shares = SplitCalculator.computeWeightedAllocations(
            totalMinor = 10000L,
            weightsById = mapOf("alice" to 2.0, "bob" to 1.0, "carol" to 1.5)
        )
        assertEquals(10000L, shares.values.sum())
        assertTrue(shares["alice"]!! > shares["carol"]!!)
        assertTrue(shares["carol"]!! > shares["bob"]!!)
    }

    @Test
    fun itemizedSplit_assignsDifferentItemsToDifferentSubsets() {
        val items = listOf(
            ExpenseItem(label = "Ramen", amountMinor = 2400L, assignedCompanionIds = listOf("alice", "bob")),
            ExpenseItem(label = "Sake", amountMinor = 1500L, assignedCompanionIds = listOf("bob")),
            ExpenseItem(label = "Matcha", amountMinor = 600L, assignedCompanionIds = listOf("alice", "bob", "carol"))
        )
        val alloc = SplitCalculator.computeItemizedAllocations(items)
        // Alice: 1200 + 200 = 1400; Bob: 1200 + 1500 + 200 = 2900; Carol: 200
        assertEquals(1400L, alloc["alice"])
        assertEquals(2900L, alloc["bob"])
        assertEquals(200L, alloc["carol"])
        assertEquals(4500L, alloc.values.sum())
    }

    @Test
    fun multiCurrencyConversion_handlesZeroDecimalJpyToUsd() {
        val usdMinor = CurrencyCatalog.convertMinorToBaseMinor(
            amountMinor = 6000L,
            fromCode = "JPY",
            toCode = "USD",
            rateToBase = 0.0067
        )
        assertEquals(4020L, usdMinor)
        assertEquals("¥6,000", CurrencyCatalog.formatMinor(6000L, "JPY"))
        assertEquals("$40.20", CurrencyCatalog.formatMinor(4020L, "USD"))
    }

    @Test
    fun settleUpSummary_simplifiesDebtsAndAppliesSettlementsToZero() {
        val companions = listOf(
            Companion(id = "alice", name = "Alice"),
            Companion(id = "bob", name = "Bob"),
            Companion(id = "carol", name = "Carol")
        )
        // Expense 1: Alice pays $90.00 USD equally (30 each -> Alice +60, Bob -30, Carol -30)
        // Expense 2: Bob pays ¥6,000 JPY ($40.20 USD) for Bob & Carol (20.10 each -> Bob +20.10, Carol -20.10)
        // Combined net: Alice +60.00 (+6000), Bob -9.90 (-990), Carol -50.10 (-5010)
        val expenses = listOf(
            Expense(
                id = "e1",
                title = "Hotel",
                category = ExpenseCategory.LODGING.name,
                currencyCode = "USD",
                amountMinor = 9000L,
                exchangeRateToBase = 1.0,
                baseAmountMinor = 9000L,
                paidByCompanionId = "alice",
                splitMode = SplitMode.EQUAL.name,
                allocationsMinor = mapOf("alice" to 3000L, "bob" to 3000L, "carol" to 3000L)
            ),
            Expense(
                id = "e2",
                title = "Izakaya",
                category = ExpenseCategory.FOOD.name,
                currencyCode = "JPY",
                amountMinor = 6000L,
                exchangeRateToBase = 0.0067,
                baseAmountMinor = 4020L,
                paidByCompanionId = "bob",
                splitMode = SplitMode.EXACT.name,
                allocationsMinor = mapOf("bob" to 2010L, "carol" to 2010L)
            )
        )

        val summaryBefore = SplitCalculator.computeSettleUpSummary(companions, expenses, emptyList())
        assertEquals(13020L, summaryBefore.totalSpendBaseMinor)
        assertEquals(0L, summaryBefore.balances.sumOf { it.netBalanceBaseMinor })
        assertEquals(2, summaryBefore.suggestedTransfers.size)
        assertEquals(6000L, summaryBefore.suggestedTransfers.sumOf { it.amountBaseMinor })

        // Record both suggested transfers as settlements
        val settlements = summaryBefore.suggestedTransfers.mapIndexed { idx, t ->
            Settlement(
                id = "s$idx",
                fromCompanionId = t.fromCompanionId,
                toCompanionId = t.toCompanionId,
                currencyCode = "USD",
                amountMinor = t.amountBaseMinor,
                exchangeRateToBase = 1.0,
                baseAmountMinor = t.amountBaseMinor
            )
        }
        val summaryAfter = SplitCalculator.computeSettleUpSummary(companions, expenses, settlements)
        assertTrue(summaryAfter.suggestedTransfers.isEmpty())
        assertTrue(summaryAfter.balances.all { it.netBalanceBaseMinor == 0L })
    }
}
