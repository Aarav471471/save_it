package com.phi.nance.domain.usecase

import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.repository.BudgetRepository
import com.phi.nance.domain.repository.DuplicateBudgetException
import kotlinx.coroutines.CancellationException

/** Changes a saved budget, found by its id. Moving it onto a month or category that already has one is rejected. */
class UpdateBudgetUseCase(private val repository: BudgetRepository) {

    suspend operator fun invoke(budget: Budget): BudgetResult {
        BudgetRules.check(budget)?.let { return BudgetResult.Rejected(it) }

        return try {
            if (repository.updateBudget(budget)) BudgetResult.Saved(budget)
            else BudgetResult.Rejected(BudgetError.NotFound)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DuplicateBudgetException) {
            BudgetResult.Rejected(BudgetError.Duplicate)
        } catch (e: Exception) {
            BudgetResult.Rejected(BudgetError.SaveFailed)
        }
    }
}
