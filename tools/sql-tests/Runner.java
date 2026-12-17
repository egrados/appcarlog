import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;

/** Ejecuta archivos SQL en orden contra el Postgres local de pruebas (protocolo simple). */
public class Runner {
    public static void main(String[] args) throws Exception {
        String db = System.getProperty("db", "postgres");
        String url = "jdbc:postgresql://localhost:54329/" + db + "?preferQueryMode=simple";
        try (Connection c = DriverManager.getConnection(url, "postgres", "")) {
            c.setAutoCommit(true);
            for (String f : args) {
                String sql = Files.readString(Path.of(f));
                System.out.println("== " + f);
                try (Statement s = c.createStatement()) {
                    boolean hasResult = s.execute(sql);
                    while (true) {
                        if (hasResult) {
                            try (ResultSet rs = s.getResultSet()) {
                                while (rs.next()) {
                                    if (rs.getMetaData().getColumnCount() == 1 && "resultado".equals(rs.getMetaData().getColumnName(1))) {
                                        System.out.println(rs.getString(1));
                                    }
                                }
                            }
                        } else if (s.getUpdateCount() == -1) {
                            break;
                        }
                        hasResult = s.getMoreResults();
                    }
                    SQLWarning w = s.getWarnings();
                    while (w != null) {
                        System.out.println("AVISO: " + w.getMessage());
                        w = w.getNextWarning();
                    }
                } catch (SQLException e) {
                    System.out.println("ERROR: " + e.getMessage());
                    System.exit(1);
                }
            }
        }
    }
}
