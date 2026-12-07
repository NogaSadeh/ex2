package control;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Opens connections to the Microsoft Access database and runs transactions.
 */
final class Database {
    /** Utility class: no instances. */
    private Database() {}

    /**
     * Opens a new connection to the database file in {@link Consts#DB_FILE_PATH}.
     *
     * @return an open connection; the caller must close it
     * @throws SQLException if the database file does not exist, the UCanAccess driver is missing,
     *                      or the connection fails
     */
    static Connection open() throws SQLException {
        if (!Files.isRegularFile(Path.of(Consts.DB_FILE_PATH))) {
            throw new SQLException("Database file not found: " + Consts.DB_FILE_PATH);
        }
        try {
            Class.forName("net.ucanaccess.jdbc.UcanaccessDriver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("Add UCanAccess and its dependencies to the Java classpath.", e);
        }
        return DriverManager.getConnection(Consts.CONN_STR);
    }

    /**
     * Runs an action in one database transaction.
     * If the action succeeds, the changes are committed. If it fails, all changes are rolled back.
     *
     * @param action the database work to run
     * @param <T>    type of the result
     * @return the result of the action
     * @throws IllegalStateException    if a database error occurs
     * @throws IllegalArgumentException if the action rejects the data (the changes are rolled back)
     */
    static <T> T transaction(Transaction<T> action) {
        try (Connection conn = open()) {
            conn.setAutoCommit(false);
            try {
                T result = action.run(conn);
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                try { conn.rollback(); } catch (SQLException rollback) { e.addSuppressed(rollback); }
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Database change failed. Reload the data before trying again. " + e.getMessage(), e);
        }
    }

    /**
     * Gets the next free key of a table: the highest existing key plus 1.
     *
     * @param conn   open connection
     * @param table  table name
     * @param column key column name
     * @return the next key
     * @throws SQLException if the query fails
     */
    static int nextId(Connection conn, String table, String column) throws SQLException {
        try (java.sql.Statement stmt = conn.createStatement();
             java.sql.ResultSet rs = stmt.executeQuery("SELECT MAX(" + column + ") FROM " + table)) {
            rs.next();
            return Math.addExact(rs.getInt(1), 1);
        }
    }

    /**
     * Converts a database time stamp to a local date and time.
     *
     * @param value the time stamp, or {@code null}
     * @return the date and time, or {@code null}
     */
    static java.time.LocalDateTime time(java.sql.Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    /**
     * Database work that runs inside {@link #transaction(Transaction)}.
     *
     * @param <T> type of the result
     */
    interface Transaction<T> {
        /**
         * Runs the work on the given connection.
         *
         * @param conn connection with auto-commit off
         * @return the result of the work
         * @throws SQLException if a database error occurs
         */
        T run(Connection conn) throws SQLException;
    }
}
