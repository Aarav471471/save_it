package com.phi.nance.data.local.entity

import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.model.Category
import com.phi.nance.domain.model.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class BudgetEntityTest {

    @Test
    fun `the overall budget maps to an empty category and back to null`() {
        val overall = Budget(id = 3, amount = Money(500_000), year = 2026, month = 12, category = null)

        val entity = BudgetEntity.fromDomain(overall)

        assertEquals(BudgetEntity(id = 3, amountMinor = 500_000, year = 2026, month = 12, category = ""), entity)
        assertEquals(overall, entity.toDomain())
    }

    @Test
    fun `every category round-trips through the same slug transactions use`() {
        Category.entries.forEach { category ->
            val budget = Budget(amount = Money(100), year = 2026, month = 1, category = category)

            val entity = BudgetEntity.fromDomain(budget)

            assertEquals(category.name.lowercase(), entity.category)
            assertEquals(budget, entity.toDomain())
        }
    }
}
