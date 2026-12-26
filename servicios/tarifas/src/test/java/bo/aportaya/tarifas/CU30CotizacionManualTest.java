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
    @DisplayName(
            "Dada una cotización manual que se aparta mucho de la última oficial · Cuando otra persona la autoriza sin explicar por qué · Entonces se rechaza y no rige; con el motivo, queda guardado")
    void frenoPorDesvio() {
        cotizacionOficial(hoy.minusDays(1), "7.00");
        var pedida = pedir(hoy, "0.70", UUID.randomUUID(), una);
        assertThat(codigoDe(() -> autorizar(pedida.id(), null, otra))).isEqualTo("AP-CU30-13");
        assertThat(codigoDe(() -> autorizar(pedida.id(), "  ok  ", otra))).isEqualTo("AP-CU30-13");
        assertThat(enElCatalogo("MANUAL")).isZero();
        assertThat(autorizar(pedida.id(), "Coincide con el boletin", otra).motivoAutorizacion())
                .contains("Coincide con el boletin");
    }

    @Test
    @DisplayName(
            "Dada una cotización manual equivocada ya autorizada · Cuando una persona pide corregirla y otra la autoriza · Entonces rige la nueva y la anterior queda guardada como reemplazada")
    void correccion() {
        var mala = autorizar(pedir(hoy, "0.70", UUID.randomUUID(), una).id(), otra);
        var pedida = corregir(mala, "7.00", una);
        assertThat(vigentes()).as("pedida no rige").containsExactly("0.700000");
        assertThat(codigoDe(() -> autorizar(pedida.id(), una))).isEqualTo("AP-CU30-10");

        autorizar(pedida.id(), otra);

        assertThat(vigentes()).containsExactly("7.000000");
        assertThat(enElCatalogo("MANUAL")).as("la anterior no se borra").isEqualTo(2);
        var anterior = comoServicio(() -> cotizaciones.panorama(otra)).cargadas().stream()
                .map(c -> c.cotizacion())
                .filter(c -> c.id().equals(mala.id()))
                .findFirst()
                .orElseThrow();
        assertThat(anterior.estado()).isEqualTo("REEMPLAZADA");
        assertThat(anterior.resueltaPor()).contains(otra.usuarioId());
        assertThat(anterior.reemplazadaEn()).isPresent();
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

    @Test
    @DisplayName("rechaza por R-TAR-28 una cotizacion manual que nace autorizada")
    void rechazaNacerAutorizada() {
        assertThat(
                        rechazaLaBase(
                                """
                        INSERT INTO tarifas.cotizacion_manual
                            (fecha, bolivianos_por_dolar, fuente_nombre, fuente_url, pedida_por, pedida_en, resuelta_por,
                             resuelta_en, estado, clave_idempotencia)
                        VALUES (current_date, 7, 'Boletin', 'https://ejemplo.invalid/', gen_random_uuid(), now(),
                                gen_random_uuid(), now(), 'AUTORIZADA', gen_random_uuid())
                        """))
                .contains("nace pedida");
    }
}
