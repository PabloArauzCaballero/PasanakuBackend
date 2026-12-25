package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.BancoPagador;
import bo.aportaya.plataforma.pruebas.BancoDeEnsayo;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-11 · la orden guarda cuando se le mando al banco, mirado desde el banco en el momento en que le llega. */
class CU11HoraDeEnvioTest extends BaseDeBilletera {

    private final List<OffsetDateTime> alLlegar = new ArrayList<>();
    private boolean seLePierde;
    private EscenarioDeRetiro e;

    /** Anota la hora que ya estaba escrita al recibir el pedido; si se le pierde, no lo conoce. */
    private final BancoPagador banco = new BancoPagador() {
        private final BancoDeEnsayo adentro = new BancoDeEnsayo(clave -> true);

        @Override
        public void pedir(Salida salida) {
            alLlegar.add(enviada(salida.clave()));
            if (!seLePierde) {
                adentro.pedir(salida);
            }
        }

        @Override
        public Optional<Respuesta> consultar(UUID operacionId) {
            return adentro.consultar(operacionId);
        }
    };

    @BeforeEach
    void preparado() {
        e = EscenarioDeRetiro.con("1000.00");
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static OffsetDateTime enviada(UUID orden) {
        return dslFixtura
                .fetchOne("SELECT enviada_en FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, OffsetDateTime.class);
    }

    private static OffsetDateTime relojDeLaBase() {
        return dslFixtura.fetchOne("SELECT clock_timestamp()").get(0, OffsetDateTime.class);
    }

    @Test
    @DisplayName(
            "cuadre · la hora ya esta guardada cuando el banco recibe el pedido, y si se vuelve a mandar queda la ultima")
    void cadaEnvio() {
        var flujo = FlujosDePrueba.retiros(new BancoContratado(banco));
        UUID orden = e.solicitar("hora-" + UUID.randomUUID(), "400.00", "5.00").ordenRetiroId();
        assertThat(enviada(orden)).as("sin mandar").isNull();

        var antes = relojDeLaBase();
        seLePierde = true;
        flujo.despachar(orden, e.ctx());
        seLePierde = false;
        flujo.despachar(orden, e.ctx());

        assertThat(alLlegar).hasSize(2);
        assertThat(alLlegar.get(0)).isAfterOrEqualTo(antes);
        assertThat(alLlegar.get(1)).isAfter(alLlegar.get(0));
        assertThat(enviada(orden)).isEqualTo(alLlegar.get(1));

        flujo.despachar(orden, e.ctx());
        assertThat(alLlegar)
                .as("el banco ya la conoce: no se manda ni cambia la hora")
                .hasSize(2);
        assertThat(enviada(orden)).isEqualTo(alLlegar.get(1));
    }
}
