package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU98AvisosDeUmbral;
import bo.aportaya.auditoria.aplicacion.CU98AvisosDeUmbral.Pedido;
import bo.aportaya.auditoria.aplicacion.EvaluarUmbrales;
import bo.aportaya.auditoria.aplicacion.MargenMinimo;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores;
import bo.aportaya.auditoria.dominio.Umbral;
import bo.aportaya.auditoria.infraestructura.AvisoDeUmbralRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorGuardadoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorPublicadoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio;
import bo.aportaya.auditoria.infraestructura.TableroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-98 · el umbral propio (D4): como maximo un aviso por persona, indicador y dia, y solo de lo publicado. */
class CUAvisosDeUmbralTest extends BaseDeRegistroDeIndicadores {

    private static final Set<String> RIESGOS = Set.of("Riesgos");
    private static final Instant HOY = Instant.parse("2026-12-01T12:00:00Z");
    private static final Instant MANANA = Instant.parse("2026-12-02T12:00:00Z");
    private static final ObjectMapper JSON = new ObjectMapper();

    private String codigo;
    private UUID persona;

    @BeforeEach
    void indicador() {
        codigo = codigoNuevo();
        fixtura.definicion(codigo, "RIESGO", "MENOR_ES_MEJOR", 0, "v1");
        persona = fixtura.usuario();
    }

    @Test
    @DisplayName("dos cruces el mismo dia dan un solo aviso, con su evento y sin valores")
    void unoPorDia() throws IOException {
        configurar(codigo, "SOBRE", "10", true);

        llega(HOY, codigo, "11", "2026-10", true);
        llega(HOY, codigo, "12", "2026-11", true);

        assertThat(avisos(codigo)).isEqualTo(1);
        List<JsonNode> eventos = eventos(codigo);
        assertThat(eventos).hasSize(1);
        JsonNode pacto = JSON.readTree(
                Files.readString(raiz().resolve("contratos/pactos/auditoria-notificaciones-umbral-cruzado.json")));
        assertThat(campos(eventos.getFirst())).containsExactlyInAnyOrderElementsOf(campos(pacto.get("campos")));
        assertThat(eventos.getFirst().get("personaId").asText()).isEqualTo(persona.toString());
        assertThat(mios().getFirst().ultimoAviso())
                .hasValueSatisfying(a -> assertThat(a.periodo()).isEqualTo("2026-10"));
    }

    @Test
    @DisplayName("al dia siguiente avisa por un valor nuevo y no repite el que ya aviso")
    void alDiaSiguiente() {
        configurar(codigo, "SOBRE", "10", true);
        llega(HOY, codigo, "11", "2026-10", true);

        llega(MANANA, codigo, "11", "2026-10", true);
        assertThat(avisos(codigo)).isEqualTo(1);

        llega(MANANA, codigo, "12", "2026-11", true);
        assertThat(avisos(codigo)).isEqualTo(2);
    }

    @Test
    @DisplayName("no avisa en el borde, hacia el otro lado, apagado ni por un periodo que no es un mes")
    void noCruza() {
        configurar(codigo, "SOBRE", "10", true);
        llega(HOY, codigo, "10", "2026-10", true);
        llega(HOY, codigo, "99", "2026-10-15", true);
        configurar(codigo, "BAJO", "10", true);
        llega(HOY, codigo, "11", "2026-11", true);
        configurar(codigo, "SOBRE", "1", false);
        llega(HOY, codigo, "50", "2026-11", true);

        assertThat(avisos(codigo)).isZero();
        assertThat(mios()).hasSize(1);
    }

