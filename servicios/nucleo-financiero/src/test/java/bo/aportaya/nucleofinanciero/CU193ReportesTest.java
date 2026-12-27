package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/** CU-193 · sumas y saldos y mayor de una cuenta, contra lo que dice el mayor en la base. */
class CU193ReportesTest extends BaseDelLibro {

    private MockHttpServletResponse pedir(String ruta, String permiso) throws Exception {
        return mvc.perform(get("/contabilidad/reportes/" + ruta).with(Sesiones.de(operador, "BACKOFFICE", permiso)))
                .andReturn()
                .getResponse();
    }

    private MockHttpServletResponse reporte(String ruta) throws Exception {
        return pedir(ruta, "CONTABILIDAD_ERP_REPORTES");
    }

    private static String texto(MockHttpServletResponse r) {
        return new String(r.getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    private static String custodia() {
        return FixturaDeEspejo.actual().codigoCustodia();
    }

    /** Debe menos haber de la cuenta de custodia (deudora) con los asientos anteriores a ese instante. */
    private static BigDecimal saldoAl(String instante) {
        return dslFixtura
                .fetchSingle(
                        """
                        SELECT COALESCE(SUM(m.debe - m.haber), 0.00)::numeric(16,2)
                          FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                          JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                         WHERE c.codigo = ? AND a.fecha < ?::timestamptz
                        """,
                        custodia(),
                        instante)
                .get(0, BigDecimal.class);
    }

    private BigDecimal[] conUnAsientoAnteriorYDosDelDia() {
        UUID anterior = asientoCuadrado("BILLETERA", UUID.randomUUID(), "5.00");
        sinDisparadores(
                "UPDATE nucleo_financiero.asiento_contable SET fecha = ?::timestamptz - interval '1 day' WHERE id = ?",
                DIA + "T12:00:00-04:00",
                anterior);
        UUID a = asientoCuadrado("BILLETERA", UUID.randomUUID(), "0.10");
        movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "0.10", "BOB", a);
        asientoCuadrado("BILLETERA", UUID.randomUUID(), "0.20");
        BigDecimal inicial = saldoAl(DIA + "T00:00:00-04:00");
        return new BigDecimal[] {inicial, inicial.add(new BigDecimal("0.30"))};
    }

    @Test
    @DisplayName(
            "Dado un periodo · Cuando se baja sumas y saldos · Entonces debe y haber coinciden y el saldo es el del mayor")
    void sumasYSaldos() throws Exception {
        var saldo = conUnAsientoAnteriorYDosDelDia();

        var r = reporte("sumas-y-saldos" + PERIODO);

        assertThat(r.getStatus()).as(texto(r)).isEqualTo(200);
        assertThat(texto(r))
                .contains("\r\nTotal BOB,Debe,0.30,Haber,0.30\r\n")
                .containsPattern("(?m)^" + java.util.regex.Pattern.quote(custodia()) + ",.*,BOB," + saldo[0]
                        + ",0\\.30,0\\.00," + saldo[1] + "\\r?$");
        assertThat(rastros(operador, "EXPORTACION")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una cuenta · Cuando se baja su mayor · Entonces corre el saldo desde el inicial y queda quien lo saco")
    void mayor() throws Exception {
        var saldo = conUnAsientoAnteriorYDosDelDia();

        var r = reporte("mayor" + PERIODO + "&cuentaCodigo=" + custodia());

        assertThat(r.getStatus()).as(texto(r)).isEqualTo(200);
        assertThat(texto(r))
                .contains(",,Saldo inicial,,," + saldo[0] + "\r\n")
                .endsWith(",,Saldo final,,," + saldo[1] + "\r\n");
        assertThat(saldo[1]).isEqualByComparingTo(saldoAl(DIA + "T23:59:59.999999-04:00"));
        assertThat(texto(r).lines().filter(l -> l.contains("Prueba del libro"))).hasSize(2);
        assertThat(rastros(persona, "EXPORTACION")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · una cuenta que no existe (AP-CU193-02), las fechas al reves y quien solo lee el libro")
    void rechazos() throws Exception {
        var r = reporte("mayor" + PERIODO + "&cuentaCodigo=NO.EXISTE");
        assertThat(r.getStatus()).isEqualTo(422);
        assertThat(texto(r)).contains("AP-CU193-02");

        var alReves = reporte("sumas-y-saldos?desde=" + DIA + "&hasta=2000-01-01");
        assertThat(alReves.getStatus()).isEqualTo(422);
        assertThat(texto(alReves)).contains("AP-CU24-08");

        assertThat(pedir("sumas-y-saldos" + PERIODO, "CONTABILIDAD_LIBRO_LEER").getStatus())
                .isEqualTo(403);
        assertThat(pedir("mayor" + PERIODO + "&cuentaCodigo=" + custodia(), "CONTABILIDAD")
                        .getStatus())
                .isEqualTo(403);
        assertThat(rastros(operador, "EXPORTACION")).isZero();
    }
}
