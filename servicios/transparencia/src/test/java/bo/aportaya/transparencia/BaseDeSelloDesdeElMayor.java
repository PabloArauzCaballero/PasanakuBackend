package bo.aportaya.transparencia;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo;
import bo.aportaya.transparencia.aplicacion.CU72SellarDesdeElMayor;
import bo.aportaya.transparencia.dominio.puertos.HechosDelMayor;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import bo.aportaya.transparencia.infraestructura.clientes.HechosDelMayorPorHttp;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Lo comun de las pruebas del sello SIN una persona (F1.L5.M22): el caso de uso REAL, el adaptador HTTP REAL y
 * PostgreSQL real, contra servidores HTTP de verdad que emiten la forma de los pactos del mayor y de aportes. Lo usan la
 * prueba del periodo recaudado (H1.S2.M13) y la de la entrega acreditada (H1.S2.M14).
 */
abstract class BaseDeSelloDesdeElMayor extends BaseDeTransparencia {

    protected static final OffsetDateTime T0 =
            OffsetDateTime.now(ZoneOffset.UTC).withNano(0).minusDays(10);

    /** Encendido, los duenos rechazan todo con 422: el estado en que quedaban los avisos de un grupo nuevo. */
    protected static final java.util.concurrent.atomic.AtomicBoolean RECHAZA =
            new java.util.concurrent.atomic.AtomicBoolean();

    /** Cuanto tarda el mayor: con demora, dos avisos a la vez leen la misma punta de la cadena. */
    protected static final java.util.concurrent.atomic.AtomicLong DEMORA_MS =
            new java.util.concurrent.atomic.AtomicLong();

    protected HttpServer mayor;
    protected HttpServer aportes;
    protected final AtomicInteger asientos = new AtomicInteger(8);

    @AfterEach
    void apagar() {
        RECHAZA.set(false);
        DEMORA_MS.set(0);
        if (mayor != null) {
            mayor.stop(0);
        }
        if (aportes != null) {
            aportes.stop(0);
        }
    }

    protected static String param(String consulta, String nombre) {
        for (String par : URLDecoder.decode(consulta, StandardCharsets.UTF_8).split("&")) {
            if (par.startsWith(nombre + "=")) {
                return par.substring(nombre.length() + 1);
            }
        }
        throw new IllegalStateException("falta " + nombre);
    }

    protected static HttpServer servir(String prefijo, java.util.function.BiFunction<String, String, String> cuerpo)
            throws IOException {
        var servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext(prefijo, intercambio -> {
            String grupo = intercambio.getRequestURI().getPath().split("/")[3];
            java.util.concurrent.locks.LockSupport.parkNanos(DEMORA_MS.get() * 1_000_000);
            String consulta = intercambio.getRequestURI().getRawQuery();
            // Como los duenos reales (AP-CU72-08 y AP-CU72-10): un doble que aceptaba cualquier ventana escondio que
            // ningun grupo nuevo se sellaba.
            boolean pasada = RECHAZA.get()
                    || consulta != null
                            && OffsetDateTime.parse(param(consulta, "desde"))
                                    .plusDays(366)
                                    .isBefore(OffsetDateTime.parse(param(consulta, "hasta")));
            byte[] bytes = (pasada ? "{\"codigo\":\"AP-CU72-08\"}" : cuerpo.apply(grupo, consulta))
                    .getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(pasada ? 422 : 200, bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        servidor.start();
        return servidor;
    }

    protected CU72SellarAlRecaudarseElPeriodo conDuenos() throws IOException {
        mayor = servir("/contabilidad/grupos/", (grupo, consulta) -> {
            if (consulta == null) { // .../hechos/primero
                return asientos.get() == 0
                        ? "{\"grupoId\":\"%s\"}".formatted(grupo)
                        : "{\"grupoId\":\"%s\",\"ocurridoEn\":\"%s\"}".formatted(grupo, T0.plusHours(1));
            }
            var hechos = new StringBuilder();
            var desde = OffsetDateTime.parse(param(consulta, "desde"));
            var hasta = OffsetDateTime.parse(param(consulta, "hasta"));
            // Un asiento por dia, siempre el mismo para el mismo grupo y solo si cae en la ventana, como el mayor.
            for (int i = 0; i < asientos.get(); i++) {
                var fecha = T0.plusDays(i).plusHours(1);
                if (fecha.isBefore(desde) || !fecha.isBefore(hasta)) {
                    continue;
                }
                if (!hechos.isEmpty()) {
                    hechos.append(',');
                }
                var id = UUID.nameUUIDFromBytes((grupo + i).getBytes(StandardCharsets.UTF_8));
                hechos.append(
                        """
                        {"tipoEntidad":"PAGO","entidadId":"%s","ocurridoEn":"%s",
                         "campos":{"numero":"%d","asientoId":"%s","estado":"CONFIRMADO",
                                   "debe.BOB":"500.00","haber.BOB":"500.00"}}"""
                                .formatted(id, fecha, i + 1, id));
            }
            return "{\"grupoId\":\"%s\",\"desde\":\"%s\",\"hasta\":\"%s\",\"hechos\":[%s]}"
                    .formatted(grupo, param(consulta, "desde"), param(consulta, "hasta"), hechos);
        });
        aportes = servir(
                "/aportes/grupos/",
                (grupo, consulta) -> "{\"grupoId\":\"%s\",\"desde\":\"%s\",\"hasta\":\"%s\",\"abiertas\":0}"
                        .formatted(grupo, param(consulta, "desde"), param(consulta, "hasta")));
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(1500);
        var adaptador = new HechosDelMayorPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + mayor.getAddress().getPort(),
                "http://127.0.0.1:" + aportes.getAddress().getPort(),
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija("token-de-servicio-transparencia"));
        var beans = new StaticListableBeanFactory();
        beans.addBean("mayor", adaptador);
        var desdeElMayor = new CU72SellarDesdeElMayor(bloqueCU, beans.getBeanProvider(HechosDelMayor.class));
        return new CU72SellarAlRecaudarseElPeriodo(
                new Datos(dsl),
                new CadenaRepositorio(),
                desdeElMayor,
                Reloj.delSistema(),
                java.time.Duration.ofSeconds(45));
    }

    protected int bloquesDe(UUID grupo) {
        return contar("SELECT count(*)::int FROM transparencia.bloque_transparencia WHERE grupo_id = ?", grupo);
    }

    protected int marcasDe(UUID periodo) {
        return contar("SELECT count(*)::int FROM transparencia.evento_consumido WHERE id_evento = ?", periodo);
    }

    protected OffsetDateTime desdeDelBloque(UUID grupo, int posicion) {
        return dslFixtura
                .fetch(
                        "SELECT periodo_cubierto_desde FROM transparencia.bloque_transparencia WHERE grupo_id = ? ORDER BY numero_bloque",
                        grupo)
                .get(posicion)
                .get(0, OffsetDateTime.class);
    }

    protected OffsetDateTime hastaDelBloque(UUID grupo, int posicion) {
        return dslFixtura
                .fetch(
                        "SELECT periodo_cubierto_hasta FROM transparencia.bloque_transparencia WHERE grupo_id = ? ORDER BY numero_bloque",
                        grupo)
                .get(posicion)
                .get(0, OffsetDateTime.class);
    }
}
