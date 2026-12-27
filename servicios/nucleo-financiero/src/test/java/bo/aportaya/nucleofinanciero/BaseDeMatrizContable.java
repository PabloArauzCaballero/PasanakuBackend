package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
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
import java.util.Optional;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/** El plan de cuentas que se siembra y la configuracion que se despliega, para probar contra lo real y no contra cuentas inventadas. */
abstract class BaseDeMatrizContable extends BaseDeCU24 {

    protected static final ObjectMapper JSON = new ObjectMapper();

    protected static final Path SEMILLAS = Path.of("..", "..", "sql", "60_semillas");

    /** {@code pendiente}: Contabilidad todavia no definio su cuenta; se rechaza entero y no se inventa (97.5.4). */
    protected record Hecho(String evento, String origen, String partidas, boolean pendiente) {
        Hecho(String evento, String origen, String partidas) {
            this(evento, origen, partidas, false);
        }
    }

    protected static String p(String cuenta, String debe, String haber) {
        return p(cuenta, null, debe, haber);
    }

    protected static String p(String cuenta, String codigo, String debe, String haber) {
        return "{\"cuenta\":\"%s\",%s\"debe\":\"%s\",\"haber\":\"%s\",\"moneda\":\"BOB\"}"
                .formatted(cuenta, codigo == null ? "" : "\"cuentaCodigo\":\"" + codigo + "\",", debe, haber);
    }

    /** tarifas: AsientoDeComision. */
    protected static Hecho comision(String evento, String cuentaDeIngreso) {
        return new Hecho(
                evento,
                "COMISION",
                p("COMISIONES_POR_COBRAR", "1.2.01", "11.30", "0.00") + ","
                        + p("INGRESO_COMISIONES", cuentaDeIngreso, "0.00", "10.00") + ","
                        + p("IMPUESTO_POR_PAGAR", "2.2.01", "0.00", "1.30"));
    }

    /** El mapeo del {@code application.yml} que se despliega, con sus valores por omision. */
    protected static CuentasLogicas configuracionReal() throws IOException {
        var entorno = new StandardEnvironment();
        new YamlPropertySourceLoader()
                .load("aplicacion", new ClassPathResource("application.yml"))
                .forEach(entorno.getPropertySources()::addLast);
        return (logica, moneda) -> Optional.ofNullable(
                        entorno.getProperty("aportaya.contabilidad.cuentas-logicas." + logica + "." + moneda.name()))
                .filter(c -> !c.isBlank());
    }

    protected static ConsumoDeAsientos consumoCon(CuentasLogicas cuentas) {
        return new ConsumoDeAsientos(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio(), cuentas);
    }

    /**
     * La semilla no pisa una cuenta que otra prueba de la misma base ya creo, y esas nacen sin madre. Sin el vinculo, la
     * traduccion del titulo 4.1 a la cuenta mapeada no ocurre y el resultado dependeria del orden de las clases.
     */
    protected static void sembrarPlan() {
        dsl.connection(c -> {
            try (var st = c.createStatement()) {
                st.execute(Files.readString(SEMILLAS.resolve("01-plan-de-cuentas.sql"), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
        dsl.execute(
                """
                UPDATE nucleo_financiero.cuenta_contable h SET cuenta_padre_id = m.id
                  FROM nucleo_financiero.cuenta_contable m
                 WHERE h.codigo = '4.1.01' AND m.codigo = '4.1' AND h.cuenta_padre_id IS NULL
                """);
    }

    protected static int asientosDe(UUID origen) {
        return dsl.fetchCount(DSL.table("nucleo_financiero.asiento_contable"), DSL.condition("origen_id = ?", origen));
    }

    protected static String lineas(UUID asiento) {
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

    protected static JsonNode carga(Hecho h) {
        try {
            return JSON.readTree("{\"asiento\":{\"origenTipo\":\"%s\",\"origenId\":\"%s\",\"partidas\":[%s]}}"
                    .formatted(h.origen(), UUID.randomUUID(), h.partidas()));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
