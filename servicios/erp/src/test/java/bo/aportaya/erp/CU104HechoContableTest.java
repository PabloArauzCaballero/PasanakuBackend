package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCobro;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-104 · la cuenta y su cobro informan al libro en su misma transaccion (ADR-096, pacto v2). Con el rol del servicio. */
class CU104HechoContableTest extends BaseDeErp {

    private static final ObjectMapper JSON = new ObjectMapper();
    private ContextoSesion abre;
    private ContextoSesion cobra;

    @BeforeEach
    void personas() {
        abre = contextoDe(fixtura.usuario());
        cobra = contextoDe(fixtura.usuario());
    }

    private static JsonNode pacto() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return JSON.readTree(
                Files.readString(raiz.resolve("contratos/pactos/erp-nucleo-financiero-hecho-contable.json")));
    }

    private List<JsonNode> hechosDe(UUID origenId) throws IOException {
        List<JsonNode> hechos = new ArrayList<>();
        for (var fila : dslFixtura.fetch(
                "SELECT payload::text FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable' AND agregado_id = ?",
                origenId)) {
            hechos.add(JSON.readTree(fila.get(0, String.class)));
        }
        return hechos;
    }

    private UUID abrir(String origenTipo, UUID origenId) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            return cobroCU.abrir(
                    new EntradaCuenta(
                            origenTipo,
                            origenId,
                            null,
                            new BigDecimal("125.50"),
                            "BOB",
                            LocalDate.now().plusDays(30)),
                    abre);
        });
    }

    private UUID cobrar(UUID cuenta, String monto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            return cobroCU.cobrar(
                            new EntradaCobro(cuenta, new BigDecimal(monto), "TRANSFERENCIA", UUID.randomUUID()), cobra)
                    .cobroId();
        });
    }

    @Test
    @DisplayName(
            "cuadre · abrir y cobrar informan un hecho cada uno, con el pacto, el importe y de que documento viene")
    void abrirYCobrar() throws IOException {
        UUID origen = UUID.randomUUID();
        UUID cuenta = abrir("VENTA_SERVICIO", origen);
        UUID uno = cobrar(cuenta, "100.00");
        UUID dos = cobrar(cuenta, "25.50");

        var esperado = pacto();
        for (var caso : List.of(
                List.of(cuenta, "CUENTA_ABIERTA", "125.50"),
                List.of(uno, "COBRO_REGISTRADO", "100.00"),
                List.of(dos, "COBRO_REGISTRADO", "25.50"))) {
            assertThat(hechosDe((UUID) caso.get(0))).singleElement().satisfies(h -> {
                assertThat(h.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> esperado.get(
                                "ejemploDeCobro")
                        .fieldNames());
                assertThat(h.path("hecho").asText()).isEqualTo(caso.get(1));
                assertThat(h.path("origenTipo").asText())
                        .isEqualTo(esperado.at("/hechos/" + caso.get(1)).asText());
                assertThat(h.at("/conceptos/TOTAL").isTextual()).isTrue();
                assertThat(h.at("/conceptos/TOTAL").asText()).isEqualTo(caso.get(2));
                assertThat(h.path("documentoTipo").asText()).isEqualTo("VENTA_SERVICIO");
                assertThat(h.path("documentoId").asText()).isEqualTo(origen.toString());
                assertThat(h.path("fecha").asText())
                        .isEqualTo(LocalDate.now(Reloj.ZONA).toString());
            });
        }
    }

    @Test
    @DisplayName("rechaza · un cobro que no entra no informa nada")
    void cobroRechazado() {
        UUID cuenta = abrir("OTRO", UUID.randomUUID());
        int antes = contar("SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable'");
        assertThatThrownBy(() -> cobrar(cuenta, "125.51")).hasMessageContaining("excede");
        assertThat(contar("SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable'"))
                .isEqualTo(antes);
    }

    @Test
    @DisplayName("rechaza por R-CTB-53 · el mismo hecho del mismo documento no se informa dos veces")
    void dosVeces() {
        UUID cuenta = abrir("OTRO", UUID.randomUUID());
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.evento_dominio
                        SELECT (jsonb_populate_record(e, jsonb_build_object('id', gen_random_uuid()))).*
                          FROM erp.evento_dominio e WHERE e.tipo = 'erp.hecho_contable' AND e.agregado_id = ?
                        """,
                        cuenta))
                .contains("uq_evento_dominio_hecho_contable");
    }
}
