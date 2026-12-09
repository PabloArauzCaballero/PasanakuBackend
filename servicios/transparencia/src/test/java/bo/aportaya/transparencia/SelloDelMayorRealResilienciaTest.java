package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.transparencia.aplicacion.CU72SellarDesdeElMayor;
import bo.aportaya.transparencia.dominio.puertos.HechosDelMayor;
import bo.aportaya.transparencia.infraestructura.clientes.ConfiguracionDeCircuito;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * CU-72 · F4.L5.M52 · sellar con los hechos del mayor, de punta a punta en transparencia: el caso de uso REAL, el
 * adaptador HTTP REAL ({@link HechosDelMayorPorHttp}) y PostgreSQL real, contra dos servidores HTTP de verdad que
 * emiten la forma de los pactos (los dueños reales estan probados en sus propias suites: {@code HechosDelGrupoPactoWebTest}
 * y {@code HechosDelGrupoRepositorioTest} en nucleo-financiero; {@code ExcepcionesDelGrupoPactoWebTest} y
 * {@code CU72ExcepcionesDelGrupoTest} en aportes). Esto NO es una corrida con los tres procesos arriba.
 *
 * <p>Tres niveles: correcto (sella con los hechos del dueño; el bloque queda en la base); limite (el dueño responde un
 * periodo sin asientos: no se sella); invalido (excepciones abiertas, o un dueño APAGADO: 503 y la cadena no avanza).
 */
class SelloDelMayorRealResilienciaTest extends BaseDeTransparencia {

    private static final OffsetDateTime HASTA =
            OffsetDateTime.now(ZoneOffset.UTC).withNano(0);
    private static final OffsetDateTime DESDE = HASTA.minusDays(30);

    private HttpServer mayor;
    private HttpServer aportes;
    private final AtomicInteger asientos = new AtomicInteger(2);
    private final AtomicInteger abiertas = new AtomicInteger(0);

    @AfterEach
    void apagar() {
        if (mayor != null) {
            mayor.stop(0);
        }
        if (aportes != null) {
            aportes.stop(0);
        }
    }

    private static String param(String consulta, String nombre) {
        for (String par : URLDecoder.decode(consulta, StandardCharsets.UTF_8).split("&")) {
            if (par.startsWith(nombre + "=")) {
                return par.substring(nombre.length() + 1);
            }
        }
        throw new IllegalStateException("falta " + nombre);
    }

    private static HttpServer servir(String prefijo, java.util.function.BiFunction<String, String, String> cuerpo)
            throws IOException {
        var servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext(prefijo, intercambio -> {
            String ruta = intercambio.getRequestURI().getPath();
            String grupo = ruta.split("/")[3];
            byte[] bytes = cuerpo.apply(grupo, intercambio.getRequestURI().getRawQuery())
                    .getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(200, bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.start();
        return servidor;
    }

    private CU72SellarDesdeElMayor conDuenos() throws IOException {
        mayor = servir("/contabilidad/grupos/", (grupo, consulta) -> {
            var hechos = new StringBuilder();
            for (int i = 0; i < asientos.get(); i++) {
                if (i > 0) {
                    hechos.append(',');
                }
                hechos.append(
                        """
                        {"tipoEntidad":"PAGO","entidadId":"%s","ocurridoEn":"%s",
                         "campos":{"numero":"%d","asientoId":"%s","estado":"CONFIRMADO",
                                   "debe.BOB":"500.00","haber.BOB":"500.00"}}"""
                                .formatted(UUID.randomUUID(), HASTA.minusDays(i + 1), i + 1, UUID.randomUUID()));
            }
            return "{\"grupoId\":\"%s\",\"desde\":\"%s\",\"hasta\":\"%s\",\"hechos\":[%s]}"
                    .formatted(grupo, param(consulta, "desde"), param(consulta, "hasta"), hechos);
        });
        aportes = servir(
                "/aportes/grupos/",
                (grupo, consulta) -> "{\"grupoId\":\"%s\",\"desde\":\"%s\",\"hasta\":\"%s\",\"abiertas\":%d}"
                        .formatted(grupo, param(consulta, "desde"), param(consulta, "hasta"), abiertas.get()));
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
        return new CU72SellarDesdeElMayor(bloqueCU, beans.getBeanProvider(HechosDelMayor.class));
    }

    private int bloquesDe(UUID grupo) {
        return contar("SELECT count(*)::int FROM transparencia.bloque_transparencia WHERE grupo_id = ?", grupo);
    }

    @Test
    @DisplayName("correcto · los hechos salen del dueño por HTTP y el bloque queda sellado en la base con esos hechos")
    void correcto() throws Exception {
        UUID grupo = fixtura.grupo();
        var cu = conDuenos();

        var salida = transaccion.execute(t -> cu.sellar(grupo, "CIERRE_PERIODO", DESDE, HASTA, contextoDeSistema()));

        assertThat(salida.entidadesSelladas()).isEqualTo(2);
        assertThat(bloquesDe(grupo)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite · el dueño responde un periodo sin asientos: no se sella un bloque vacio")
    void limite() throws Exception {
        UUID grupo = fixtura.grupo();
        asientos.set(0);
        var cu = conDuenos();

        assertThatThrownBy(() -> cu.sellar(grupo, "CIERRE_PERIODO", DESDE, HASTA, contextoDeSistema()))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("bloque vacio");
        assertThat(bloquesDe(grupo)).isZero();
    }

    @Test
    @DisplayName(
            "invalido · excepciones abiertas en aportes: no sella; con el mayor APAGADO o aportes APAGADO: 503 y la cadena no avanza")
    void invalido() throws Exception {
        UUID grupo = fixtura.grupo();
        var cu = conDuenos();

        abiertas.set(3);
        assertThatThrownBy(() ->
                        transaccion.execute(t -> cu.sellar(grupo, "CIERRE_PERIODO", DESDE, HASTA, contextoDeSistema())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("excepciones de conciliacion abiertas");
        abiertas.set(0);

        aportes.stop(0);
        assertThatThrownBy(() -> cu.sellar(grupo, "CIERRE_PERIODO", DESDE, HASTA, contextoDeSistema()))
                .as("aportes apagado")
                .isInstanceOf(ServicioNoDisponible.class);

        // El mayor apagado: se arma otro caso de uso con los dos duenos y luego se apaga el mayor.
        apagar();
        var otro = conDuenos();
        mayor.stop(0);
        assertThatThrownBy(() -> otro.sellar(grupo, "CIERRE_PERIODO", DESDE, HASTA, contextoDeSistema()))
                .as("mayor apagado")
                .isInstanceOf(ServicioNoDisponible.class);

        assertThat(bloquesDe(grupo)).as("la cadena no avanzo en ningun caso").isZero();
    }
}
