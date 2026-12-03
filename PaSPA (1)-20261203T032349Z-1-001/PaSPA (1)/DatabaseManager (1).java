import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Central place that knows how to talk to the XAMPP MySQL server.
 * Every other class asks DatabaseManager.getConnection() instead of
 * opening files with FileReader/FileWriter.
 *
 * Defaults below match a stock XAMPP install:
 *   - MySQL running on localhost, port 3306
 *   - default user "root" with an empty password
 * Change DB_NAME / DB_USER / DB_PASSWORD if yours differ.
 */
public final class DatabaseManager {

    private static final String DB_HOST = "localhost";
    private static final String DB_PORT = "3306";
    private static final String DB_NAME = "paspa_db";
    private static final String DB_USER = "root";
    private static final String DB_PASSWORD = ""; // XAMPP's MySQL has no password by default

    private static final String URL =
        "jdbc:mysql://" + DB_HOST + ":" + DB_PORT + "/" + DB_NAME
            + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

    private DatabaseManager() {
        // no instances
    }

    /**
     * Opens a new connection. Caller is responsible for closing it
     * (use try-with-resources, as in every example below).
     */
    public static Connection getConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException(
                "MySQL JDBC driver not found on the classpath. "
                    + "Add mysql-connector-j-*.jar to your project (see MIGRATION_GUIDE.md).",
                e
            );
        }
        return DriverManager.getConnection(URL, DB_USER, DB_PASSWORD);
    }
}
