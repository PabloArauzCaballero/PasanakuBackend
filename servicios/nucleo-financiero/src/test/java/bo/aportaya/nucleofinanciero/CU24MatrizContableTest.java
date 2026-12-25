package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/**
 * Cada hecho que otro servicio propone al mayor, contra el plan de cuentas que se siembra y la configuracion que se
 * despliega. Las demas pruebas de consumo inventan sus cuentas: por eso ninguna vio que el ingreso por comisiones viaja
 * con {@code 4.1}, un titulo que la base rechaza (R-CTB-02). Los eventos llevan la forma exacta que arma su productor.
 */
class CU24MatrizContableTest extends BaseDeCU24 {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Path SEMILLAS = Path.of("..", "..", "sql", "60_semillas");

    private record Hecho(String evento, String origen, String partidas) {}

    private static String p(String cuenta, String debe, String haber) {
        return p(cuenta, null, debe, haber);
    }

    private static String p(String cuenta, String codigo, String debe, String haber) {
        return "{\"cuenta\":\"%s\",%s\"debe\":\"%s\",\"haber\":\"%s\",\"moneda\":\"BOB\"}"
                .formatted(cuenta, codigo == null ? "" : "\"cuentaCodigo\":\"" + codigo + "\",", debe, haber);
    }

    private static final List<Hecho> HECHOS = List.of(
            // tarifas: AsientoDeComision
            new Hecho(
                    "tarifas.comision_devengada",
                    "COMISION",
                    p("COMISIONES_POR_COBRAR", "1.2.01", "11.30", "0.00") + ","
                            + p("INGRESO_COMISIONES", "4.1", "0.00", "10.00") + ","
                            + p("IMPUESTO_POR_PAGAR", "2.2.01", "0.00", "1.30")),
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

    private static Hecho deduccion(String tipo) {
        return new Hecho(
                "entregas.desembolso_acreditado (" + tipo + ")",
                "ENTREGA",
                p("POZO_GRUPO", "100.00", "0.00") + "," + p("DESEMBOLSO_CONFIRMADO", "0.00", "93.00") + ","
                        + p("DEDUCCION_" + tipo, "0.00", "7.00"));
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
        var consumo = new ConsumoDeAsientos(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio(), configuracionReal());
        String plan = Files.readString(SEMILLAS.resolve("01-plan-de-cuentas.sql"), StandardCharsets.UTF_8);
        List<String> rechazados = new ArrayList<>();
        for (Hecho h : HECHOS) {
            String salida = transaccion.execute(t -> {
                t.setRollbackOnly();
                dsl.connection(c -> {
                    try (var st = c.createStatement()) {
                        st.execute(plan);
                    }
                });
                try {
                    var r = consumo.procesar(
                            new EventoRecibido(UUID.randomUUID(), h.evento().split(" ")[0], UUID.randomUUID(), carga(h)));
                    return r.resultado() + " " + lineas(r.asientoId().orElseThrow());
                } catch (RuntimeException e) {
                    return "RECHAZADO " + causa(e);
                }
            });
            System.out.println("MATRIZ | " + h.evento() + " | " + salida);
            if (!salida.startsWith("REGISTRADO")) {
                rechazados.add(h.evento() + ": " + salida);
            }
        }
        assertThat(rechazados).isEmpty();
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
