package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ComisionDevueltaEvento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeComisionDevuelta;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Periodo;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/**
 * Cada hecho que otro servicio propone al mayor, contra el plan de cuentas que se siembra y la configuracion que se
 * despliega. Las demas pruebas de consumo inventan sus cuentas: por eso ninguna vio que el ingreso por comisiones viajaba
 * con {@code 4.1}, un titulo que la base rechaza (R-CTB-02). Los eventos llevan la forma exacta que arma su productor.
 */
class CU24MatrizContableTest extends BaseDeCU24 {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Path SEMILLAS = Path.of("..", "..", "sql", "60_semillas");

    /** {@code pendiente}: Contabilidad todavia no definio su cuenta; se rechaza entero y no se inventa (97.5.4). */
    private record Hecho(String evento, String origen, String partidas, boolean pendiente) {
        Hecho(String evento, String origen, String partidas) {
            this(evento, origen, partidas, false);
        }
    }

    private static String p(String cuenta, String debe, String haber) {
        return p(cuenta, null, debe, haber);
    }

    private static String p(String cuenta, String codigo, String debe, String haber) {
        return "{\"cuenta\":\"%s\",%s\"debe\":\"%s\",\"haber\":\"%s\",\"moneda\":\"BOB\"}"
                .formatted(cuenta, codigo == null ? "" : "\"cuentaCodigo\":\"" + codigo + "\",", debe, haber);
    }

    private static final List<Hecho> HECHOS = List.of(
            comision("tarifas.comision_devengada", "4.1.01"),
            comision("tarifas.comision_devengada (publicada antes, con el titulo)", "4.1"),
            // entregas: AsientoDeEntrega
            new Hecho(
                    "entregas.desembolso_acreditado",
                    "ENTREGA",
                    p("POZO_GRUPO", "100.00", "0.00") + "," + p("DESEMBOLSO_CONFIRMADO", "0.00", "100.00")),
            new Hecho(
                    "entregas.desembolso_acreditado (repone el fondo)",
                    "ENTREGA",
                    p("POZO_GRUPO", "100.00", "0.00") + "," + p("DESEMBOLSO_CONFIRMADO", "0.00", "90.00") + ","
                            + p("FONDO_DE_GARANTIA", "0.00", "10.00")),
            deduccion("AJUSTE_ACORDADO"),
            deduccion("APORTE_PROPIO_DEL_PERIODO"),
            deduccion("COMISION_PLATAFORMA"),
            deduccion("COSTO_TRANSFERENCIA"),
            deduccion("DEUDA_VENCIDA_PROPIA"),
            deduccion("RECARGO_MORA_PROPIO"),
            deduccion("RETENCION_IMPUESTO"),
            // garantia: AsientosDeLaCobertura, RecargoPorMora, CierreDelCiclo, AsientoDeDevolucionDelFondo
            new Hecho(
                    "garantia.cobertura_aplicada",
                    "COBERTURA",
                    p("FONDO_DEL_GRUPO", "50.00", "0.00") + "," + p("POZO_DEL_GRUPO", "0.00", "50.00") + ","
                            + p("CUENTA_POR_COBRAR_AL_MOROSO", "50.00", "0.00") + ","
                            + p("FONDO_DEL_GRUPO", "0.00", "50.00")),
            new Hecho(
                    "garantia.deuda_abonada",
                    "COBRO_CXC",
                    p("CAJA_CUSTODIA_POR_LIQUIDAR", "50.00", "0.00") + ","
                            + p("CUENTA_POR_COBRAR_AL_MOROSO", "0.00", "50.00")),
            new Hecho(
                    "garantia.recargo_aplicado",
                    "AJUSTE",
                    p("CUENTA_POR_COBRAR_AL_MOROSO", "3.00", "0.00") + "," + p("FONDO_DEL_GRUPO", "0.00", "3.00")),
            new Hecho(
                    "garantia.fondo_cerrado",
                    "AJUSTE",
                    p("FONDO_DEL_GRUPO", "5.00", "0.00") + "," + p("CUENTA_POR_COBRAR_AL_MOROSO", "0.00", "5.00")),
            new Hecho(
                    "garantia.fondo_devuelto",
                    "AJUSTE",
                    p("FONDO_DE_GARANTIA", "40.00", "0.00") + "," + p("SALDO_USUARIOS", "0.00", "40.00")));

    /** tarifas: AsientoDeComision. */
    private static Hecho comision(String evento, String cuentaDeIngreso) {
        return new Hecho(
                evento,
                "COMISION",
                p("COMISIONES_POR_COBRAR", "1.2.01", "11.30", "0.00") + ","
                        + p("INGRESO_COMISIONES", cuentaDeIngreso, "0.00", "10.00") + ","
                        + p("IMPUESTO_POR_PAGAR", "2.2.01", "0.00", "1.30"));
    }

