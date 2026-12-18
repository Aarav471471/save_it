package com.phi.nance.domain.model

/**
 * A spending limit for one calendar month.
 *
 * [category] null is the overall budget for the month; otherwise the budget covers only
 * that category. A month can have one overall budget and one budget per category.
 */
data class Budget(
    val id: Long = 0,
    val amount: Money,
    val year: Int,
    /** 1 = January … 12 = December (not 0-based like [java.util.Calendar.MONTH]). */
    val month: Int,
    val category: Category? = null
)
