package com.example.data

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CategoryTheme(val label: String) {
    CITY("City Break"),
    BEACH("Coast & Sun"),
    MOUNTAIN("Alpine"),
    ROADTRIP("Road Trip"),
    FOOD("Food Crawl");

    companion object {
        fun fromRaw(raw: String): CategoryTheme =
            entries.firstOrNull { it.name == raw } ?: CITY
    }
}

enum class CompanionColor(val colorValue: Long, val label: String) {
    TEAL(0xFF0F766E, "Teal"),
    TERRACOTTA(0xFFC2410C, "Terracotta"),
    AMBER(0xFFD97706, "Amber"),
    INDIGO(0xFF4338CA, "Indigo"),
    PLUM(0xFF9333EA, "Plum"),
    SAGE(0xFF15803D, "Sage"),
    CORAL(0xFFBE123C, "Coral"),
    SLATE(0xFF334155, "Slate");

    val composeColor: Color get() = Color(colorValue)

    companion object {
        fun fromRaw(raw: String): CompanionColor =
            entries.firstOrNull { it.name == raw } ?: TEAL
    }
}

enum class ExpenseCategory(val label: String) {
    FOOD("Food & Drink"),
    LODGING("Lodging"),
    TRANSIT("Transit"),
    ACTIVITY("Activities"),
    SHOPPING("Shopping"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): ExpenseCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class SplitMode(val label: String, val shortLabel: String) {
    EQUAL("Split Equally", "Equal"),
    EXACT("Exact Amounts", "Exact"),
    SHARES("By Shares", "Shares"),
    PERCENT("By Percent", "Percent"),
    ITEMIZED("Itemized Receipt", "Items");

    companion object {
        fun fromRaw(raw: String): SplitMode =
            entries.firstOrNull { it.name == raw } ?: EQUAL
    }
}

@Keep
@IgnoreExtraProperties
data class Trip(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val destination: String = "",
    val baseCurrency: String = "USD",
    val categoryTheme: String = CategoryTheme.CITY.name,
    val customRates: Map<String, Double> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun themeEnum(): CategoryTheme = CategoryTheme.fromRaw(categoryTheme)
}

@Keep
@IgnoreExtraProperties
data class Companion(
    @DocumentId val id: String = "",
    val tripId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val colorToken: String = CompanionColor.TEAL.name,
    val linkedUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun colorEnum(): CompanionColor = CompanionColor.fromRaw(colorToken)
}

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val tripId: String = "",
    val createdByUid: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = ExpenseCategory.FOOD.name,
    val currencyCode: String = "USD",
    val amountMinor: Long = 0L,
    val exchangeRateToBase: Double = 1.0,
    val baseAmountMinor: Long = 0L,
    val paidByCompanionId: String = "",
    val splitMode: String = SplitMode.EQUAL.name,
    val allocationsMinor: Map<String, Long> = emptyMap(),
    val splitWeights: Map<String, Double> = emptyMap(),
    val notes: String = "",
    val expenseDateMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): ExpenseCategory = ExpenseCategory.fromRaw(category)
    fun splitModeEnum(): SplitMode = SplitMode.fromRaw(splitMode)
}

@Keep
@IgnoreExtraProperties
data class ExpenseItem(
    @DocumentId val id: String = "",
    val expenseId: String = "",
    val tripId: String = "",
    val memberUids: List<String> = emptyList(),
    val label: String = "",
    val amountMinor: Long = 0L,
    val assignedCompanionIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Settlement(
    @DocumentId val id: String = "",
    val tripId: String = "",
    val createdByUid: String = "",
    val memberUids: List<String> = emptyList(),
    val fromCompanionId: String = "",
    val toCompanionId: String = "",
    val currencyCode: String = "USD",
    val amountMinor: Long = 0L,
    val exchangeRateToBase: Double = 1.0,
    val baseAmountMinor: Long = 0L,
    val note: String = "",
    val settledAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Suppress("UNCHECKED_CAST")
internal fun Map<String, Any?>.filterNonNullValues(): Map<String, Any> =
    filterValues { it != null } as Map<String, Any>

fun buildTripCreatePayload(
    ownerId: String,
    memberUids: List<String>,
    title: String,
    destination: String,
    baseCurrency: String,
    categoryTheme: CategoryTheme,
    customRates: Map<String, Double>
): Map<String, Any> = mapOf(
    "ownerId" to ownerId,
    "memberUids" to memberUids,
    "title" to title.trim().take(80),
    "destination" to destination.trim().take(80).ifEmpty { null },
    "baseCurrency" to baseCurrency.uppercase(),
    "categoryTheme" to categoryTheme.name,
    "customRates" to customRates.takeIf { it.isNotEmpty() },
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
).filterNonNullValues()

fun buildCompanionCreatePayload(
    tripId: String,
    ownerId: String,
    memberUids: List<String>,
    name: String,
    colorToken: CompanionColor,
    linkedUid: String?
): Map<String, Any> = mapOf(
    "tripId" to tripId,
    "ownerId" to ownerId,
    "memberUids" to memberUids,
    "name" to name.trim().take(40),
    "colorToken" to colorToken.name,
    "linkedUid" to linkedUid?.trim()?.takeIf { it.isNotEmpty() },
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
).filterNonNullValues()