    private static Hecho deduccion(String tipo) {
        return new Hecho(
                "entregas.desembolso_acreditado (" + tipo + ")",
                "ENTREGA",
                p("POZO_GRUPO", "100.00", "0.00") + "," + p("DESEMBOLSO_CONFIRMADO", "0.00", "93.00") + ","
                        + p("DEDUCCION_" + tipo, "0.00", "7.00"),
                true);
    }

    /** El mapeo del {@code application.yml} que se despliega, con sus valores por omision. */
    private static CuentasLogicas configuracionReal() throws IOException {
        var entorno = new StandardEnvironment();
        new YamlPropertySourceLoader()
                .load("aplicacion", new ClassPathResource("application.yml"))
                .forEach(entorno.getPropertySources()::addLast);
        return (logica, moneda) -> Optional.ofNullable(
                        entorno.getProperty("aportaya.contabilidad.cuentas-logicas." + logica + "." + moneda.name()))
                .filter(c -> !c.isBlank());
    }

    @Test
    @DisplayName("todo asiento que propone otro servicio entra al mayor con el plan y la configuracion reales")
    void losHechosDeOtrosServicios() throws IOException {
        var consumo = consumoCon(configuracionReal());
        List<String> rechazados = new ArrayList<>();
        for (Hecho h : HECHOS) {
            String salida = transaccion.execute(t -> {
                t.setRollbackOnly();
                sembrarPlan();
                try {
                    var r = consumo.procesar(new EventoRecibido(
                            UUID.randomUUID(), h.evento().split(" ")[0], UUID.randomUUID(), carga(h)));
                    return r.resultado() + " " + lineas(r.asientoId().orElseThrow());
                } catch (RuntimeException e) {
                    return "RECHAZADO " + causa(e);
                }
            });
            System.out.println("MATRIZ | " + h.evento() + " | " + salida);
            if (h.pendiente()) {
                assertThat(salida).as(h.evento()).contains("no tiene codigo en el plan de cuentas");
            } else if (!salida.startsWith("REGISTRADO")) {
                rechazados.add(h.evento() + ": " + salida);
            }
        }
        assertThat(rechazados).isEmpty();
    }

