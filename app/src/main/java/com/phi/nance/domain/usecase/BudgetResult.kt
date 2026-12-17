package com.phi.nance.domain.usecase

import com.phi.nance.domain.model.AmountInput
import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.model.Money

sealed interface BudgetResult {
    data class Saved(val budget: Budget) : BudgetResult
    data class Rejected(val error: BudgetError) : BudgetResult
}

sealed class BudgetError(val message: String) {
    data object InvalidAmount : BudgetError("A budget must be more than zero and at most ${AmountInput.MAX_TOTAL.toPlainString()}")
    data object InvalidMonth  : BudgetError("Month must be between 1 and 12")
    data object InvalidYear   : BudgetError("Year must be between ${BudgetRules.YEARS.first} and ${BudgetRules.YEARS.last}")
    data object Duplicate     : BudgetError("This month already has that budget")
    data object NotFound      : BudgetError("That budget doesn't exist anymore")
    data object SaveFailed    : BudgetError("Couldn't save the budget, please try again")
}

internal object BudgetRules {
    /** Same ceiling as other spending limits typed into the app, see [AmountInput.MAX_TOTAL]. */
    val MAX_AMOUNT: Money = Money.of(AmountInput.MAX_TOTAL)

    /** A sanity range, so a typo like 20026 can't create a budget nobody will ever see. */
    val YEARS = 2000..2100

    fun check(budget: Budget): BudgetError? = when {
        budget.amount <= Money.ZERO || budget.amount > MAX_AMOUNT -> BudgetError.InvalidAmount
        budget.month !in 1..12                                    -> BudgetError.InvalidMonth
        budget.year !in YEARS                                     -> BudgetError.InvalidYear
        else                                                      -> null
    }
}
