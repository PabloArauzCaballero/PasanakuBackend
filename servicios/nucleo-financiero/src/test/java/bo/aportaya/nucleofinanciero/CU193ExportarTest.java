package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/** CU-193 · lo filtrado del libro en un archivo, con el rol real de la base. */
class CU193ExportarTest extends BaseDelLibro {

    private MockHttpServletResponse exportar(String consulta) throws Exception {
        return mvc.perform(get("/contabilidad/asientos/exportacion" + consulta)
                        .with(Sesiones.de(operador, "BACKOFFICE", "CONTABILIDAD_ERP_REPORTES")))
                .andReturn()
                .getResponse();
    }

    private static String texto(MockHttpServletResponse r) {
        return new String(r.getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName(
            "Dado un filtro del libro · Cuando se exporta · Entonces el archivo trae las mismas líneas y los totales por moneda coinciden con el mayor · Y queda una exportación registrada por cada persona alcanzada")
    void exporta() throws Exception {
        UUID otra = fixtura.usuario();
        UUID suya = fixtura.billetera(otra, "ESTANDAR", BigDecimal.ZERO);
        UUID a = asientoCuadrado("BILLETERA", UUID.randomUUID(), "0.10");
        UUID recarga = UUID.randomUUID();
        movimiento("RECARGA", "ORDEN_RECARGA", recarga, "0.10", "BOB", a);
        UUID b = asientoCuadrado("BILLETERA", UUID.randomUUID(), "0.20");
        movimientoDe(suya, "RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "0.20", "BOB", b);
        asiento("AJUSTE", UUID.randomUUID(), null, "", debe("4.00", "USD"), haber("4.00", "USD"));

        var r = exportar(PERIODO);

        assertThat(r.getStatus()).as(texto(r)).isEqualTo(200);
        assertThat(r.getContentType()).startsWith("text/csv");
        assertThat(r.getHeader("X-Hash-Contenido"))
                .isEqualTo(HexFormat.of()
                        .formatHex(MessageDigest.getInstance("SHA-256").digest(r.getContentAsByteArray())));
        String archivo = texto(r);
        assertThat(archivo).startsWith("\uFEFFAsiento,Fecha (Bolivia)").contains(recarga.toString());
        assertThat(archivo).contains(DIA + " 23:30:00");
        assertThat(archivo.lines().filter(l -> l.contains("Prueba del libro"))).hasSize(6);
        var mayor = dslFixtura
                .fetch(
                        """
                        SELECT m.moneda, sum(m.debe) AS debe, sum(m.haber) AS haber
                          FROM nucleo_financiero.movimiento_contable m WHERE m.descripcion = 'Prueba del libro'
                         GROUP BY m.moneda ORDER BY m.moneda
                        """)
                .map(f -> "Total " + f.get("moneda", String.class).strip() + ",Debe," + f.get("debe") + ",Haber,"
                        + f.get("haber"));
        assertThat(mayor).containsExactly("Total BOB,Debe,0.30,Haber,0.30", "Total USD,Debe,4.00,Haber,4.00");
        assertThat(archivo).contains("Cantidad de asientos,3\r\n" + String.join("\r\n", mayor) + "\r\n");
        assertThat(rastros(persona, "EXPORTACION")).isEqualTo(1);
        assertThat(rastros(otra, "EXPORTACION")).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un filtro que no trae nada · Cuando se exporta · Entonces el archivo sale con cero asientos")
    void vacio() throws Exception {
        var r = exportar(PERIODO);
        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(texto(r)).endsWith("Cantidad de asientos,0\r\n");
        assertThat(rastros(operador, "EXPORTACION")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un detalle que empieza como una fórmula · Cuando se exporta · Entonces la planilla lo lee como texto")
    void formula() throws Exception {
        asiento("AJUSTE", UUID.randomUUID(), null, "=HYPERLINK(\"x\") ", debe("1.00", "BOB"), haber("1.00", "BOB"));
        assertThat(texto(exportar(PERIODO)))
                .contains(",\"'=HYPERLINK(\"\"x\"\") Prueba del libro\",")
                .doesNotContain(",=HYPERLINK");
    }

    @Test
    @DisplayName(
            "rechaza · más de 5000 asientos: AP-CU193-01, sin archivo y sin rastro de una exportación que no ocurrió")
    void tope() throws Exception {
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado)
                SELECT gen_random_uuid(), ?::timestamptz, 'Prueba del libro', 'AJUSTE', gen_random_uuid(), 'CONFIRMADO'
                  FROM generate_series(1, 5001)
                """,
                DIA + "T12:00:00-04:00");
        var r = exportar(PERIODO);
        assertThat(r.getStatus()).isEqualTo(422);
        assertThat(texto(r)).contains("AP-CU193-01");
        assertThat(rastros(operador, "EXPORTACION")).isZero();

        sinDisparadores(
                """
                DELETE FROM nucleo_financiero.asiento_contable WHERE id =
                  (SELECT id FROM nucleo_financiero.asiento_contable WHERE glosa = 'Prueba del libro' LIMIT 1)
                """);
        assertThat(exportar(PERIODO).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("rechaza · leer el libro no alcanza para exportarlo (R-SEG-02): 403 y sin rastro")
    void soloConElPermiso() {
        assertThat(libro("asientos/exportacion").estado()).isEqualTo(403);
        assertThat(pedirComo(operador, "BACKOFFICE", "/contabilidad/asientos/exportacion", "CONTABILIDAD")
                        .estado())
                .isEqualTo(403);
        assertThat(rastros(operador, "EXPORTACION")).isZero();
    }
}
