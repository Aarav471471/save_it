package com.phi.nance.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.model.Category
import com.phi.nance.domain.model.Money

/**
 * One row per budget. The unique index allows a single overall budget and a single budget
 * per category in each month.
 *
 * The overall budget is stored with [category] = [OVERALL] (an empty string), not NULL:
 * SQLite treats every NULL as different in a unique index, so NULL would let two overall
 * budgets into the same month.
 */
@Entity(
    tableName = "budgets",
    indices = [Index(value = ["year", "month", "category"], unique = true)]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The amount in minor units, see [Money]. */
    val amountMinor: Long,
    val year: Int,
    /** 1 to 12. */
    val month: Int,
    /** The same lowercase slug transactions use ("food"), or [OVERALL]. */
    val category: String
) {
    fun toDomain() = Budget(
        id       = id,
        amount   = Money(amountMinor),
        year     = year,
        month    = month,
        category = if (category == OVERALL) null else Category.fromSlug(category)
    )

    companion object {
        const val OVERALL = ""

        fun fromDomain(b: Budget) = BudgetEntity(
            id          = b.id,
            amountMinor = b.amount.minorUnits,
            year        = b.year,
            month       = b.month,
            category    = b.category?.name?.lowercase() ?: OVERALL
        )
    }
}
