package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-139 (condicion 181) · publicidad pregunta si quedo saldo apartado para una compra. Por HTTP y con el rol real. */
class CU139RetencionDeCompraTest extends BaseConRolReal {

    private Http consultar(UUID compra, String rol, String permiso) {
        return pedirComo(UUID.randomUUID(), rol, get("/billetera/retenciones-de-compra/" + compra), permiso);
    }

    private Http consultar(UUID compra) {
        return consultar(compra, "BACKOFFICE", "SERVICIO_PUBLICIDAD");
    }

    private UUID apartado(UUID compra, String motivo, String estado, int haceMinutos) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.retencion_saldo
                  (id, cuenta_billetera_id, monto, motivo, referencia_tipo, referencia_id, estado, expira_en, creada_en)
                VALUES (?, ?, 10.00, ?, ?, ?, ?, now() + interval '7 days', now() - make_interval(mins => ?))
                """,
                id,
                billetera,
                motivo,
                motivo,
                compra,
                estado,
                haceMinutos);
        return id;
    }

    @Test
    @DisplayName("correcto · dice el estado del saldo apartado, y con dos, la ultima; sin importe ni de quien es")
    void laUltima() {
        UUID compra = UUID.randomUUID();
        apartado(compra, "COMPRA_A_ALIADO", "LIBERADA", 5);
        UUID vigente = apartado(compra, "COMPRA_A_ALIADO", "VIGENTE", 1);

        var r = consultar(compra);

        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(r.json().path("compraId").asText()).isEqualTo(compra.toString());
        assertThat(r.json().at("/retencion/retencionId").asText()).isEqualTo(vigente.toString());
        assertThat(r.json().path("existe").asBoolean()).isTrue();
        assertThat(r.json().at("/retencion/estado").asText()).isEqualTo("VIGENTE");
        assertThat(r.json().at("/retencion/expiraEn").asText()).isNotBlank();
        assertThat(r.crudo()).doesNotContain("10.00", billetera.toString(), persona.toString());
    }

    @Test
    @DisplayName("limite · sin saldo apartado contesta 200 y que no existe, no 404; lo apartado por otro motivo no cuenta")
    void ninguna() {
        UUID compra = UUID.randomUUID();
        apartado(compra, "COMPRA_EN_MERCADO", "VIGENTE", 1);

        var r = consultar(compra);

        assertThat(r.estado()).isEqualTo(200);
        assertThat(r.json().path("existe").isBoolean()).isTrue();
        assertThat(r.json().path("existe").asBoolean()).isFalse();
        assertThat(r.json().path("retencion").isObject()).isFalse();
    }

    @Test
    @DisplayName("autorizacion · una persona, tesoreria u otro servicio: 403")
    void soloPublicidad() {
        UUID compra = UUID.randomUUID();
        apartado(compra, "COMPRA_A_ALIADO", "VIGENTE", 1);

        assertThat(consultar(compra, "PARTICIPANTE", "BILLETERA_OPERAR").estado())
                .isEqualTo(403);
        assertThat(consultar(compra, "TESORERIA", "TESORERIA_OPERAR").estado()).isEqualTo(403);
        assertThat(consultar(compra, "BACKOFFICE", "SERVICIO_ENTREGAS").estado())
                .isEqualTo(403);
    }
}
