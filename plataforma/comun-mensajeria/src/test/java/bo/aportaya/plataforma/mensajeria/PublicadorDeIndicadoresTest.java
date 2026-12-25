package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PublicadorDeIndicadoresTest {

    private static final UUID CORRELACION = UUID.randomUUID();

    private static Indicador cargado(String monto, long casos) {
        return Indicador.publicar(
                new Definicion("SALDO_CARGADO", Unidad.DINERO, 0, false),
                Medicion.de(Dinero.de(monto, Moneda.BOB), casos),
                null);
    }

    private static Calculado de(Indicador indicador, String nombre) {
        return Calculado.reconstruible(indicador, nombre)
                .con(new PersonasDetras(6, List.of("2026-09-03"), 5, false, false));
    }

    @Test
    @DisplayName(
            "correcto: un indicador con valor se emite como <modulo>.indicador_calculado, con la moneda como unidad")
    void emite() {
        var e = PublicadorDeIndicadores.evento(
                        "nucleo_financiero", de(cargado("1500.00", 3), "Saldo cargado"), "2026-10", true, CORRELACION)
                .orElseThrow();

        assertThat(e.tipo()).isEqualTo("nucleo_financiero.indicador_calculado");
        assertThat(e.carga())
                .containsEntry("codigo", "SALDO_CARGADO")
                .containsEntry("valor", "1500.00")
                .containsEntry("unidad", "BOB")
                .containsEntry("periodo", "2026-10")
                .containsEntry("casos", 3L)
                .containsEntry("provisorio", true)
                .containsEntry("dimension", "GLOBAL");
    }

    @Test
    @DisplayName("límite: el mismo código y período dan el mismo agregado (un recálculo pisa, no duplica)")
    void agregadoDeterminista() {
        var a = PublicadorDeIndicadores.evento("x_y", de(cargado("1.00", 1), "N"), "2026", false, CORRELACION)
                .orElseThrow();
        var b = PublicadorDeIndicadores.evento("x_y", de(cargado("9.00", 4), "N"), "2026", false, CORRELACION)
                .orElseThrow();
        var otroPeriodo = PublicadorDeIndicadores.evento("x_y", de(cargado("9.00", 4), "N"), "2025", false, CORRELACION)
                .orElseThrow();

        assertThat(a.agregadoId()).isEqualTo(b.agregadoId()).isNotEqualTo(otroPeriodo.agregadoId());
    }

    @Test
    @DisplayName("límite: sin datos no se emite nada — nunca un cero")
    void sinDatosNoEmite() {
        assertThat(PublicadorDeIndicadores.evento("x_y", de(cargado("0.00", 0), "N"), "2026-10-15", true, CORRELACION))
                .isEmpty();
    }

    @Test
    @DisplayName("límite: cada unidad tiene su nombre de 15 caracteres o menos")
    void unidades() {
        for (Unidad u : Unidad.values()) {
            var d = new Definicion("X", u, 0, true);
            var m = u == Unidad.DINERO
                    ? Medicion.de(Dinero.de("1.00", Moneda.USD), 1)
                    : u == Unidad.PORCENTAJE || u == Unidad.RAZON ? Medicion.tasa(1, 2) : Medicion.conteo(1);
            assertThat(PublicadorDeIndicadores.unidad(Indicador.publicar(d, m, null)))
                    .hasSizeLessThanOrEqualTo(15);
        }
    }

    @Test
    @DisplayName("inválido: período fuera de AAAA[-MM[-DD]] o nombre vacío/largo se rechazan")
    void rechazos() {
        assertThatThrownBy(() -> PublicadorDeIndicadores.evento(
                        "x_y", de(cargado("1.00", 1), "N"), "2026/10", true, CORRELACION))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        PublicadorDeIndicadores.evento("x_y", de(cargado("1.00", 1), ""), "2026", true, CORRELACION))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PublicadorDeIndicadores.evento(
                        "x_y", de(cargado("1.00", 1), "n".repeat(81)), "2026", true, CORRELACION))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        PublicadorDeIndicadores.evento("x_y", de(cargado("1.00", 1), null), "2026", true, CORRELACION))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        PublicadorDeIndicadores.evento("x_y", de(cargado("1.00", 1), "N"), null, true, CORRELACION))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("sin valor: se emite el motivo por otro tipo de evento, sin ningún número, con el mismo agregado")
    void sinValorEmiteElMotivo() {
        var e = PublicadorDeIndicadores.eventoSinValor("x_y", cargado("0.00", 0), "2026-10-15", true, CORRELACION);

        assertThat(e.tipo()).isEqualTo("x_y.indicador_sin_valor");
        assertThat(e.carga())
                .containsOnly(
                        entry("codigo", "SALDO_CARGADO"),
                        entry("periodo", "2026-10-15"),
                        entry("motivo", "SIN_DATOS"),
                        entry("reconstruible", true),
                        entry("unidad", "BOB"));
        assertThat(e.agregadoId())
                .isEqualTo(PublicadorDeIndicadores.evento(
                                "x_y", de(cargado("1.00", 1), "N"), "2026-10-15", false, CORRELACION)
                        .orElseThrow()
                        .agregadoId());
    }

    @Test
    @DisplayName(
            "pacto con auditoria · productor: el evento trae TODOS los campos del pacto con los valores del ejemplo")
    void cumpleElPactoConAuditoria() throws IOException {
        JsonNode pacto = pacto();
        JsonNode ejemplo = pacto.path("ejemplo");
        var e = PublicadorDeIndicadores.evento(
                        "nucleo_financiero", de(cargado("1500.00", 6), "Saldo cargado"), "2026-09", false, CORRELACION)
                .orElseThrow();

        pacto.path("campos").fieldNames().forEachRemaining(c -> assertThat(e.carga())
                .containsKey(c));
        for (String campo : List.of("codigo", "nombre", "valor", "unidad", "periodo", "dimension")) {
            assertThat(String.valueOf(e.carga().get(campo)))
                    .isEqualTo(ejemplo.path(campo).asText());
        }
        assertThat(((Number) e.carga().get("casos")).longValue())
                .isEqualTo(ejemplo.path("casos").asLong());
        assertThat(e.carga()).containsEntry("provisorio", false);
        assertThat(new ObjectMapper().valueToTree(e.carga()).<JsonNode>path("partesOcultas"))
                .isEqualTo(ejemplo.path("partesOcultas"));
        assertThat(e.tipo()).endsWith(".indicador_calculado");
    }

    private static JsonNode pacto() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        String archivo = "contratos/pactos/servicios-auditoria-indicador-calculado.json";
        while (raiz != null && !Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        return new ObjectMapper().readTree(Files.readString(raiz.resolve(archivo), StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("sin personas contadas no viaja ninguna cantidad inventada: el campo no está")
    void sinPersonas() {
        var e = PublicadorDeIndicadores.evento(
                        "x_y", new Calculado(cargado("1.00", 1), "N"), "2026", false, CORRELACION)
                .orElseThrow();

        assertThat(e.carga())
                .doesNotContainKeys("personas", "partesOcultas", "personasEnPartesOcultas", "esSaldo", "deImportes");
    }
}
