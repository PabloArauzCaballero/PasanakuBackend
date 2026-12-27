package bo.aportaya.nucleofinanciero.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarHechosDelErp;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio.Anulacion;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** La mitad consumidora de los dos pactos con el ERP: el ejemplo del pacto se lee, y lo que el pacto no admite se rechaza. */
class ConsumidorDeHechosDelErpKafkaTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final AsentarHechosDelErp hechos = mock(AsentarHechosDelErp.class);
    private final ConsumidorDeHechosDelErpKafka consumidor = new ConsumidorDeHechosDelErpKafka(hechos);

    private static JsonNode pacto(String nombre) throws IOException {
        return JSON.readTree(
                Path.of("..", "..", "contratos", "pactos", nombre + ".json").toFile());
    }

    private static ConsumerRecord<String, String> registro(JsonNode pacto, JsonNode carga) {
        var r = new ConsumerRecord<>(pacto.path("topico").asText(), 0, 0L, "clave", carga.toString());
        r.headers().add("type", pacto.path("tipo").asText().getBytes(StandardCharsets.UTF_8));
        for (String c : new String[] {"event_id", "correlation_id"}) {
            r.headers().add(c, UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("pacto: el ejemplo del hecho se guarda y se asienta")
    void hecho() throws IOException {
        var pacto = pacto("erp-nucleo-financiero-hecho-contable");
        consumidor.alRecibir(registro(pacto, pacto.path("ejemplo")));

        var recibido = org.mockito.ArgumentCaptor.forClass(HechoDelErp.class);
        verify(hechos).recibir(recibido.capture(), any(), any());
        assertThat(recibido.getValue().tipo()).isEqualTo(HechoDelErp.Tipo.FACTURA_APROBADA);
        assertThat(recibido.getValue().total().monto()).isEqualByComparingTo("1250.50");
        assertThat(recibido.getValue().fecha()).isEqualTo(LocalDate.of(2026, 12, 25));
        verify(hechos).asentar(eq(OrigenAsiento.FACTURA_PROVEEDOR), any());
    }

    @Test
    @DisplayName(
            "pacto: los hechos y sus origenes son los mismos de los dos lados, y el ejemplo del cobro dice de que es")
    void hechosDelPacto() throws IOException {
        var pacto = pacto("erp-nucleo-financiero-hecho-contable");
        var delPacto = new java.util.TreeMap<String, String>();
        pacto.path("hechos")
                .properties()
                .forEach(h -> delPacto.put(h.getKey(), h.getValue().asText()));
        var nuestros = new java.util.TreeMap<String, String>();
        for (var t : HechoDelErp.Tipo.values()) {
            nuestros.put(t.name(), t.origen().name());
        }
        assertThat(nuestros).isEqualTo(delPacto);

        var cobro = ConsumidorDeHechosDelErpKafka.hecho(pacto.path("ejemploDeCobro"));
        assertThat(cobro.regla()).contains(new HechoDelErp.Regla("BANCO_PROPIO", "POR_COBRAR_FACTURA_PUBLICIDAD"));
        assertThat(cobro.cuentaGastoId()).isEmpty();
    }

    @Test
    @DisplayName("limite: solo un repetido vuelve a avisar; uno nuevo ya avisa al asentarse")
    void repetido() throws IOException {
        var alta = pacto("erp-nucleo-financiero-hecho-contable");
        var baja = pacto("erp-nucleo-financiero-hecho-contable-anulado");
        when(hechos.recibir(any(HechoDelErp.class), any(), any())).thenReturn(true, false);
        when(hechos.recibir(any(Anulacion.class), any(), any())).thenReturn(false);

        consumidor.alRecibir(registro(alta, alta.path("ejemplo")));
        verify(hechos, never()).volverAAvisar(any(), any(), anyBoolean(), any());

        consumidor.alRecibir(registro(alta, alta.path("ejemplo")));
        verify(hechos).volverAAvisar(eq(OrigenAsiento.FACTURA_PROVEEDOR), any(), eq(false), any());
        consumidor.alRecibir(registro(baja, baja.path("ejemplo")));
        verify(hechos).volverAAvisar(eq(OrigenAsiento.PAGO_PROVEEDOR), any(), eq(true), any());
    }

    @Test
    @DisplayName("pacto: el ejemplo de la anulacion se guarda y se asienta")
    void anulacion() throws IOException {
        var pacto = pacto("erp-nucleo-financiero-hecho-contable-anulado");
        consumidor.alRecibir(registro(pacto, pacto.path("ejemplo")));

        verify(hechos).recibir(any(Anulacion.class), any(), any());
        verify(hechos).asentar(eq(OrigenAsiento.PAGO_PROVEEDOR), any());
    }

    @Test
    @DisplayName("limite: uno valido que todavia no se puede asentar no va a la cola muerta; un fallo inesperado, si")
    void enEspera() throws IOException {
        var pacto = pacto("erp-nucleo-financiero-hecho-contable");
        doThrow(new ErrorDeNegocio(CodigoError.de(24, 10), "en espera"))
                .doThrow(new IllegalStateException("base caida"))
                .when(hechos)
                .asentar(any(), any());

        assertThatCode(() -> consumidor.alRecibir(registro(pacto, pacto.path("ejemplo"))))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> consumidor.alRecibir(registro(pacto, pacto.path("ejemplo"))))
                .isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest(name = "invalido: {0} = {1} va directo a la cola muerta")
    @CsvSource({
        "hecho, FACTURA_INVENTADA",
        "origenTipo, PAGO_PROVEEDOR",
        "origenId, no-es-un-id",
        "fecha, 25/12/2026",
        "fecha, 2026-02-30",
        "moneda, EUR",
        "moneda, ''",
        "documentoTipo, con espacio",
        "cuentaGastoId, 5.3.02"
    })
    void invalido(String campo, String valor) throws IOException {
        var pacto = pacto("erp-nucleo-financiero-hecho-contable");
        ObjectNode carga = pacto.path("ejemplo").deepCopy();
        carga.put(campo, valor);
        rechaza(pacto, carga);
    }

    @ParameterizedTest(name = "invalido: conceptos {0} va directo a la cola muerta")
    @CsvSource(
            delimiter = '|',
            value = {
                "{}",
                "{\"TOTAL\":10}",
                "{\"TOTAL\":\"10.001\"}",
                "{\"TOTAL\":\"0.00\"}",
                "{\"TOTAL\":\"-1.00\"}",
                "{\"NETO\":\"1.00\"}",
                "{\"TOTAL\":\"10.00\",\"NETO\":\"9.99\"}"
            })
    void importesInvalidos(String conceptos) throws IOException {
        var pacto = pacto("erp-nucleo-financiero-hecho-contable");
        ObjectNode carga = pacto.path("ejemplo").deepCopy();
        carga.set("conceptos", JSON.readTree(conceptos));
        rechaza(pacto, carga);
    }

    private void rechaza(JsonNode pacto, JsonNode carga) {
        assertThatThrownBy(() -> consumidor.alRecibir(registro(pacto, carga)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(hechos);
    }
}
