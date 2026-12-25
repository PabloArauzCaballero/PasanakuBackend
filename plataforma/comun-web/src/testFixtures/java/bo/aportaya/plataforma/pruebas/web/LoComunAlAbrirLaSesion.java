package bo.aportaya.plataforma.pruebas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.Optional;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Paga UNA vez por JVM, al abrir la sesion de JUnit, el primer uso de lo que casi todo servicio usa en sus pruebas: jOOQ, un
 * doble de {@code Datos} y el cliente HTTP con JSON. Como {@code SpringAlAbrirLaSesion} de comun-pruebas, que ahi no puede ver
 * estas clases.
 *
 * <p>Cargarlas caia dentro de los 5 s de la primera prueba de cada modulo. Con el 40 % de un nucleo, {@code
 * AdministracionPorHttpTest} (garantia), {@code ResolucionDeAcuerdoTest} (grupos) y {@code PasarelaSimuladaPerfilTest} (aportes)
 * pasaban de 5 s. El limite de cada prueba no cambia.
 */
public final class LoComunAlAbrirLaSesion implements LauncherSessionListener {

    @Override
    public void launcherSessionOpened(LauncherSession sesion) {
        dobles();
        try {
            clienteHttp();
        } catch (IOException | RestClientException sinRedLocal) {
            // Las clases ya se cargaron, que es lo unico que se busca aca. Lo que no ande lo dice la prueba que lo use.
            return;
        }
    }

    static Datos dobles() {
        mock(Outbox.class);
        mock(DSLContext.class);
        var datos = mock(Datos.class);
        when(datos.conContexto(any(), any())).thenReturn(Optional.empty());
        DSL.using(SQLDialect.POSTGRES)
                .selectOne()
                .from(DSL.table(DSL.name("esquema", "tabla")))
                .where(DSL.field("id", Integer.class).eq(1))
                .getSQL();
        return datos;
    }

    /** Un pedido que sale bien y uno que falla: cada uno carga lo suyo. */
    static Object clienteHttp() throws IOException {
        var servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", pedido -> {
            byte[] cuerpo = "{\"listo\":[true]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            pedido.getResponseHeaders().add("Content-Type", "application/json");
            pedido.sendResponseHeaders("/falla".equals(pedido.getRequestURI().getPath()) ? 500 : 200, cuerpo.length);
            pedido.getResponseBody().write(cuerpo);
            pedido.close();
        });
        servidor.start();
        try {
            var fabrica = new SimpleClientHttpRequestFactory();
            fabrica.setConnectTimeout(5_000);
            fabrica.setReadTimeout(5_000);
            var cliente = RestClient.builder()
                    .requestFactory(fabrica)
                    .baseUrl("http://127.0.0.1:" + servidor.getAddress().getPort())
                    .build();
            Object listo = cliente.get().uri("/listo").retrieve().body(Map.class);
            cliente.get()
                    .uri("/falla")
                    .retrieve()
                    .onStatus(estado -> estado.isError(), (pedido, respuesta) -> {})
                    .toBodilessEntity();
            return listo;
        } finally {
            servidor.stop(0);
        }
    }
}
