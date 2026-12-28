package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarHechosDelErp;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp.Tipo;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio;
import bo.aportaya.nucleofinanciero.trabajos.ReintentarHechosDelErp;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-CTB-23 · lo que todavia no se puede asentar no se pierde ni se inventa: espera. */
class CU24HechosDelErpEnEsperaTest extends BaseDeHechosDelErp {

    @Test
    @DisplayName(
            "cuadre, limite: la anulacion que llega antes que su factura espera; al llegar la factura quedan los dos asientos y cero")
    void anulacionAdelantada() {
        mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        assertThat(anular(Tipo.FACTURA_APROBADA, factura, enero(9))).isTrue();
        quedaEnEspera(Tipo.FACTURA_APROBADA, factura, "antes que su documento");

        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "77.00", null));
        asentar(Tipo.FACTURA_APROBADA, factura);
        assertThat(anular(Tipo.FACTURA_APROBADA, factura, enero(9))).isFalse();
        asentar(Tipo.FACTURA_APROBADA, factura);

        assertThat(asientosDe(factura)).containsExactly("CONFIRMADO " + enero(5), "REVERSADO " + enero(9));
        assertThat(avisosDe(factura))
                .as("los dos avisos dicen de que documento son")
                .containsExactlyInAnyOrder(
                        "nucleo_financiero.asiento_registrado", "nucleo_financiero.asiento_reversado");
        saldos("0.00", "0.00", "0.00");
    }

    @Test
    @DisplayName(
            "cuadre, limite: una factura tardia conserva su fecha y cae en el primer mes abierto; sin ninguno abierto, espera")
    void mesCerrado() {
        UUID deOtraClase = mes(12, "ABIERTO");
        sinOtroMesAbierto(() -> {
            mes(1, "CERRADO");
            UUID factura = UUID.randomUUID();
            recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(31), "5.00", null));
            quedaEnEspera(Tipo.FACTURA_APROBADA, factura, "mes abierto");
            assertThat(asientosDe(factura)).isEmpty();
            saldos("0.00", "0.00", "0.00");

            UUID febrero = mes(2, "ABIERTO");
            asentar(Tipo.FACTURA_APROBADA, factura);

            assertThat(asientosDe(factura)).containsExactly("CONFIRMADO " + enero(31));
            assertThat(mesesDe(factura)).containsExactly(febrero);
        });
        assertThat(estadoDelMes(deOtraClase)).as("queda como estaba").isEqualTo("ABIERTO");
    }

    @Test
    @DisplayName(
            "cuadre, limite: la anulacion atrasada que llega con todos los meses cerrados espera y no escribe nada")
    void anulacionConTodoCerrado() {
        sinOtroMesAbierto(() -> {
            mes(1, "ABIERTO");
            UUID factura = UUID.randomUUID();
            recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "8.00", null));
            asentar(Tipo.FACTURA_APROBADA, factura);
            sinOtroMesAbierto(() -> {
                assertThat(anular(Tipo.FACTURA_APROBADA, factura, enero(9))).isTrue();
                quedaEnEspera(Tipo.FACTURA_APROBADA, factura, "mes abierto");
                assertThat(asientosDe(factura)).containsExactly("CONFIRMADO " + enero(5));
            });
            // Con el mes otra vez abierto se escribe, y no queda nada en espera para las demas pruebas.
            asentar(Tipo.FACTURA_APROBADA, factura);
            assertThat(asientosDe(factura)).containsExactly("CONFIRMADO " + enero(5), "REVERSADO " + enero(9));
        });
    }

    @Test
    @DisplayName(
            "cuadre, limite: con el banco propio sin confirmar el pago espera; el reintento lo asienta cuando se confirma, una vez")
    void interruptorDelBancoPropio() {
        mes(1, "ABIERTO");
        String codigo = logicas.remove("BANCO_PROPIO");
        UUID pago = UUID.randomUUID();
        UUID factura = UUID.randomUUID();
        recibir(hecho(Tipo.PAGO_REGISTRADO, pago, enero(3), "40.00", null));
        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(2), "40.00", null));
        quedaEnEspera(Tipo.PAGO_REGISTRADO, pago, "BANCO_PROPIO");
        int antes = enEspera();
        var reintento = new ReintentarHechosDelErp(conTransaccion());

        reintento.correr();
        assertThat(asientosDe(factura))
                .as("lo que no se puede no tapa a lo que sigue")
                .hasSize(1);
        assertThat(asientosDe(pago)).isEmpty();
        assertThat(enEspera()).isEqualTo(antes - 1);

        logicas.put("BANCO_PROPIO", codigo);
        reintento.correr();
        reintento.correr();

        assertThat(asientosDe(pago)).hasSize(1);
        // Solo las lineas de este pago: el reintento tambien recorre lo que otras pruebas dejaron en espera.
        assertThat(dsl.fetch(
                                """
                                SELECT m.cuenta_id::text || ' ' || m.debe || ' ' || m.haber
                                  FROM nucleo_financiero.movimiento_contable m
                                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                                 WHERE a.origen_id = ?
                                """,
                                pago)
                        .getValues(0, String.class))
                .containsExactlyInAnyOrder(proveedores + " 40.00 0.00", banco + " 0.00 40.00");
    }

    @Test
    @DisplayName(
            "reintento: un repetido ya asentado vuelve a avisar lo suyo, sin otro asiento; uno en espera no avisa nada")
    void vuelveAAvisar() {
        UUID factura = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "77.00", null));
        volverAAvisar(factura, false);
        assertThat(avisosDe(factura)).isEmpty();

        mes(1, "ABIERTO");
        asentar(Tipo.FACTURA_APROBADA, factura);
        volverAAvisar(factura, false);
        volverAAvisar(factura, true);
        assertThat(avisosDe(factura))
                .containsExactly("nucleo_financiero.asiento_registrado", "nucleo_financiero.asiento_registrado");

        anular(Tipo.FACTURA_APROBADA, factura, enero(6));
        asentar(Tipo.FACTURA_APROBADA, factura);
        volverAAvisar(factura, true);
        assertThat(avisosDe(factura)).filteredOn(a -> a.endsWith("reversado")).hasSize(2);
        assertThat(asientosDe(factura)).hasSize(2);
        assertThat(dsl.fetchOne(
                                """
                                SELECT count(DISTINCT agregado_id) FROM nucleo_financiero.evento_dominio
                                 WHERE payload->>'origenId' = ? AND tipo LIKE '%.asiento_re%'
                                """,
                                factura.toString())
                        .get(0, Integer.class))
                .as("los repetidos nombran los mismos dos asientos")
                .isEqualTo(2);
    }

    @Test
    @DisplayName("cuadre: los dos avisos llevan justo lo que el ERP exige en sus pactos, con la clave que esperan")
    void pactosConElErp() throws IOException {
        mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "77.00", null));
        anular(Tipo.FACTURA_APROBADA, factura, enero(6));
        asentar(Tipo.FACTURA_APROBADA, factura);

        for (String aviso : List.of("registrado", "reversado")) {
            var pacto = new ObjectMapper()
                    .readTree(Path.of(
                                    "..",
                                    "..",
                                    "contratos",
                                    "pactos",
                                    "nucleo-financiero-erp-asiento-" + aviso + ".json")
                            .toFile());
            var emitido = dsl.fetchOne(
                    "SELECT payload::text AS carga, agregado FROM nucleo_financiero.evento_dominio WHERE payload->>'origenId' = ? AND tipo = ?",
                    factura.toString(),
                    pacto.path("tipo").asText());
            assertThat(emitido.get("agregado", String.class))
                    .isEqualTo(pacto.path("agregado").asText());
            var campos = new ArrayList<String>();
            new ObjectMapper()
                    .readTree(emitido.get("carga", String.class))
                    .fieldNames()
                    .forEachRemaining(campos::add);
            var delEjemplo = new ArrayList<String>();
            pacto.path("ejemplo").fieldNames().forEachRemaining(delEjemplo::add);
            assertThat(campos).containsExactlyInAnyOrderElementsOf(delEjemplo);
            pacto.path("consumidorExige").forEach(c -> assertThat(campos).contains(c.asText()));
        }
    }

    private void volverAAvisar(UUID factura, boolean anulacion) {
        enSuTransaccion.executeWithoutResult(
                e -> hechos.volverAAvisar(OrigenAsiento.FACTURA_PROVEEDOR, factura, anulacion, UUID.randomUUID()));
    }

    private static List<String> avisosDe(UUID documento) {
        return dsl.fetch(
                        "SELECT tipo FROM nucleo_financiero.evento_dominio WHERE payload->>'origenId' = ? AND payload->>'origenTipo' = 'FACTURA_PROVEEDOR'",
                        documento.toString())
                .getValues(0, String.class);
    }

    /** Lo que ve la alarma: cuantos esperan en toda la base. */
    private static int enEspera() {
        return dsl.fetchOne(
                        "SELECT coalesce(sum(cuantos), 0)::int FROM aportes.fn_ops_hechos_sin_asentar(0) WHERE motivo = 'EN_ESPERA'")
                .get(0, Integer.class);
    }

    /** El trabajo real llama a los metodos de Spring, que abren transaccion; aca la abre la prueba. */
    private AsentarHechosDelErp conTransaccion() {
        var real = hechos;
        return new AsentarHechosDelErp(datos, null, null, null, null, null, null) {
            @Override
            public void asentar(OrigenAsiento origen, UUID origenId) {
                enSuTransaccion.executeWithoutResult(e -> real.asentar(origen, origenId));
            }

            @Override
            public List<HechosDelErpRepositorio.EnEspera> enEspera(OffsetDateTime desde, UUID id, int tope) {
                return enSuTransaccion.execute(e -> real.enEspera(desde, id, tope));
            }
        };
    }

    @Test
    @DisplayName("cuadre, invalido: sin regla, sin cuenta en esa moneda o con fecha futura no se inventa nada: espera")
    void sinRegla() {
        mes(1, "ABIERTO");
        UUID conImpuesto = UUID.randomUUID();
        recibir(new HechoDelErp(
                Tipo.FACTURA_APROBADA,
                conImpuesto,
                enero(2),
                Map.of("TOTAL", bob("113.00"), "NETO", bob("100.00"), "IMPUESTO", bob("13.00")),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty()));
        quedaEnEspera(Tipo.FACTURA_APROBADA, conImpuesto, "regla");

        UUID venta = UUID.randomUUID();
        recibir(new HechoDelErp(
                Tipo.CUENTA_ABIERTA,
                venta,
                enero(2),
                Map.of("TOTAL", bob("5.00")),
                Optional.of("VENTA_SERVICIO"),
                Optional.empty(),
                Optional.empty(),
                Optional.empty()));
        quedaEnEspera(Tipo.CUENTA_ABIERTA, venta, "POR_COBRAR_VENTA_SERVICIO");

        UUID futura = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, futura, LocalDate.now(Reloj.ZONA).plusDays(1), "5.00", null));
        quedaEnEspera(Tipo.FACTURA_APROBADA, futura, "todavia no llego");
        saldos("0.00", "0.00", "0.00");
    }
}
