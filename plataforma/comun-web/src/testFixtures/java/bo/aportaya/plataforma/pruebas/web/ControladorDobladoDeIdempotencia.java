package bo.aportaya.plataforma.pruebas.web;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Doble declarado (regla 65) del controlador, para {@link PruebaDeIdempotenciaPersistida}: cuenta los efectos y
 * contesta en lugar del controlador, DESPUES del filtro de idempotencia. Cada efecto deja una fila real en el outbox
 * ({@code evento_dominio}) del esquema del servicio.
 */
public final class ControladorDobladoDeIdempotencia implements Filter {
    static final AtomicInteger EFECTOS = new AtomicInteger();
    static final Map<String, AtomicInteger> POR_RUTA = new ConcurrentHashMap<>();
    private final JdbcTemplate jdbc;
    private final String esquema;

    ControladorDobladoDeIdempotencia(JdbcTemplate jdbc, String esquema) {
        this.jdbc = jdbc;
        this.esquema = esquema;
    }

    @Override
    public void doFilter(
            jakarta.servlet.ServletRequest peticion,
            jakarta.servlet.ServletResponse respuesta,
            jakarta.servlet.FilterChain cadena)
            throws java.io.IOException, jakarta.servlet.ServletException {
        HttpServletRequest http = (HttpServletRequest) peticion;
        HttpServletResponse salida = (HttpServletResponse) respuesta;
        if (!"true".equals(http.getHeader("X-Doble"))) {
            cadena.doFilter(peticion, respuesta);
            return;
        }
        String cuerpo = new String(http.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        POR_RUTA.computeIfAbsent(http.getMethod() + " " + http.getRequestURI(), k -> new AtomicInteger())
                .incrementAndGet();
        if (cuerpo.contains("rechazar")) {
            salida.setStatus(422);
            salida.setContentType("application/json");
            salida.getWriter().write("{\"codigo\":\"AP-DOBLE-01\"}");
            return;
        }
        int efecto = EFECTOS.incrementAndGet();
        // El efecto deja su rastro REAL en el outbox del esquema del servicio: es lo que se cuenta despues.
        jdbc.update(
                """
                INSERT INTO %s.evento_dominio (tipo, agregado, agregado_id, payload, correlation_id)
                VALUES ('prueba.idempotencia', 'prueba', gen_random_uuid(), '{}'::jsonb, gen_random_uuid())
                """
                        .formatted(esquema));
        salida.setStatus(201);
        salida.setContentType("application/json");
        salida.getWriter().write("{\"efecto\":" + efecto + "}");
    }

    @TestConfiguration
    public static class ConfiguracionDelDoble {
        @Bean
        FilterRegistrationBean<ControladorDobladoDeIdempotencia> controladorDoblado(
                JdbcTemplate jdbc,
                @org.springframework.beans.factory.annotation.Value("${aportaya.esquema}") String esquema) {
            var registro = new FilterRegistrationBean<>(new ControladorDobladoDeIdempotencia(jdbc, esquema));
            registro.setOrder(Ordered.LOWEST_PRECEDENCE);
            return registro;
        }
    }
}
