package com.phi.nance.domain.usecase

import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.repository.BudgetRepository
import com.phi.nance.domain.repository.DuplicateBudgetException
import kotlinx.coroutines.CancellationException

class AddBudgetUseCase(private val repository: BudgetRepository) {

    suspend operator fun invoke(budget: Budget): BudgetResult {
        BudgetRules.check(budget)?.let { return BudgetResult.Rejected(it) }

        return try {
            val id = repository.addBudget(budget.copy(id = 0))
            BudgetResult.Saved(budget.copy(id = id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: DuplicateBudgetException) {
            BudgetResult.Rejected(BudgetError.Duplicate)
        } catch (e: Exception) {
            BudgetResult.Rejected(BudgetError.SaveFailed)
        }
    }
}