    @Test
    @DisplayName("un valor que las areas todavia no ven no avisa")
    void loNoPublicadoNoAvisa() {
        String sensible = codigoNuevo();
        fixtura.definicion(sensible, "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
        configurar(sensible, "SOBRE", "1", true);

        // Calculado el dia en que cierra: el mes todavia se recalcula y no esta publicado.
        llega(HOY, sensible, "50", "2026-11", true);

        assertThat(avisos(sensible)).isZero();
        assertThat(eventos(sensible)).isEmpty();
    }

    @Test
    @DisplayName("rechaza un umbral sobre un indicador de otra area, y nadie ve los de otra persona")
    void propioYVisible() {
        assertThatThrownBy(() -> en(() -> umbrales()
                        .configurar(
                                new Pedido(codigo, "BOB", Umbral.Sentido.SOBRE, BigDecimal.ONE, true),
                                de(persona),
                                Set.of("Comercial"))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU98-09"));
        configurar(codigo, "SOBRE", "10", true);
        configurar(codigo, "SOBRE", "20", true);

        assertThat(mios()).singleElement().satisfies(u -> assertThat(u.valor()).isEqualByComparingTo("20"));
        assertThat(en(() -> umbrales().listar(de(fixtura.usuario()), 1, 50)).items())
                .isEmpty();
    }

    @Test
    @DisplayName("límite: quien perdio el area ve su aviso y lo apaga, pero no lo cambia ni lo vuelve a encender")
    void sinAreaSoloApaga() {
        configurar(codigo, "SOBRE", "10", true);
        var comercial = Set.of("Comercial");

        en(() -> umbrales()
                .configurar(
                        new Pedido(codigo, "BOB", Umbral.Sentido.BAJO, BigDecimal.ONE, false), de(persona), comercial));

        assertThat(mios()).singleElement().satisfies(u -> {
            assertThat(u.activo()).isFalse();
            assertThat(u.valor()).isEqualByComparingTo("10");
        });
        assertThatThrownBy(() -> en(() -> umbrales()
                        .configurar(
                                new Pedido(codigo, "BOB", Umbral.Sentido.SOBRE, BigDecimal.ONE, true),
                                de(persona),
                                comercial)))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    private void llega(Instant cuando, String cual, String valor, String periodo, boolean reconstruible) {
        var registro = new RegistroDeIndicadores(
                new Datos(dsl),
                new IndicadorGuardadoRepositorio(),
                new IndicadorSinValorRepositorio(),
                new IndicadorPublicadoRepositorio(),
                new MargenMinimo(new BigDecimal("25")),
                new EvaluarUmbrales(
                        new AvisoDeUmbralRepositorio(),
                        new IndicadorRepositorio(),
                        new TableroRepositorio(),
                        new Outbox("auditoria"),
                        Reloj.fijo(cuando),
                        Set.of("AUDITOR_INTERNO")),
                Reloj.fijo(cuando),
                new bo.aportaya.auditoria.infraestructura.IndicadorEnCursoRepositorio());
        transaccion.executeWithoutResult(
                t -> registro.registrar(calculado(cual, valor, "BOB", periodo, 6, reconstruible)));
    }

    private void configurar(String cual, String sentido, String umbral, boolean activo) {
        en(() -> umbrales()
                .configurar(
                        new Pedido(cual, "BOB", Umbral.Sentido.valueOf(sentido), new BigDecimal(umbral), activo),
                        de(persona),
                        RIESGOS));
    }

    private List<Umbral> mios() {
        return en(() -> umbrales().listar(de(persona), 1, 50)).items();
    }

    private static CU98AvisosDeUmbral umbrales() {
        return new CU98AvisosDeUmbral(
                new Datos(dsl), new AvisoDeUmbralRepositorio(), new TableroRepositorio(), Reloj.delSistema());
    }

    private int avisos(String cual) {
        return ((Number) dslFixtura
                        .fetchOne(
                                """
                                SELECT count(*) FROM auditoria.aviso_emitido e
                                  JOIN auditoria.aviso_de_umbral a ON a.id = e.aviso_de_umbral_id
                                 WHERE a.codigo = ?
                                """,
                                cual)
                        .get(0))
                .intValue();
    }

    private List<JsonNode> eventos(String cual) {
        List<JsonNode> cargas = new ArrayList<>();
        dslFixtura
                .fetch(
                        """
                SELECT payload::text FROM auditoria.evento_dominio WHERE tipo = 'auditoria.umbral_cruzado' AND
                payload->>'codigo' = ?""",
                        cual)
                .forEach(f -> {
                    try {
                        cargas.add(JSON.readTree(f.get(0, String.class)));
                    } catch (JsonProcessingException ilegible) {
                        throw new IllegalStateException(ilegible);
                    }
                });
        return cargas;
    }

    private static List<String> campos(JsonNode nodo) {
        List<String> nombres = new ArrayList<>();
        nodo.fieldNames().forEachRemaining(nombres::add);
        return nombres;
    }

    private static Path raiz() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("contratos/pactos"))) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new IllegalStateException("no se encontro contratos/pactos");
        }
        return dir;
    }

    private static ContextoSesion de(UUID quien) {
        return ContextoSesion.de(
                quien, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private static <T> T en(Supplier<T> que) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return que.get();
        });
    }
}
