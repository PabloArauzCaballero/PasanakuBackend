package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AdaptadoresConectados;
import bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores;
import bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores.Fila;
import bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores.Operacion;
import bo.aportaya.notificaciones.aplicacion.MedicionDeProveedores;
import bo.aportaya.notificaciones.dominio.AdaptadorEnUso;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.EncendidoPor;
import bo.aportaya.notificaciones.infraestructura.CambioDeProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.MetricasDeProveedores;
import bo.aportaya.notificaciones.trabajos.MedicionPeriodicaDeMensajeria;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * E6 · Lo que Sistemas ve de cada proveedor: base real y un doble HTTP de Prometheus en sus tres niveles (contesta, no
 * midió nada, caído). La regla que se cuida: sin medición no es cero.
 */
class CU83OperacionDeProveedoresTest extends BaseDeNotificaciones {

    /** El código bajo prueba entra con el rol de producción (ADR-093); {@code dslFixtura} siembra y mira como dueño. */
    private static final DataSource SERVICIO = ComoElServicio.conRol("svc_notificaciones");

    private static final DSLContext DSL_SERVICIO =
            DSL.using(new TransactionAwareDataSourceProxy(SERVICIO), SQLDialect.POSTGRES);
    private static final TransactionTemplate COMO_SERVICIO =
            new TransactionTemplate(new DataSourceTransactionManager(SERVICIO));

    private HttpServer prometheus;

    @AfterEach
    void limpiar() {
        if (prometheus != null) {
            prometheus.stop(0);
        }
        dslFixtura.execute(
                """
                DELETE FROM notificaciones.proveedor_mensajeria
                 WHERE codigo LIKE 'OPE!_%' ESCAPE '!' OR codigo = 'CORREO_GMAIL_API'
                """);
        fixtura.limpiar();
    }

    private static UUID nuevo(String codigo, String canales) {
        return dslFixtura
                .fetchOne(
                        """
                        INSERT INTO notificaciones.proveedor_mensajeria (codigo, nombre, canales_soportados, url_base,
                          referencia_credenciales, limite_mensajes_por_segundo, prioridad, activo, salud_porcentaje)
                        VALUES (?, 'Sintetico', ?, 'https://proveedor.invalid', 'SECRETO_DE_PRUEBA', 1, 50, false, 100)
                        ON CONFLICT (codigo) DO UPDATE SET activo = false RETURNING id
                        """,
                        codigo,
                        canales)
                .get("id", UUID.class);
    }

    /** Contesta según la consulta: total, fallidas o p95. */
    private String doble(String total, String malas, String p95, int estado) throws Exception {
        prometheus = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        prometheus.createContext("/api/v1/query", x -> {
            String q = URLDecoder.decode(x.getRequestURI().getRawQuery(), StandardCharsets.UTF_8);
            String serie = q.contains("quantile") ? p95 : q.contains("resultado!=") ? malas : total;
            byte[] cuerpo =
                    ("{\"status\":\"success\",\"data\":{\"result\":[" + serie + "]}}").getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(estado, cuerpo.length);
            try (var salida = x.getResponseBody()) {
                salida.write(cuerpo);
            }
        });
        prometheus.start();
        return "http://127.0.0.1:" + prometheus.getAddress().getPort() + "/";
    }

    private static String serie(String proveedor, String valor) {
        return "{\"metric\":{\"proveedor\":\"" + proveedor + "\"},\"value\":[1,\"" + valor + "\"]}";
    }

    private Operacion consultar(String url, String correo) {
        return new ConsultarOperacionDeProveedores(
                        new Datos(DSL_SERVICIO),
                        new CambioDeProveedorRepositorio(),
                        new MetricasDeProveedores(url, Duration.ofMillis(500)),
                        new AdaptadoresConectados(correo, true, "fcm", false),
                        Reloj.delSistema(),
                        COMO_SERVICIO.getTransactionManager(),
                        "")
                .consultar(contexto());
    }