    @Test
    @DisplayName("la comision devengada dos veces asienta una, y devuelta entera deja en cero cada cuenta")
    void idempotenciaYReversa() throws IOException {
        var consumo = consumoCon(configuracionReal());
        var devolucion = new ConsumoDeComisionDevuelta(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio());
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            sembrarPlan();
            var carga = carga(comision("tarifas.comision_devengada", "4.1.01"));
            UUID devengo =
                    UUID.fromString(carga.path("asiento").path("origenId").asText());
            var evento = new EventoRecibido(UUID.randomUUID(), "tarifas.comision_devengada", UUID.randomUUID(), carga);

            var primera = consumo.procesar(evento);
            assertThat(consumo.procesar(evento).resultado()).isEqualTo(ConsumoDeAsientos.Resultado.DUPLICADO);
            assertThat(asientosDe(devengo)).isEqualTo(1);

            var devuelta = new ComisionDevueltaEvento(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    devengo,
                    new BigDecimal("11.30"),
                    Optional.of(Moneda.BOB),
                    true);
            var reversa = devolucion.procesar(devuelta);
            assertThat(devolucion.procesar(devuelta).resultado())
                    .isEqualTo(ConsumoDeComisionDevuelta.Resultado.DUPLICADO);
            assertThat(asientosDe(devengo)).isEqualTo(2);
            assertThat(dsl.fetchCount(DSL.table(
                            """
                            (SELECT m.cuenta_id FROM nucleo_financiero.movimiento_contable m
                               JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                              WHERE a.origen_id = ? GROUP BY m.cuenta_id HAVING sum(m.debe) <> sum(m.haber)) x
                            """,
                            devengo)))
                    .isZero();
            System.out.println(
                    "MATRIZ | devengo | " + lineas(primera.asientoId().orElseThrow()));
            System.out.println(
                    "MATRIZ | reversa | " + lineas(reversa.asientoId().orElseThrow()));
        });
    }

    @ParameterizedTest(name = "devuelta en {0}: el tablero suma {1}")
    @CsvSource({"11.30, 0.00", "5.65+5.65, 0.00", "5.65, 5.00"})
    @DisplayName("la comision devuelta sale del tablero, se devuelva de una vez o en partes")
    void elTableroRestaLoDevuelto(String partes, String esperado) throws IOException {
        var consumo = consumoCon(configuracionReal());
        var devolucion = new ConsumoDeComisionDevuelta(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio());
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            sembrarPlan();
            BigDecimal antes = comisionesDeHoy();
            var carga = carga(comision("tarifas.comision_devengada", "4.1.01"));
            UUID devengo =
                    UUID.fromString(carga.path("asiento").path("origenId").asText());
            consumo.procesar(
                    new EventoRecibido(UUID.randomUUID(), "tarifas.comision_devengada", UUID.randomUUID(), carga));
            for (String parte : partes.split("\\+")) {
                devolucion.procesar(devuelta(devengo, parte));
            }
            assertThat(comisionesDeHoy().subtract(antes)).isEqualByComparingTo(esperado);
        });
    }

    private static BigDecimal comisionesDeHoy() {
        var hoy = Reloj.delSistema().hoy();
        return new IndicadoresDelMayorRepositorio()
                .ingresosPorComision(dsl, new Periodo(hoy, hoy), Moneda.BOB)
                .total()
                .monto();
    }

    private static ComisionDevueltaEvento devuelta(UUID devengo, String monto) {
        return new ComisionDevueltaEvento(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                devengo,
                new BigDecimal(monto),
                Optional.of(Moneda.BOB),
                monto.equals("11.30"));
    }

    @Test
    @DisplayName("el mismo devengo republicado con otro id de evento no asienta dos veces, ni despues de devolverlo")
    void republicado() throws IOException {
        var consumo = consumoCon(configuracionReal());
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            sembrarPlan();
            var carga = carga(comision("tarifas.comision_devengada", "4.1.01"));
            UUID devengo =
                    UUID.fromString(carga.path("asiento").path("origenId").asText());
            for (int i = 0; i < 2; i++) {
                consumo.procesar(
                        new EventoRecibido(UUID.randomUUID(), "tarifas.comision_devengada", UUID.randomUUID(), carga));
            }
            assertThat(asientosDe(devengo)).isEqualTo(1);
        });
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"4", "1.2", "9.9.99"})
    @DisplayName("un titulo que no es la madre de la cuenta mapeada se rechaza: no se corrige en silencio")
    void tituloAjeno(String codigo) throws IOException {
        rechaza(consumoCon(configuracionReal()), codigo);
    }

    @Test
    @DisplayName("un titulo sin mapeo se rechaza con AP-CU24-02, sin asiento ni marca de consumido")
    void tituloSinMapeo() {
        rechaza(consumoCon((logica, moneda) -> Optional.empty()), "4.1");
    }

    private static void rechaza(ConsumoDeAsientos consumo, String cuentaDeIngreso) {
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            sembrarPlan();
            var carga = carga(comision("tarifas.comision_devengada", cuentaDeIngreso));
            var id = UUID.randomUUID();
            assertThatThrownBy(() -> consumo.procesar(
                            new EventoRecibido(id, "tarifas.comision_devengada", UUID.randomUUID(), carga)))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU24-02"));
            assertThat(asientosDe(UUID.fromString(
                            carga.path("asiento").path("origenId").asText())))
                    .isZero();
            assertThat(dsl.fetchCount(
                            DSL.table("nucleo_financiero.evento_consumido"), DSL.condition("id_evento = ?", id)))
                    .isZero();
        });
    }

    private static ConsumoDeAsientos consumoCon(CuentasLogicas cuentas) {
        return new ConsumoDeAsientos(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio(), cuentas);
    }

    private static void sembrarPlan() {
        dsl.connection(c -> {
            try (var st = c.createStatement()) {
                st.execute(Files.readString(SEMILLAS.resolve("01-plan-de-cuentas.sql"), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static int asientosDe(UUID origen) {
        return dsl.fetchCount(DSL.table("nucleo_financiero.asiento_contable"), DSL.condition("origen_id = ?", origen));
    }

    private static String lineas(UUID asiento) {
        return dsl.fetchOne(
                        """
                        SELECT string_agg(c.codigo || CASE WHEN m.debe > 0 THEN ' D ' || m.debe ELSE ' H ' || m.haber END, ' / ' ORDER BY m.debe DESC, c.codigo)
                               || ' · debe=' || sum(m.debe) || ' haber=' || sum(m.haber)
                          FROM nucleo_financiero.movimiento_contable m JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE m.asiento_id = ?
                        """,
                        asiento)
                .get(0, String.class);
    }

    private static JsonNode carga(Hecho h) {
        try {
            return JSON.readTree("{\"asiento\":{\"origenTipo\":\"%s\",\"origenId\":\"%s\",\"partidas\":[%s]}}"
                    .formatted(h.origen(), UUID.randomUUID(), h.partidas()));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String causa(Throwable e) {
        Throwable raiz = e;
        while (raiz.getCause() != null) {
            raiz = raiz.getCause();
        }
        return raiz.getMessage().lines().findFirst().orElse("");
    }
}
