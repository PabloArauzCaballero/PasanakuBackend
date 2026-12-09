package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio.Guardado;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-30 + D29 con la base REAL: la cotizacion oficial del BCB descargada (doble declarado de la pagina, HTML grabado de
 * la portada real) se guarda en {@code catalogo.tipo_cambio} con su URL, fecha y hora, y es lo que CU-30 usa para
 * convertir un importe en dolares a los bolivianos del tarifario; vencida, la conversion se rechaza (AP-CU30-05). El
 * resto de la prueba de la carga (idempotencia, no pisar, CHECK, rol real) esta en {@link TipoDeCambioRepositorioTest}.
 */
class CU30TipoDeCambioTest extends BaseDeTipoDeCambio {
    @Test
    @DisplayName(
            "Dada la cotización oficial del BCB descargada con su URL, fecha y hora · Cuando se cotiza un importe en dólares en un tarifario en bolivianos · Entonces se convierte con ese tipo de cambio y el desglose lo registra con su fecha y su fuente")
    void guardaYConvierte() {
        var antes = OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(5);

        var resultado = cargaDeHoy("12,10").cargar(traza());

        assertThat(resultado.guardado()).isEqualTo(Guardado.NUEVA);
        var fila = dslFixtura.fetchOne(
                "SELECT moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, fuente_url, cargado_en"
                        + " FROM catalogo.tipo_cambio WHERE moneda_origen='USD' AND moneda_destino='BOB' AND fecha=?",
                hoy);
        assertThat(fila.get("fuente", String.class)).isEqualTo("BCB");
        assertThat(fila.get("fuente_url", String.class)).isEqualTo(URL);
        assertThat(fila.get("tipo_cambio", BigDecimal.class)).isEqualByComparingTo("12.10");
        assertThat(fila.get("cargado_en", OffsetDateTime.class)).isAfter(antes);

        var cotizacion = cotizarEnDolares(escenarioEnBob(), "100.00");

        // 100 USD x 12,10 = 1.210,00 BOB; 0,3% = 3,63 BOB: entre el piso (1) y el techo (50).
        assertThat(cotizacion.montoComision().monto()).isEqualByComparingTo("3.63");
        assertThat(cotizacion.montoComision().moneda()).isEqualTo(Moneda.BOB);
        var linea = cotizacion.desglose().stream()
                .filter(l -> l.concepto().equals("TIPO_DE_CAMBIO"))
                .findFirst()
                .orElseThrow();
        assertThat(linea.detalle()).startsWith("BCB · " + hoy + " · 1 USD = 12.1");
        assertThat(linea.monto().monto()).isEqualByComparingTo("1210.00");
    }

    @Test
    @DisplayName(
            "Dada una cotización oficial vencida · Cuando se cotiza un importe en dólares · Entonces se rechaza con AP-CU30-05 y no se inventa un valor")
    void cotizacionVencida() {
        var haceDiez = Instant.now().minusSeconds(10 * 86_400L);
        var reloj = Reloj.fijo(haceDiez);
        carga(portada(reloj.hoy(), "12,10"), reloj).cargar(traza());
        assertThat(filas()).isEqualTo(1);

        rechazaConversion(escenarioEnBob(), "vencido");
    }

    @Test
    @DisplayName("Rechaza una cotización BCB sin URL: la base lo impide y la procedencia es obligatoria (R-TAR-21)")
    void sinUrlLaBaseRechaza() {
        assertThatThrownBy(() -> dslFixtura.execute(
                        "INSERT INTO catalogo.tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente,"
                                + " cargado_en) VALUES (gen_random_uuid(), 'USD', 'BOB', ?, 12.100000, 'BCB', now())",
                        hoy))
                .hasMessageContaining("ck_tipo_cambio_url_del_bcb");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "INSERT INTO catalogo.tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente,"
                                + " fuente_url, cargado_en) VALUES (gen_random_uuid(), 'USD', 'BOB', ?, 12.100000,"
                                + " 'BCB', '  ', now())",
                        hoy))
                .hasMessageContaining("ck_tipo_cambio_url_del_bcb");
        assertThat(filas()).isZero();
    }
}