    private static Fila de(Operacion o, UUID id) {
        return o.filas().stream()
                .filter(f -> f.proveedorId().equals(id))
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName(
            "Dado un proveedor con llamadas · Cuando se consulta la operación · Entonces trae p95 y porcentaje de error; el que no tuvo llamadas queda sin medir")
    void conMedicion() throws Exception {
        UUID medido = nuevo("OPE_MEDIDO", "SMS");
        UUID quieto = nuevo("OPE_QUIETO", "SMS");
        String url = doble(
                serie("OPE_MEDIDO", "3") + "," + serie("OPE_QUIETO", "0"),
                serie("OPE_MEDIDO", "1"),
                serie("OPE_MEDIDO", "240.6") + "," + serie("OPE_QUIETO", "NaN"),
                200);

        Operacion o = consultar(url, "simulado");

        assertThat(o.metricasDisponibles()).isTrue();
        assertThat(de(o, medido).medicion().latenciaP95Ms()).contains(241);
        assertThat(de(o, medido).medicion().errorPorcentaje()).contains(new BigDecimal("33.33"));
        assertThat(de(o, quieto).medicion().latenciaP95Ms()).isEmpty();
        assertThat(de(o, quieto).medicion().errorPorcentaje()).isEmpty();
        assertThat(de(o, quieto).consumo().envios()).isZero();
        assertThat(de(o, quieto).consumo().costos()).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado Prometheus caído, sin configurar o con error · Cuando se consulta la operación · Entonces responde igual y sin inventar un número")
    void sinPrometheus() throws Exception {
        UUID id = nuevo("OPE_MEDIDO", "SMS");
        for (String url : new String[] {"", "http://127.0.0.1:1", doble("", "", "", 503)}) {
            Operacion o = consultar(url, "simulado");
            assertThat(o.metricasDisponibles()).isFalse();
            assertThat(de(o, id).medicion().latenciaP95Ms()).isEmpty();
        }
    }

    @Test
    @DisplayName(
            "Dado Gmail encendido por variable de entorno y su fila inactiva · Cuando se consulta la operación · Entonces figura encendido y con su adaptador real")
    void adaptadorReal() {
        UUID gmail = nuevo("CORREO_GMAIL_API", "CORREO");
        UUID sms = nuevo("OPE_SMS", "SMS");
        UUID push = nuevo("OPE_PUSH", "PUSH");

        Operacion conGmail = consultar("", "gmail_api");
        assertThat(de(conGmail, gmail).adaptador()).isEqualTo(AdaptadorEnUso.GMAIL_API);
        assertThat(de(conGmail, gmail).encendido()).isTrue();
        assertThat(de(conGmail, gmail).encendidoPor()).isEqualTo(EncendidoPor.ENTORNO);
        assertThat(de(conGmail, sms).adaptador()).isEqualTo(AdaptadorEnUso.SIMULADO);
        assertThat(de(conGmail, push).adaptador()).isEqualTo(AdaptadorEnUso.FCM);

        Operacion sinGmail = consultar("", "simulado");
        assertThat(de(sinGmail, gmail).adaptador()).isEqualTo(AdaptadorEnUso.SIN_CONECTAR);
        assertThat(de(sinGmail, gmail).encendido()).isFalse();
    }

    @Test
    @DisplayName("rechaza: una dirección de tableros que no es https (salvo la propia máquina) no arranca")
    void direccionDeTableros() {
        for (String mala : new String[] {"javascript:alert(1)", "http://ajeno.invalid", "tableros", "https://a b"}) {
            assertThatThrownBy(() -> armar(mala)).isInstanceOf(IllegalStateException.class);
        }
        assertThat(armar("http://localhost:3310").consultar(contexto()).tableros())
                .contains("http://localhost:3310");
        assertThat(armar(" ").consultar(contexto()).tableros()).isEmpty();
    }

    private static ConsultarOperacionDeProveedores armar(String tableros) {
        return new ConsultarOperacionDeProveedores(
                new Datos(DSL_SERVICIO),
                new CambioDeProveedorRepositorio(),
                new MetricasDeProveedores("", Duration.ofMillis(500)),
                new AdaptadoresConectados("simulado", false, "simulado", true),
                Reloj.delSistema(),
                COMO_SERVICIO.getTransactionManager(),
                tableros);
    }

    @Test
    @DisplayName(
            "rechaza: el medidor de cola muerta no publica un 0 al arrancar; aparece recién con la primera medición")
    void colaMuertaSinMedirNoEsCero() {
        var metricas = new SimpleMeterRegistry();
        var medidor = new MedicionPeriodicaDeMensajeria(
                new Datos(DSL_SERVICIO),
                new CambioDeProveedorRepositorio(),
                new MedicionDeProveedores(metricas, new AdaptadoresConectados("simulado", false, "simulado", true)),
                metricas);
        assertThat(metricas.find("aportaya.notificaciones.cola_muerta").gauge()).isNull();

        COMO_SERVICIO.executeWithoutResult(t -> medidor.medir());

        assertThat(metricas.get("aportaya.notificaciones.cola_muerta").gauge().value())
                .isEqualTo(contar("SELECT count(*) FROM notificaciones.cola_muerta WHERE reprocesado_en IS NULL"));
    }
}
