package com.phi.nance.data.local

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * 4 → 5: adds the `budgets` table and its unique index. Existing tables are not touched.
 * The SQL is the same as Room generates in `schemas/.../5.json`, so Room's schema check passes.
 *
 * Written against [SQLiteConnection] (Room's current migration API), which covers both the
 * app's database and the driver-based MigrationTestHelper used in the tests.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `budgets` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`amountMinor` INTEGER NOT NULL, " +
                "`year` INTEGER NOT NULL, " +
                "`month` INTEGER NOT NULL, " +
                "`category` TEXT NOT NULL)"
        )
        connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_year_month_category` " +
                "ON `budgets` (`year`, `month`, `category`)"
        )
    }
}

/** Every migration, in order. Used by the app's database builder and by the migration tests. */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_4_5)
