package com.phi.nance.domain.model

/**
 * Utilization status for a monthly budget.
 */
enum class BudgetStatus(val label: String) {
    SAFE("Safe"),
    WARNING("Warning"),
    CRITICAL("Critical"),
    LIMIT_REACHED("Limit Reached"),
    EXCEEDED("Exceeded")
}

/**
 * Calculated progress metrics for a single monthly [Budget] (either overall or category-specific).
 * All monetary amounts use minor-unit [Money] arithmetic.
 */
data class BudgetProgress(
    val budget: Budget,
    val totalBudget: Money,
    val totalSpent: Money,
    val remaining: Money,
    val exceeded: Money,
    val utilizationPercent: Double,
    val status: BudgetStatus
) {
    val category: Category? get() = budget.category
    val isOverall: Boolean get() = budget.category == null
}

/**
 * Aggregated monthly budget progress across the overall budget (if configured)
 * and all configured category budgets for a given calendar month.
 */
data class MonthlyBudgetProgress(
    val year: Int,
    val month: Int,
    val overall: BudgetProgress?,
    val categoryProgress: List<BudgetProgress>,
    val totalExpensesThisMonth: Money
) {
    val hasAnyBudget: Boolean get() = overall != null || categoryProgress.isNotEmpty()
}
