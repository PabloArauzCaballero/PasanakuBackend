package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.Resultado;
import bo.aportaya.aportes.aplicacion.CU19RechazarReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.RechazoDeReembolsoRepositorio;
import bo.aportaya.aportes.infraestructura.ReembolsosPendientesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/**
 * CU-19 ↔ CU-14 · una persona rechaza un reembolso pedido mientras se reversa la cuota. Las dos toman el candado de la obligacion:
 * cualquiera sea el orden, el reembolso se cierra una sola vez y ninguna de las dos aborta.
 */
class CU19RechazoConReversaTest extends BaseDeReversaDeAporte {

    private final CU19RechazarReembolso rechazo = new CU19RechazarReembolso(
            new Datos(dsl),
            new PagoRepositorio(),
            new ObligacionRepositorio(),
            new RechazoDeReembolsoRepositorio(),
            new AuditoriaRepositorio(),
            Reloj.delSistema(),
            interesCU,
            transaccion.getTransactionManager());

    @RepeatedTest(10)
    @DisplayName("concurrencia · rechazar el reembolso y reversar la cuota a la vez: se cierra una sola vez")
    void aLaVez() throws Exception {
        UUID duena = fixtura.usuario();
        var ob = fixtura.obligacion(duena, "500.00", 10);
        UUID pago = pagar(ob.id(), contextoDe(duena), "500.00").pagoId();
        UUID reembolso = transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(pago, bob("100.00"), "DUPLICADO", "160-" + UUID.randomUUID()),
                        contextoDe(duena)))
                .reembolsoId();
        var delCargo = contextoDe(fixtura.usuario());
        List<Callable<Object>> dos = List.of(
                () -> {
                    try {
                        transaccion.executeWithoutResult(t -> rechazo.rechazar(
                                reembolso, "La cuota se reverso: el reembolso no corresponde.", true, delCargo));
                    } catch (ErrorDeNegocio perdio) {
                        assertThat(perdio.codigo().valor()).isEqualTo("AP-CU19-03");
                    }
                    return null;
                },
                () -> revertir(reverso(ob.id(), "500.00")));
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (var f : hilos.invokeAll(dos)) {
                f.get(); // ninguna de las dos aborta
            }
        }
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.historial_estado_reembolso WHERE reembolso_id = ? AND estado_nuevo = 'RECHAZADO'",
                        reembolso))
                .isEqualTo(1);
        // Si la reversa llego primero y no se aplico, ahora nada la frena.
        if ("ACREDITADO".equals(estadoDelPago(pago))) {
            assertThat(revertir(reverso(ob.id(), "500.00")).resultado()).isEqualTo(Resultado.REVERTIDO);
        }
        assertThat(estadoDelPago(pago)).isEqualTo("REVERSADO");
    }

    @Test
    @DisplayName("compensa · al reversar la cuota, el reembolso pedido se cierra solo y sale de la lista de pendientes")
    void yaNoEspera() {
        UUID duena = fixtura.usuario();
        var ob = fixtura.obligacion(duena, "500.00", 10);
        UUID pago = pagar(ob.id(), contextoDe(duena), "500.00").pagoId();
        UUID reembolso = transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(pago, bob("100.00"), "DUPLICADO", "172-" + UUID.randomUUID()),
                        contextoDe(duena)))
                .reembolsoId();
        assertThat(enLaLista(reembolso)).isTrue();

        assertThat(revertir(reverso(ob.id(), "500.00")).resultado()).isEqualTo(Resultado.REVERTIDO);

        assertThat(enLaLista(reembolso)).isFalse();
    }

    private boolean enLaLista(UUID reembolso) {
        var lista = new ReembolsosPendientes(
                new Datos(dsl), new ReembolsosPendientesRepositorio(), new PagoRepositorio(), CANALES);
        return transaccion.execute(t -> {
            boolean hay = false;
            java.time.OffsetDateTime desde = null;
            UUID desdeId = null;
            while (true) {
                var p = lista.listar(desde, desdeId, 100, ComoElServicio.operador(contextoDe(fixtura.usuario())));
                hay |= p.items().stream()
                        .anyMatch(f -> f.pendiente().reembolsoId().equals(reembolso));
                if (!p.hayMas()) {
                    return hay;
                }
                desde = p.items().getLast().pendiente().solicitadoEn();
                desdeId = p.items().getLast().pendiente().reembolsoId();
            }
        });
    }
}
