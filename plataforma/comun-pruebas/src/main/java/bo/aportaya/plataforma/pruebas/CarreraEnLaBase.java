package bo.aportaya.plataforma.pruebas;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Dos escrituras a la vez, directo en la base: para una regla que tiene que valer sin la ayuda del servicio. */
public final class CarreraEnLaBase {

    private CarreraEnLaBase() {}

    /**
     * La primera escribe y no confirma; la segunda tiene que quedar esperando un candado consultivo; recién ahí la primera confirma.
     *
     * @return el error de la segunda. Si no esperó, o si entró, falla.
     */
    public static String elSegundoEspera(String primera, String segunda) throws Exception {
        try (Connection a = BaseDePrueba.conexion();
                Connection b = BaseDePrueba.conexion();
                Connection vigia = BaseDePrueba.conexion()) {
            a.setAutoCommit(false);
            escribir(a, primera);
            int proceso = procesoDe(b);
            var error = CompletableFuture.supplyAsync(() -> {
                try {
                    escribir(b, segunda);
                    return "";
                } catch (SQLException e) {
                    return e.getMessage();
                }
            });
            Espera.hasta(
                    Duration.ofSeconds(10),
                    Duration.ofMillis(20),
                    "la segunda espera el candado",
                    () -> espera(vigia, proceso));
            a.commit();
            String motivo = error.get(10, TimeUnit.SECONDS);
            if (motivo.isEmpty()) {
                throw new AssertionError("Entraron las dos");
            }
            return motivo;
        }
    }

    private static void escribir(Connection c, String sql) throws SQLException {
        try (var s = c.createStatement()) {
            s.executeUpdate(sql);
        }
    }

    private static int procesoDe(Connection c) throws SQLException {
        try (var s = c.createStatement();
                var r = s.executeQuery("SELECT pg_backend_pid()")) {
            r.next();
            return r.getInt(1);
        }
    }

    private static boolean espera(Connection c, int proceso) {
        try (var s = c.prepareStatement(
                "SELECT 1 FROM pg_locks WHERE locktype = 'advisory' AND NOT granted AND pid = ?")) {
            s.setInt(1, proceso);
            try (var r = s.executeQuery()) {
                return r.next();
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
