package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona;
import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona.SalidasActualizadas;
import bo.aportaya.nucleofinanciero.dominio.OrigenDeSalidas;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Condicion 125 · el pago a un negocio por QR, por HTTP y con el rol real de la base. */
class CU12SalidasFrenadasQrTest extends BaseDeNegocioPorQr {

    @Autowired
    AplicarSalidasDePersona salidas;

    private void salidas(boolean habilitadas, OffsetDateTime cuando) {
        salidas.aplicar(new SalidasActualizadas(
                UUID.randomUUID(), UUID.randomUUID(), OrigenDeSalidas.CUMPLIMIENTO, persona, habilitadas, cuando));
    }

    @Test
    @DisplayName(
            "rechaza un pago por QR nuevo sin decir por que, y repetir con su clave uno ya hecho devuelve el mismo comprobante")
    void pagoPorQr() {
        OffsetDateTime ayer = OffsetDateTime.now().minusDays(1);
        String contenido = qr(null);
        UUID hecho = UUID.randomUUID();
        var comprobante = pagar(persona, billetera, contenido, "50.00", hecho);
        assertThat(comprobante.estado()).as(comprobante.crudo()).isEqualTo(201);

        salidas(false, ayer);
        var nuevo = pagar(persona, billetera, contenido, "50.00", UUID.randomUUID());
        assertThat(nuevo.estado()).as(nuevo.crudo()).isEqualTo(422);
        assertThat(nuevo.codigo()).isEqualTo("AP-CU12-03");
        assertThat(nuevo.crudo().toLowerCase(java.util.Locale.ROOT)).doesNotContain("lista", "cumplimiento", "uif");
        var repetido = pagar(persona, billetera, contenido, "50.00", hecho);
        assertThat(repetido.estado()).as(repetido.crudo()).isEqualTo(201);
        assertThat(repetido.json().path("transaccionId").asText())
                .isEqualTo(comprobante.json().path("transaccionId").asText());
        assertThat(pagosDe(persona)).isEqualTo(1);

        salidas(true, ayer.plusHours(1));
        assertThat(pagar(persona, billetera, contenido, "50.00", UUID.randomUUID())
                        .estado())
                .isEqualTo(201);
    }
}
