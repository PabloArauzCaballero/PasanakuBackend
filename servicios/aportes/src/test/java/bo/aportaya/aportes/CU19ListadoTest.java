package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU19RechazarReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.ListarReembolsos;
import bo.aportaya.aportes.dominio.ReembolsoPedido;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.RechazoDeReembolsoRepositorio;
import bo.aportaya.aportes.infraestructura.ReembolsosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-19 · lo que ve Contabilidad de los reembolsos, con {@code svc_aportes} y la sesion de quien lee el libro. */
class CU19ListadoTest extends BaseDeAportes {

    private static final String MOTIVO = "El pago estaba bien hecho: no corresponde devolverlo.";

    private final ListarReembolsos listar =
            new ListarReembolsos(new Datos(dsl), new ReembolsosRepositorio(), Reloj.delSistema());

    private final CU19RechazarReembolso rechazo = new CU19RechazarReembolso(
            new Datos(dsl),
            new PagoRepositorio(),
            new ObligacionRepositorio(),
            new RechazoDeReembolsoRepositorio(),
            new AuditoriaRepositorio(),
            Reloj.delSistema(),
            interesCU,
            transaccion.getTransactionManager());

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static ContextoSesion backoffice(UUID quien) {
        return ContextoSesion.de(
                quien, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return acto.get();
        });
    }

    private UUID pide(UUID quien, String canal, String monto) {
        var cien = Dinero.de("100.00", Moneda.BOB);
        var obligacion = fixtura.obligacion(quien, "100.00", 10);
        UUID pago = transaccion
                .execute(t -> cobroCU.acreditar(
                        new EntradaCobro(
                                "cob-" + UUID.randomUUID(),
                                obligacion.id(),
                                cien,
                                Dinero.cero(Moneda.BOB),
                                canal,
                                "ref-" + UUID.randomUUID(),
                                Optional.empty(),
                                true),
                        contextoDe(quien)))
                .pagoId();
        return transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(
                                pago,
                                Dinero.de(monto, Moneda.BOB),
                                "DUPLICADO",
                                UUID.randomUUID().toString()),
                        contextoDe(quien)))
                .reembolsoId();
    }

    private List<ReembolsoPedido> todos(UUID quien, String estado) {
        var filas = new ArrayList<ReembolsoPedido>();
        OffsetDateTime desde = null;
        UUID desdeId = null;
        while (true) {
            var d = desde;
            var i = desdeId;
            var p = comoServicio(() -> listar.listar(estado, d, i, 2, "127.0.0.1", backoffice(quien)));
            filas.addAll(p.items());
            if (!p.hayMas()) {
                return filas;
            }
            desde = p.items().getLast().solicitadoEn();
            desdeId = p.items().getLast().reembolsoId();
        }
    }

    private void confirmaElLibro(UUID reembolso) {
        comoServicio(() -> new CierreDeAportesRepositorio().confirmar(dsl, reembolso, OffsetDateTime.now()));
    }

    private static ReembolsoPedido uno(List<ReembolsoPedido> filas, UUID id) {
        return filas.stream()
                .filter(f -> f.reembolsoId().equals(id))
                .findFirst()
                .orElseThrow();
    }

    private int rastros(UUID quien, UUID afectado) {
        return contar(
                """
                SELECT count(*)::int FROM comun.registro_acceso_datos
                 WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND operacion = 'LECTURA'""",
                quien,
                afectado);
    }

    @Test
    @DisplayName(
            "rls: sale lo pedido, lo hecho y lo rechazado, cada uno con quien lo resolvio, su motivo y sin repetir entre paginas")
    void cadaEstado() {
        UUID duena = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID contadora = fixtura.usuario();
        UUID pedido = pide(duena, "BILLETERA_MOVIL", "10.00");
        UUID hecho = pide(duena, "BILLETERA_MOVIL", "20.00");
        UUID rechazado = pide(duena, "BILLETERA_MOVIL", "30.00");
        transaccion.execute(t -> aprobacionCU.aprobar(hecho, backoffice(otra)));
        comoServicio(() -> {
            rechazo.rechazar(rechazado, MOTIVO, true, backoffice(otra));
            return null;
        });

        var filas = todos(contadora, null);

        assertThat(filas).extracting(ReembolsoPedido::reembolsoId).doesNotHaveDuplicates();
        assertThat(filas).isSortedAccordingTo((a, b) -> b.solicitadoEn().compareTo(a.solicitadoEn()));
        var p = uno(filas, pedido);
        assertThat(p.estado()).isEqualTo("SOLICITADO");
        assertThat(p.resueltoPor()).isEmpty();
        assertThat(p.resueltoEn()).isEmpty();
        assertThat(p.solicitadoPor()).isEqualTo(duena);
        var h = uno(filas, hecho);
        // Aprobado queda en camino: EJECUTADO recien cuando el libro confirma (753c1eb4f).
        assertThat(h.estado()).isEqualTo("APROBADO");
        assertThat(h.resueltoPor()).contains(otra);
        assertThat(h.monto()).isEqualTo(Dinero.de("20.00", Moneda.BOB));
        assertThat(h.motivoRechazo()).isEmpty();
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.pago WHERE id = ? AND obligacion_id = ?",
                        h.pagoId(),
                        h.obligacionId()))
                .isEqualTo(1);
        var r = uno(filas, rechazado);
        assertThat(r.estado()).isEqualTo("RECHAZADO");
        assertThat(r.resueltoPor()).contains(otra);
        assertThat(r.motivoRechazo()).contains(MOTIVO);
        assertThat(todos(contadora, "RECHAZADO"))
                .extracting(ReembolsoPedido::estado)
                .containsOnly("RECHAZADO");
        assertThat(rastros(contadora, duena)).as("queda a quien se miro").isPositive();

        confirmaElLibro(hecho);
        var confirmado = uno(todos(contadora, "EJECUTADO"), hecho);
        assertThat(confirmado.resueltoPor())
                .as("lo confirma el sistema, pero lo resolvio quien aprobo")
                .contains(otra);
    }

    @Test
    @DisplayName("rls: una consulta sin resultados tambien deja rastro, a nombre de quien pregunto")
    void vaciaConRastro() {
        UUID contadora = fixtura.usuario();
        var antesDeTodo = OffsetDateTime.parse("2001-01-01T00:00:00Z");

        var p = comoServicio(
                () -> listar.listar(null, antesDeTodo, UUID.randomUUID(), 25, "127.0.0.1", backoffice(contadora)));

        assertThat(p.items()).isEmpty();
        assertThat(p.hayMas()).isFalse();
        assertThat(rastros(contadora, contadora)).isEqualTo(1);
    }
}
