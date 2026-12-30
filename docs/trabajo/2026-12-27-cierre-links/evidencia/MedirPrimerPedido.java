import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** E10 H5 · cuanto paga el primer pedido tras el reposo: con la conexion ya abierta (minimum-idle 1) o por abrir (0). */
public class MedirPrimerPedido {
    static HikariDataSource pool(int minimo) {
        var c = new HikariConfig();
        c.setJdbcUrl("jdbc:postgresql://127.0.0.1:16432/pasanaku");
        c.setUsername("postgres");
        c.setPassword("sintetica");
        c.setMaximumPoolSize(5);
        c.setMinimumIdle(minimo);
        return new HikariDataSource(c);
    }

    static double pedido(HikariDataSource d) throws Exception {
        long t = System.nanoTime();
        try (var con = d.getConnection(); var s = con.createStatement(); var r = s.executeQuery("select 1")) {
            r.next();
        }
        return (System.nanoTime() - t) / 1e6;
    }

    public static void main(String[] args) throws Exception {
        for (int calentar = 0; calentar < 3; calentar++) try (var d = pool(1)) { pedido(d); }
        for (int minimo : new int[] {0, 1}) {
            List<Double> ms = new ArrayList<>();
            for (int i = 0; i < 200; i++) {
                try (var d = pool(minimo)) {
                    if (minimo == 1) {
                        while (d.getHikariPoolMXBean().getIdleConnections() < 1) Thread.sleep(1);
                    } else {
                        d.getHikariPoolMXBean().softEvictConnections();
                        while (d.getHikariPoolMXBean().getTotalConnections() > 0) Thread.sleep(1);
                    }
                    ms.add(pedido(d));
                }
            }
            Collections.sort(ms);
            System.out.printf("minimum-idle=%d  n=%d  p50=%.2f ms  p95=%.2f ms%n", minimo, ms.size(), ms.get(99), ms.get(189));
        }
    }
}
