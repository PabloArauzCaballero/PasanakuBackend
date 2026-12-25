package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Una transferencia por HTTP, con el rol real y el validador real; {@code grupos} es un doble declarado. */
abstract class BaseDeTransferenciaConfirmada extends BaseConRolReal {

    protected static final String ALIAS = "/grupos/participantes/resolver-alias";

    protected UUID suBilletera;

    @BeforeEach
    void destinatario() {
        UUID recibe = fixtura.usuario();
        suBilletera = fixtura.billetera(recibe, "ESTANDAR", BigDecimal.ZERO);
        aliasDe(recibe);
    }

    protected void aliasDe(UUID quien) {
        otros.contesta(ALIAS, 200, "{\"existe\":true,\"usuarioId\":\"" + quien + "\"}");
    }

    protected Http transferir(String monto, UUID clave, String evidencia) {
        String mfa = evidencia == null ? "" : ",\"evidenciaMfa\":\"" + evidencia + "\"";
        return enviar(
                persona,
                post("/billetera/transferencias"),
                clave,
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"ALIAS","valor":"ana.qr"},
                 "monto":{"monto":"%s","moneda":"BOB"},"concepto":"Almuerzo"%s}"""
                        .formatted(billetera, monto, mfa));
    }

    protected String evidencia(UUID destino, String monto, UUID clave, UUID jti) {
        return identidad.ligada(
                "TRANSFERENCIA",
                persona,
                jti,
                new LigaduraDeRetiro(
                                Proposito.TRANSFERENCIA,
                                billetera,
                                destino,
                                EscenarioDeRetiro.bob(monto),
                                clave.toString())
                        .huella());
    }

    protected UUID destino() {
        var r = enviar(
                persona, post("/billetera/transferencias/destino"), null, "{\"tipo\":\"ALIAS\",\"valor\":\"ana.qr\"}");
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(r.json().path("destinatario").asText()).startsWith("****").hasSize(8);
        return UUID.fromString(r.json().path("destinoDeConfirmacion").asText());
    }

    protected int consumidas() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ? AND proposito = 'TRANSFERENCIA'",
                persona);
    }
}
