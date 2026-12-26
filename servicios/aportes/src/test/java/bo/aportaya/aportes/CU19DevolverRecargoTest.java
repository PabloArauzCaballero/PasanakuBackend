package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.SalidaSolicitud;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.dominio.RecargoImprocedente;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-19 · el recargo que no correspondia vuelve entre dos personas y despues no se vuelve a cobrar. */
class CU19DevolverRecargoTest extends BaseDeRecargoPorDescargo {

    private final ContextoSesion tesorera = contextoDe(fixtura.usuario());
    private final ContextoSesion otra = contextoDe(fixtura.usuario());

    private UUID pagadoPor(Caso c, String canal) {
        corridaDiaria();
        return transaccion
                .execute(t -> cobroCU.acreditar(
                        new EntradaCobro(
                                "cob-" + UUID.randomUUID(),
                                recargoDe(c),
                                Dinero.de("10.00", Moneda.BOB),
                                Dinero.de("0.00", Moneda.BOB),
                                canal,
                                "ref-" + UUID.randomUUID(),
                                Optional.empty(),
                                true),
                        contextoDe(c.usuario())))
                .pagoId();
    }

    private List<RecargoImprocedente> lista() {
        return transaccion.execute(t -> devolverCU().listar(Optional.empty(), 100, tesorera));
    }

    private SalidaSolicitud pedir(UUID pago, UUID clave, ContextoSesion quien) {
        return transaccion.execute(t -> devolverCU().pedir(pago, clave, quien));
    }

    @Test
    @DisplayName(
            "compensa: una persona lo pide y otra lo aprueba; sale un solo reembolso, el recargo queda ANULADO y fuera de la lista")
    void entreDos() {
        Caso c = vencida();
        UUID pago = pagadoPor(c, "BILLETERA_MOVIL");
        llega(desestimado(c));
        UUID clave = UUID.randomUUID();

        var pedido = pedir(pago, clave, tesorera);

        assertThat(pedir(pago, clave, tesorera).reembolsoId()).as("reintento").isEqualTo(pedido.reembolsoId());
        assertThat(lista())
                .singleElement()
                .satisfies(p -> assertThat(p.pedido().orElseThrow().pedidoPor()).isEqualTo(tesorera.usuarioId()));
        assertThatThrownBy(() -> pedir(pago, UUID.randomUUID(), otra)).isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> transaccion.execute(t -> aprobacionCU.aprobar(pedido.reembolsoId(), tesorera)))
                .as("quien lo pidio no lo aprueba")
                .isInstanceOf(ErrorDeNegocio.class);

        var hecho = transaccion.execute(t -> aprobacionCU.aprobar(pedido.reembolsoId(), otra));

        assertThat(hecho.estadoObligacion()).isEqualTo("ANULADO");
        assertThat(estado(recargoDe(c))).isEqualTo("ANULADO");
        assertThat(lista()).isEmpty();
        assertThat(dslFixtura
                        .fetchOne("SELECT motivo || ' ' || monto FROM aportes.reembolso WHERE pago_id = ?", pago)
                        .get(0))
                .isEqualTo("DESCARGO_ACEPTADO 10.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.reembolso_ejecutado' AND agregado_id = ?",
                        pedido.reembolsoId()))
                .isEqualTo(1);
        corridaDiaria();
        assertThat(recargos(c)).isEqualTo(1);
        assertThat(retomar()).as("ya se le aviso").isZero();
    }

    @Test
    @DisplayName("rechaza pedir la devolucion de un pago que no es de un recargo improcedente (AP-CU25-18)")
    void otroPago() {
        Caso c = vencida();
        UUID pago = pagadoPor(c, "BILLETERA_MOVIL");

        for (UUID cual : List.of(pago, UUID.randomUUID())) {
            assertThatThrownBy(() -> pedir(cual, UUID.randomUUID(), tesorera))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("no es de un recargo que haya que devolver");
        }
        assertThat(contar("SELECT count(*)::int FROM aportes.reembolso")).isZero();
    }

    @Test
    @DisplayName("rechaza pedir por aca lo que no se pago con saldo, y lo deja a la vista en la lista")
    void otroCanal() {
        Caso c = vencida();
        UUID pago = pagadoPor(c, "QR_INTEROPERABLE");
        llega(desestimado(c));

        assertThat(lista())
                .singleElement()
                .satisfies(p -> assertThat(devolverCU().sePuedePedir(p)).isFalse());
        assertThatThrownBy(() -> pedir(pago, UUID.randomUUID(), tesorera)).isInstanceOf(ErrorDeNegocio.class);
        assertThat(lista()).hasSize(1);
    }
}
