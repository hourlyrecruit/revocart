import org.flywaydb.core.Flyway;

public class FlywayRepairOperations {
    public static void main(String[] args) {
        String url = System.getenv().getOrDefault("JDBC_URL", "jdbc:postgresql://localhost:5433/revocart_operations");
        String user = System.getenv().getOrDefault("POSTGRES_USER", "postgres");
        String password = System.getenv().getOrDefault("POSTGRES_PASSWORD", "postgres");
        String locations = args.length > 0 ? args[0] : "filesystem:services/revocart-operations-service/src/main/resources/db/migration";

        Flyway.configure()
                .dataSource(url, user, password)
                .locations(locations)
                .load()
                .repair();

        System.out.println("Flyway repair completed for " + url);
    }
}
