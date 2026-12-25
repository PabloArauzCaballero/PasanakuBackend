package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-11 · la orden guarda cuando se puso en camino al banco, con el rol real de la base. */
class CU11HoraDeEnvioTest extends BaseConRolReal {

    private UUID orden;

    @BeforeEach
    void pedido() throws Exception {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        var r = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        orden = UUID.fromString(r.json().path("ordenRetiroId").asText());
    }

    private OffsetDateTime enviada() {
        return dslFixtura
                .fetchOne("SELECT enviada_en FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, OffsetDateTime.class);
    }

    private void mandar() {
        dslFixtura.transaction(t -> assertThat(EnCaminoAlBanco.dejar(t.dsl(), orden)).isTrue());
    }

    @Test
    @DisplayName("cuadre · sin mandar no tiene hora; al mandarla queda la de ese momento, y reenviarla no la cambia")
    void unaVez() {
        assertThat(enviada()).isNull();
        mandar();
        var primera = enviada();
        assertThat(primera).isCloseTo(OffsetDateTime.now(), org.assertj.core.api.Assertions.within(1, ChronoUnit.MINUTES));
        mandar();
        assertThat(enviada()).isEqualTo(primera);
    }

    @Test
    @DisplayName("limite · una que se mando antes de guardar la hora sigue sin ella al reenviarla: no se inventa")
    void deAntes() {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_retiro SET estado = 'EN_PROCESO', enviada_en = NULL WHERE id = ?", orden);
        mandar();
        assertThat(enviada()).isNull();
    }
}
