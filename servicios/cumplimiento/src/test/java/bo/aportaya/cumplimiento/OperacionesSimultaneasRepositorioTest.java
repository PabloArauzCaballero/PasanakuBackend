package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.RecibirOperacionUif.Resultado;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Varias operaciones de la misma persona a la vez, contra la base real con {@code svc_cumplimiento}. */
class OperacionesSimultaneasRepositorioTest extends EscenarioDeUmbrales {

    @Test
    @DisplayName("concurrencia: dos operaciones simultaneas que juntas alcanzan el umbral dejan un registro")
    void simultaneas() throws Exception {
        for (int vuelta = 0; vuelta < 8; vuelta++) {
            usuario = fixtura.usuario();
            cuenta = uif.cuentaBilletera(usuario, "USD");
            UUID a = confirmar("RECARGA", "600.00", 0);
            UUID b = confirmar("RECARGA", "600.00", 0);
            var barrera = new CyclicBarrier(2);
            try (var hilos = Executors.newFixedThreadPool(2)) {
                var tareas = List.of(a, b).stream()
                        .map(id -> hilos.submit(() -> {
                            barrera.await();
                            return avisar(id);
                        }))
                        .toList();
                for (var tarea : tareas) {
                    // Quien llega segundo puede encontrar la suya ya medida: la otra completo la ventana de la persona.
                    assertThat(tarea.get()).isIn(Resultado.EVALUADA, Resultado.YA_ESTABA);
                }
            }
            assertThat(registradas("PCC-01")).hasSize(1);
        }
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName(
            "ocho a la vez de tipos mezclados: los registros exactos en todas las vueltas, ninguna se pierde ni se repite")
    void ochoMezcladas() throws Exception {
        var tipos = List.of("RECARGA", "RETIRO", "TRANSFERENCIA_P2P", "APORTE_A_GRUPO");
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (int vuelta = 0; vuelta < 30; vuelta++) {
                usuario = fixtura.usuario();
                cuenta = uif.cuentaBilletera(usuario, "USD");
                List<UUID> operaciones = new java.util.ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    operaciones.add(confirmar(tipos.get(i % 4), "500.00", 0));
                }
                var barrera = new CyclicBarrier(8);
                var tareas = operaciones.stream()
                        .map(id -> hilos.submit(() -> {
                            barrera.await();
                            return avisar(id);
                        }))
                        .toList();
                for (var tarea : tareas) {
                    assertThat(tarea.get()).isIn(Resultado.EVALUADA, Resultado.YA_ESTABA);
                }
                // 4 entre cargas y retiros, que suman juntos, y 4 transferencias: dos registros de cada formulario.
                assertThat(registradas("PCC-01")).as("vuelta %d", vuelta).hasSize(2);
                assertThat(registradas("ROG-03")).as("vuelta %d", vuelta).hasSize(2);
            }
        }
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName(
            "el mismo dia: lo que sigue a un registro cuenta para el siguiente, y una con fecha de ayer tambien se mide")
    void siguienteElMismoDia() {
        avisar(confirmar("RECARGA", "1000.00", 1));
        avisar(confirmar("RECARGA", "5000.00", 1));
        assertThat(registradas("PCC-01")).hasSize(2);
        avisar(confirmar("RECARGA", "400.00", 1));
        assertThat(registradas("PCC-01")).hasSize(2);
        avisar(confirmar("RECARGA", "5000.00", 0));
        assertThat(registradas("PCC-01")).hasSize(3);
        assertThat(faltantes()).isZero();
    }
}
