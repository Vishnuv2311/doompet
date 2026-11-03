package dev.vishnuv.realitycheck.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Holds MIGRATION_1_2 to Room's exported schema, so the two can't drift apart
class MigrationSqlTest {
    // Gradle runs unit tests in app/
    private val schema = File("schemas/dev.vishnuv.realitycheck.data.AppDatabase/2.json").readText()

    private fun createSql(table: String): String {
        val entity = Regex("\"tableName\": \"$table\",\\s*\"createSql\": \"([^\"]*)\"").find(schema)
            ?: error("$table is not in 2.json")
        return entity.groupValues[1].replace("\${TABLE_NAME}", table)
    }

    @Test fun createsBothNewTablesAsRoomExportsThem() {
        assertEquals(2, MIGRATION_1_2_SQL.size)
        assertEquals(listOf(createSql("limit_days"), createSql("watch_days")), MIGRATION_1_2_SQL)
    }

    @Test fun everyStatementIsInTheSchema() {
        val limit = schema.replace("\${TABLE_NAME}", "limit_days")
        val watch = schema.replace("\${TABLE_NAME}", "watch_days")
        for (sql in MIGRATION_1_2_SQL) assertTrue(sql, sql in limit || sql in watch)
    }

    @Test fun leavesTheReelsAlone() {
        for (sql in MIGRATION_1_2_SQL) assertFalse(sql, sql.contains("reel_days"))
    }

    @Test fun isVersionTwo() {
        assertEquals(1, MIGRATION_1_2.startVersion)
        assertEquals(2, MIGRATION_1_2.endVersion)
        assertTrue("2.json is not version 2", schema.contains("\"version\": 2,"))
    }
}
