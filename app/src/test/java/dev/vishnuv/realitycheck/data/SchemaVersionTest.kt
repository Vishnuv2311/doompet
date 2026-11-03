package dev.vishnuv.realitycheck.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Gradle runs unit tests in app/
class SchemaVersionTest {
    private val schemas = File("schemas/dev.vishnuv.realitycheck.data.AppDatabase")

    // First-release phones are at version 4 with other tables; after 3 comes 5
    @Test fun versionFourIsNeverUsed() = assertFalse(File(schemas, "4.json").exists())

    // Holds MIGRATION_2_3 to Room's exported schema, so the two can't drift apart
    @Test fun migration2To3CreatesAppLimitsAsRoomExportsIt() {
        val schema = File(schemas, "3.json").readText()
        assertTrue("3.json is not version 3", schema.contains("\"version\": 3,"))
        val entity = Regex("\"tableName\": \"app_limits\",\\s*\"createSql\": \"([^\"]*)\"").find(schema)
            ?: error("app_limits is not in 3.json")
        assertEquals(listOf(entity.groupValues[1].replace("\${TABLE_NAME}", "app_limits")), MIGRATION_2_3_SQL)
        assertEquals(2, MIGRATION_2_3.startVersion)
        assertEquals(3, MIGRATION_2_3.endVersion)
    }
}
