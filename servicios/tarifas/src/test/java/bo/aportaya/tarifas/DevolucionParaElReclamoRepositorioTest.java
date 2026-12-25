package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.tarifas.aplicacion.CU33DevolverComision.EntradaSolicitud;
import bo.aportaya.tarifas.aplicacion.DevolucionParaElReclamo;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lo que cumplimiento pregunta antes de cerrar un reclamo, contra PostgreSQL real y con {@code svc_tarifas}. */
class DevolucionParaElReclamoRepositorioTest extends EscenarioDeDevolucion {

    private final DevolucionParaElReclamo consulta = new DevolucionParaElReclamo(dsl);

    @Test
    @DisplayName(
            "dice de quién es, por cuánto y su estado, antes y después de autorizada; la que no existe, AP-CU33-05")
    void antesYDespues() {
        var caso = caso(true);
        var pide = contextoDe(fixtura.usuario());
        UUID id = transaccion
                .execute(t -> devolucionCU.solicitar(
                        new EntradaSolicitud(
                                caso.devengoId(),
                                "ERROR_DE_TARIFA",
                                "Se cobro de mas",
                                bob("18.00"),
                                "ABONO_BILLETERA",
                                Optional.empty(),
                                corto()),
                        pide))
                .devolucionId();

        var pedida = transaccion.execute(t -> consulta.ver(id));
        assertThat(pedida.usuarioId()).isEqualTo(caso.usuario());
        assertThat(pedida.reclamoId()).isNull();
        assertThat(pedida.monto()).isEqualTo(bob("18.00"));
        assertThat(pedida.estado()).isEqualTo("SOLICITADA");

        transaccion.execute(t -> devolucionCU.autorizar(id, contextoDe(fixtura.usuario())));
        assertThat(transaccion.execute(t -> consulta.ver(id)).estado()).isEqualTo("EJECUTADA");

        assertThatThrownBy(() -> transaccion.execute(t -> consulta.ver(UUID.randomUUID())))
                .extracting("codigo")
                .hasToString("AP-CU33-05");
    }
}
