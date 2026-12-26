package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-24 · el libro de asientos para operadores, por HTTP y con el rol real. */
class CU24LibroDeAsientosTest extends BaseConRolReal {

    private UUID auditor;

    @BeforeEach
    void operador() {
        auditor = fixtura.usuario();
    }

    private Http libro(String consulta) {
        return pedirComo(auditor, "AUDITOR", "/contabilidad/asientos" + consulta, "CONTABILIDAD_LIBRO_LEER");
    }

    private UUID retiroPagado(String monto) {
        UUID orden = retiroPedido(monto);
        enviar(
                persona,
                "/pagos-de-prueba/retiros/" + orden + "/desembolso",
                UUID.randomUUID(),
                "{\"resultado\":\"PAGADO\"}");
        return dslFixtura
                .fetchOne("SELECT transaccion_id FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, UUID.class);
    }

    private int rastros(UUID afectado) {
        return contar(
                """
                SELECT count(*)::int FROM comun.registro_acceso_datos
                 WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
                """,
                auditor,
                afectado);
    }

    @Test
    @DisplayName(
            "Dada una operación asentada · Cuando un auditor la busca por su origen · Entonces ve el asiento con sus líneas y sus totales iguales · Y queda registrado a quién se leyó")
    void porOperacion() {
        UUID transaccion = retiroPagado("120.00");

        var r = libro("?origenTipo=BILLETERA&origenId=" + transaccion);

        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(r.json().path("items")).hasSize(1);
        var asiento = r.json().path("items").get(0);
        assertThat(asiento.path("totalDebe").asText()).isEqualTo("120.00");
        assertThat(asiento.path("totalHaber").asText()).isEqualTo("120.00");
        assertThat(asiento.path("moneda").asText()).isEqualTo("BOB");
        assertThat(asiento.path("lineas")).hasSize(2);
        assertThat(asiento.path("lineas").get(0).path("debe").asText()).isEqualTo("120.00");
        assertThat(rastros(persona)).isEqualTo(1);

        var uno = libro("/" + asiento.path("asientoId").asText());
        assertThat(uno.json()).isEqualTo(asiento);
        assertThat(rastros(persona)).isEqualTo(2);
        var ninguno = libro("/" + UUID.randomUUID());
        assertThat(ninguno.estado()).isEqualTo(404);
        assertThat(ninguno.codigo()).isEqualTo("AP-CU24-09");
    }

    @Test
    @DisplayName(
            "Dados más asientos de una cuenta que los que entran en una página · Cuando se recorren las páginas · Entonces salen todos, del último al primero, sin repetir ni saltear")
    void porCuentaYPaginas() {
        UUID transaccion = retiroPagado("10.00");
        for (int i = 0; i < 4; i++) {
            retiroPagado("10.00");
        }
        // La cuenta de custodia sale del asiento: el contexto se comparte entre clases y la fixtura arma otra por
        // clase.
        String cuenta = libro("?origenId=" + transaccion)
                .json()
                .path("items")
                .get(0)
                .path("lineas")
                .get(1)
                .path("cuentaCodigo")
                .asText();
        var numeros = new java.util.ArrayList<Long>();
        String siguiente = "";
        int paginas = 0;
        do {
            var pagina = libro("?limite=2&cuentaCodigo=" + cuenta + siguiente).json();
            pagina.path("items").forEach(a -> numeros.add(a.path("numero").asLong()));
            var cursor = pagina.path("proximoAntesDeNumero");
            siguiente = cursor.isNumber() ? "&antesDeNumero=" + cursor.asLong() : null;
            paginas++;
        } while (siguiente != null && paginas < 1000);
        assertThat(numeros).doesNotHaveDuplicates().isSortedAccordingTo(java.util.Comparator.reverseOrder());
        assertThat(numeros)
                .hasSize(contar(
                        """
                        SELECT count(DISTINCT m.asiento_id)::int FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id WHERE c.codigo = ?
                        """,
                        cuenta));
        assertThat(numeros).hasSizeGreaterThanOrEqualTo(5);
        assertThat(libro("?cuentaCodigo=NO-EXISTE").json().path("items")).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un asiento de las 23:30 de Bolivia · Cuando se filtra por ese día · Entonces aparece, porque los días son los de Bolivia y los dos extremos se incluyen · Y un rango al revés se rechaza con AP-CU24-08")
    void porFecha() {
        UUID transaccion = retiroPagado("15.00");
        LocalDate hoy = LocalDate.now(ZoneId.of("America/La_Paz"));
        String base = "?origenId=" + transaccion;
        assertThat(libro(base + "&desde=" + hoy + "&hasta=" + hoy).json().path("items"))
                .hasSize(1);
        assertThat(libro(base + "&desde=" + hoy.plusDays(1)).json().path("items"))
                .isEmpty();
        assertThat(libro(base + "&hasta=" + hoy.minusDays(1)).json().path("items"))
                .isEmpty();
        assertThat(libro("?desde=" + hoy + "&hasta=" + hoy.minusDays(1)).codigo())
                .isEqualTo("AP-CU24-08");
        // 23:30 del 1 de marzo en Bolivia ya es 2 de marzo en UTC: tiene que salir en el dia 1.
        UUID origen = UUID.randomUUID();
        asientoSinteticoEn(origen, "2026-03-01T23:30:00-04:00");
        assertThat(libro("?origenId=" + origen + "&desde=2026-03-01&hasta=2026-03-01")
                        .json()
                        .path("items"))
                .hasSize(1);
        assertThat(libro("?origenId=" + origen + "&desde=2026-03-02").json().path("items"))
                .isEmpty();
    }

    private void asientoSinteticoEn(UUID origen, String fecha) {
        dslFixtura.transaction(c -> {
            var tx = c.dsl();
            UUID asiento = UUID.randomUUID();
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado)
                    VALUES (?, ?::timestamptz, 'Sintetico', 'AJUSTE', ?, 'CONFIRMADO')
                    """,
                    asiento,
                    fecha,
                    origen);
            for (String[] l : new String[][] {
                {FixturaDeEspejo.actual().codigoSaldoUsuarios(), "1.00", "0.00"},
                {FixturaDeEspejo.actual().codigoCustodia(), "0.00", "1.00"}
            }) {
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_contable
                            (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                        SELECT gen_random_uuid(), ?, id, ?::numeric, ?::numeric, 'BOB', 'Sintetico'
                          FROM nucleo_financiero.cuenta_contable WHERE codigo = ?
                        """,
                        asiento,
                        l[1],
                        l[2],
                        l[0]);
            }
        });
    }

    @Test
    @DisplayName(
            "rechaza · quien no tiene el permiso del libro, aunque lea la bitácora o tenga el cargo: 403 y sin rastro")
    void soloOperadores() {
        // Lo lee otra persona: si ya hay asientos en la base, su lectura deja rastro y no es de quien se comprueba
        // abajo.
        assertThat(pedirComo(
                                fixtura.usuario(),
                                "CONTADOR",
                                "/contabilidad/asientos?limite=1",
                                "CONTABILIDAD_LIBRO_LEER")
                        .estado())
                .isEqualTo(200);
        assertThat(pedirComo(persona, "CONTADOR", "/contabilidad/asientos?limite=1", "CONTABILIDAD")
                        .estado())
                .isEqualTo(403);
        assertThat(pedirComo(
                                persona,
                                "BACKOFFICE",
                                "/contabilidad/asientos?limite=1",
                                "SYSTEMS_ADMIN",
                                "AUDITORIA_LEER")
                        .estado())
                .isEqualTo(403);
        for (String ruta : new String[] {"/contabilidad/asientos", "/contabilidad/asientos/" + UUID.randomUUID()}) {
            assertThat(pedirComo(
                                    persona,
                                    "PARTICIPANTE",
                                    ruta,
                                    "BILLETERA_OPERAR",
                                    "BILLETERA_VER",
                                    "BILLETERA_VER_TERCEROS")
                            .estado())
                    .isEqualTo(403);
        }
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                        persona))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                        auditor))
                .as("la unica lectura permitida, la del auditor, si deja su rastro")
                .isEqualTo(1);
        assertThat(libro("?limite=101").estado()).isEqualTo(400);
        assertThat(libro("?origenTipo=INVENTADO").estado()).isEqualTo(400);
    }
}
