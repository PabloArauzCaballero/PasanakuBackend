package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-24 · las dos lecturas del libro de asientos con el rol real (ADR-093): quien audita las ve, una persona no. */
class CU24AsientosConRolRealTest extends BaseDeNegocioPorQr {

    @Test
    @DisplayName("rls · con svc_nucleo_financiero quien audita lista y abre un asiento; una persona recibe 403")
    void lecturas() {
        String transaccion = pagar(persona, billetera, qr("45.00"), "45.00", UUID.randomUUID())
                .json()
                .path("transaccionId")
                .asText();
        UUID asiento = dslFixtura
                .fetchOne(
                        "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?::uuid",
                        transaccion)
                .get(0, UUID.class);
        UUID auditor = fixtura.usuario();

        var lista = pedirComo(auditor, "AUDITOR", get("/contabilidad/asientos"), "AUDITORIA_LEER");
        var uno = pedirComo(auditor, "AUDITOR", get("/contabilidad/asientos/" + asiento), "AUDITORIA_LEER");

        assertThat(lista.estado()).as(lista.crudo()).isEqualTo(200);
        assertThat(lista.json().path("items").isEmpty()).isFalse();
        assertThat(uno.estado()).as(uno.crudo()).isEqualTo(200);
        assertThat(uno.json().path("totalDebe").asText()).isEqualTo("45.00");
        assertThat(uno.json().path("totalHaber").asText()).isEqualTo("45.00");
        assertThat(pedir(persona, get("/contabilidad/asientos")).estado()).isEqualTo(403);
        assertThat(pedir(persona, get("/contabilidad/asientos/" + asiento)).estado())
                .isEqualTo(403);
    }
}
