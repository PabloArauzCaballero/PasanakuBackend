package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-193 · un asiento con fecha de un mes cerrado cuenta en el mes que lo recibio, y el cerrado no cambia. */
class CU193MesCerradoTest extends BaseDelLibro {

    private final UUID ejercicio = UUID.randomUUID();
    private final String activo = "MC." + ejercicio.toString().substring(0, 12);
    private final String pasivo = "MP." + ejercicio.toString().substring(0, 12);

    @AfterEach
    void borrarPeriodos() {
        borrarElDia();
        sinDisparadores("DELETE FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ?", ejercicio);
        sinDisparadores("DELETE FROM erp.ejercicio_fiscal WHERE id = ?", ejercicio);
    }

    @Test
    @DisplayName("cuadre: el asiento del 28/11 que llego con noviembre cerrado sale en diciembre, con las dos fechas")
    void mesCerrado() throws Exception {
        var plan = new FixturaDeNucleoFinanciero(dslFixtura);
        plan.cuentaDeMovimiento(activo, "ACTIVO", "DEUDORA", "BOB");
        plan.cuentaDeMovimiento(pasivo, "PASIVO", "ACREEDORA", "BOB");
        sinDisparadores(
                """
                INSERT INTO erp.ejercicio_fiscal (id, anio, fecha_inicio, fecha_fin, estado)
                VALUES (?, 1951, '1951-01-01', '1951-12-31', 'ABIERTO')
                """,
                ejercicio);
        UUID noviembre = periodo(11, "1951-11-01", "1951-11-30", "CERRADO");
        UUID diciembre = periodo(12, "1951-12-01", "1951-12-31", "ABIERTO");
        asentar("1951-11-15", noviembre, "10.00");
        asentar("1951-11-28", diciembre, "3.00");

        assertThat(sumas("1951-11-01", "1951-11-30")).contains(activo + ",").contains("BOB,0.00,10.00,0.00,10.00");
        assertThat(sumas("1951-12-01", "1951-12-31")).contains("BOB,10.00,3.00,0.00,13.00");
        assertThat(mayor("1951-11-01", "1951-11-30"))
                .contains(",1951-11-15,1951-11-15 ")
                .doesNotContain("1951-11-28")
                .contains("Saldo final,,,10.00");
        assertThat(mayor("1951-12-01", "1951-12-31"))
                .contains("Saldo inicial,,,10.00")
                .contains(",1951-12-01,1951-11-28 ")
                .contains("Saldo final,,,13.00");
    }

    private UUID periodo(int mes, String inicio, String fin, String estado) {
        UUID id = UUID.randomUUID();
        sinDisparadores(
                """
                INSERT INTO erp.periodo_contable (id, ejercicio_fiscal_id, mes, fecha_inicio, fecha_fin, estado)
                VALUES (?, ?, ?, ?::date, ?::date, ?)
                """,
                id,
                ejercicio,
                mes,
                inicio,
                fin,
                estado);
        return id;
    }

    private void asentar(String dia, UUID periodo, String monto) {
        UUID id = UUID.randomUUID();
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.asiento_contable
                    (id, fecha, glosa, origen_tipo, origen_id, estado, periodo_contable_id)
                VALUES (?, ?::timestamptz, 'Prueba del libro', 'AJUSTE', gen_random_uuid(), 'CONFIRMADO', ?)
                """,
                id,
                dia + "T12:00:00-04:00",
                periodo);
        linea(id, activo, monto, "0.00");
        linea(id, pasivo, "0.00", monto);
    }

    private static void linea(UUID asiento, String cuenta, String debe, String haber) {
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.movimiento_contable (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                SELECT gen_random_uuid(), ?, id, ?::numeric, ?::numeric, 'BOB', 'Prueba del libro'
                  FROM nucleo_financiero.cuenta_contable WHERE codigo = ?
                """,
                asiento,
                debe,
                haber,
                cuenta);
    }

    private String sumas(String desde, String hasta) throws Exception {
        return csv("sumas-y-saldos", desde, hasta)
                .lines()
                .filter(l -> l.startsWith(activo))
                .findFirst()
                .orElse("");
    }

    private String mayor(String desde, String hasta) throws Exception {
        return csv("mayor", desde, hasta);
    }

    private String csv(String reporte, String desde, String hasta) throws Exception {
        var pedido = get("/contabilidad/reportes/" + reporte)
                .param("desde", desde)
                .param("hasta", hasta)
                .param("cuentaCodigo", activo);
        var r = mvc.perform(pedido.with(Sesiones.de(operador, "BACKOFFICE", "CONTABILIDAD_ERP_REPORTES")))
                .andReturn()
                .getResponse();
        assertThat(r.getStatus()).isEqualTo(200);
        return r.getContentAsString(StandardCharsets.UTF_8);
    }
}
