package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 102 · los criterios de la carga manual de la cotizacion. */
class CU30CotizacionManualTest extends BaseDeCotizacionManual {

    @Test
    @DisplayName(
            "Dado un día sin cotización oficial · Cuando una persona de Tesorería pide una con su fuente y otra la autoriza · Entonces queda cargada para ese día con las dos firmas")
    void dosFirmas() {
        var pedida = pedir(hoy, "6.970000", UUID.randomUUID(), una);
        assertThat(pedida.estado()).isEqualTo("PEDIDA");
        assertThat(enElCatalogo("MANUAL")).as("pedida no rige").isZero();

        var autorizada = autorizar(pedida.id(), otra);

        assertThat(autorizada.estado()).isEqualTo("AUTORIZADA");
        assertThat(autorizada.pedidaPor()).isEqualTo(una.usuarioId());
        assertThat(autorizada.resueltaPor()).contains(otra.usuarioId());
        assertThat(contar(
                        "SELECT count(*)::int FROM catalogo.tipo_cambio WHERE moneda_origen = 'USD' AND moneda_destino = 'BOB' AND fecha = ? AND fuente = 'MANUAL' AND tipo_cambio = 6.97 AND fuente_url = ?",
                        hoy,
                        FUENTE))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una cotización manual ya cargada · Cuando llega la oficial del mismo día · Entonces entra igual y para cobrar comisiones se usa solo la oficial")
    void laOficialGana() {
        autorizar(pedir(hoy, "7.50", UUID.randomUUID(), una).id(), otra);
        var escenario = escenarioEnBob();
        rechazaConversion(escenario, "no hay tipo de cambio oficial cargado");

        cargaDeHoy("12,10").cargar(traza());

        assertThat(enElCatalogo("MANUAL")).isEqualTo(1);
        assertThat(enElCatalogo("BCB")).isEqualTo(1);
        assertThat(cotizarEnDolares(escenario, "100.00").montoComision().monto())
                .isEqualByComparingTo("3.63");
    }

    @Test
    @DisplayName("rechaza que la misma persona pida y autorice o rechace, y no carga nada (AP-CU30-10, R-TAR-28)")
    void rechazaLaMismaPersona() {
        var pedida = pedir(hoy, "6.97", UUID.randomUUID(), una);
        assertThat(codigoDe(() -> autorizar(pedida.id(), una))).isEqualTo("AP-CU30-10");
        assertThat(codigoDe(() -> rechazar(pedida.id(), "No coincide con el boletin", una)))
                .isEqualTo("AP-CU30-10");
        assertThat(enElCatalogo("MANUAL")).isZero();
        assertThat(
                        rechazaLaBase(
                                "UPDATE tarifas.cotizacion_manual SET estado = 'AUTORIZADA', resuelta_por = pedida_por, resuelta_en = now()"))
                .contains("ck_cotizacion_manual_dos_personas");
    }
}
