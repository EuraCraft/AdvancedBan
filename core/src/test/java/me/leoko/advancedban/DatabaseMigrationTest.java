package me.leoko.advancedban;

import me.leoko.advancedban.manager.PunishmentManager;
import me.leoko.advancedban.manager.DatabaseManager;
import me.leoko.advancedban.utils.SQLQuery;
import java.sql.ResultSet;
import me.leoko.advancedban.utils.Punishment;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseMigrationTest {

    @TempDir
    static File dataFolder;

    @BeforeAll
    static void setupLegacyDatabase() throws Exception {
        Class.forName("org.hsqldb.jdbc.JDBCDriver");
        String url = "jdbc:hsqldb:file:" + dataFolder.getPath() + "/data/storage;hsqldb.lock_file=false";
        long now = System.currentTimeMillis();

        try (Connection connection = DriverManager.getConnection(url, "SA", "");
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE Punishments ("
                    + "id INTEGER IDENTITY PRIMARY KEY,"
                    + "name VARCHAR(16),"
                    + "uuid VARCHAR(35),"
                    + "reason VARCHAR(255),"
                    + "operator VARCHAR(16),"
                    + "punishmentType VARCHAR(16),"
                    + "start BIGINT,"
                    + "end BIGINT,"
                    + "calculation VARCHAR(50))");
            statement.execute("CREATE TABLE PunishmentHistory ("
                    + "id INTEGER IDENTITY PRIMARY KEY,"
                    + "name VARCHAR(16),"
                    + "uuid VARCHAR(35),"
                    + "reason VARCHAR(255),"
                    + "operator VARCHAR(16),"
                    + "punishmentType VARCHAR(16),"
                    + "start BIGINT,"
                    + "end BIGINT,"
                    + "calculation VARCHAR(50))");
            statement.executeUpdate("INSERT INTO Punishments "
                    + "(name, uuid, reason, operator, punishmentType, start, end, calculation) VALUES "
                    + "('Legacy', 'legacy', 'migration', 'JUnit', 'TEMP_MUTE', "
                    + now + ", " + (now + 30 * 60 * 1000L) + ", NULL)");
            statement.execute("SHUTDOWN");
        }

        Universal.get().setup(new TestMethods(dataFolder));
    }

    @Test
    void shouldMigrateExistingTemporaryMuteToPlayTime() {
        Punishment punishment = PunishmentManager.get().getMute("legacy");

        assertNotNull(punishment, "Legacy temporary mute should survive the migration");
        assertTrue(punishment.getRemainingTime() > 29 * 60 * 1000L,
                "Migration should preserve the legacy mute's remaining duration");
    }

    @Test
    void preserveClosureReasonAcrossRetries() throws Exception {
        DatabaseManager db = DatabaseManager.get();
        for (boolean revoked : new boolean[]{true, false}) {
            String uuid = revoked ? "manual" : "automatic";
            Object[] row = {"Test", uuid, "reason", "JUnit", "BAN", 123L, -1L, null, null};
            db.executeStatement(SQLQuery.INSERT_PUNISHMENT_HISTORY, row);
            db.executeStatement(SQLQuery.INSERT_PUNISHMENT, row);
            ResultSet current = db.executeResultStatement(SQLQuery.SELECT_EXACT_PUNISHMENT, uuid, 123L, "BAN");
            assertTrue(current.next());
            int id = current.getInt("id");
            assertTrue(db.closePunishment(id, uuid, 123L, "BAN", revoked));
            assertTrue(db.closePunishment(id, uuid, 123L, "BAN", !revoked));
            ResultSet history = db.executeResultStatement(SQLQuery.SELECT_USER_PUNISHMENTS_HISTORY, uuid);
            assertTrue(history.next());
            assertTrue(history.getInt("resolution") == (revoked ? 1 : 2));
        }
    }

    @Test
    void startupRetainsExpiredBanReason() throws Exception {
        DatabaseManager db = DatabaseManager.get();
        Object[] row = {"Test", "startup", "reason", "JUnit", "TEMP_BAN", 123L, 456L, null, null};
        db.executeStatement(SQLQuery.INSERT_PUNISHMENT_HISTORY, row);
        db.executeStatement(SQLQuery.INSERT_PUNISHMENT, row);
        PunishmentManager.get().setup();
        ResultSet history = db.executeResultStatement(SQLQuery.SELECT_USER_PUNISHMENTS_HISTORY, "startup");
        assertTrue(history.next());
        assertTrue(history.getInt("resolution") == 2);
    }

    @AfterAll
    static void shutdownDatabase() {
        Universal.get().shutdown();
    }
}
