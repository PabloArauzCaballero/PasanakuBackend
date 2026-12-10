package bo.aportaya.grupos.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.grupos.dominio.OrdenPorCalificacion;
import bo.aportaya.grupos.dominio.puertos.CalificacionesParaOrden;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@link CalificacionesParaOrden} preguntado a {@code transparencia} por su contrato
 * ({@code GET /reputacion/calificaciones/de-personas}), con la identidad de SERVICIO de grupos (regla 98.6.3:
 * transparencia no le contesta a la sesion del organizador), tiempo maximo de salida (1 s de conexion, 3 s de lectura,
 * {@code ConfiguracionDeClientes}) y circuit breaker propio ({@link ClienteConCircuito}, regla 98.2.3).
 *
 * <p>Degradacion declarada (regla 98.2.4): sin credencial de servicio no sale la peticion; un 403, un 5xx, una caida, el
 * circuito abierto, un cuerpo ilegible, una persona pedida que no vuelve o una que no se pidio son {@code empty}, y el
 * inicio del grupo falla limpio (AP-CU137-01) sin tocar nada. Sin reintento automatico: es una lectura que se pide una
 * vez por inicio, y el inicio se reintenta entero con la misma clave cuando transparencia vuelve.
 */
@Component
public class CalificacionesPorHttp implements CalificacionesParaOrden {

    private static final Logger BITACORA = LoggerFactory.getLogger(CalificacionesPorHttp.class);

    private static final String RUTA = "/reputacion/calificaciones/de-personas";

    private final ClienteConCircuito transparencia;
    private final CredencialDeServicio servicio;
    private final int maximoPorConsulta;

    /** El de produccion: con dos constructores, Spring necesita que se le diga cual. */
    @Autowired
    public CalificacionesPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.transparencia}") String urlTransparencia,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio,
            @Value("${aportaya.grupos.transparencia.maximo-por-consulta:60}") int maximoPorConsulta) {
        this.transparencia =
                new ClienteConCircuito(constructor, urlTransparencia, "transparencia-calificaciones", circuito);
        this.servicio = servicio;
        this.maximoPorConsulta = maximoPorConsulta;
    }

    /** Con los parametros del plan de resiliencia y una credencial a medida: la usan las pruebas del adaptador. */
    CalificacionesPorHttp(RestClient.Builder constructor, String urlTransparencia, CredencialDeServicio servicio) {
        this(constructor, urlTransparencia, ConfiguracionDeCircuito.porOmision(), servicio, 60);
    }

    @Override
    public Optional<Map<UUID, OrdenPorCalificacion.Calificacion>> de(Collection<UUID> usuarios) {
        List<UUID> pedidos = new ArrayList<>(new LinkedHashSet<>(usuarios));
        if (pedidos.isEmpty()) return Optional.of(Map.of());
        Optional<String> token = servicio.vigente();
        if (token.isEmpty()) {
            // Falla cerrado. Solo el hecho, sin ids (regla 90.2.1).
            BITACORA.warn("calificaciones para el orden sin credencial de servicio: sin dato");
            return Optional.empty();
        }
        Map<UUID, OrdenPorCalificacion.Calificacion> salida = new LinkedHashMap<>();
        for (int desde = 0; desde < pedidos.size(); desde += maximoPorConsulta) {
            List<UUID> tanda = pedidos.subList(desde, Math.min(pedidos.size(), desde + maximoPorConsulta));
            String ruta = RUTA + "?" + tanda.stream().map(u -> "usuarioId=" + u).collect(Collectors.joining("&"));
            Optional<CalificacionDePersona[]> respuesta;
            try {
                respuesta = transparencia.consultarComoServicio(ruta, CalificacionDePersona[].class, token.get());
            } catch (RuntimeException ilegible) {
                return Optional.empty();
            }
            if (respuesta.isEmpty()) return Optional.empty();
            for (CalificacionDePersona p : respuesta.get()) {
                Optional<OrdenPorCalificacion.Calificacion> c = calificacion(p, tanda);
                if (c.isEmpty()) return Optional.empty();
                salida.put(c.get().usuarioId(), c.get());
            }
        }
        // Todos los pedidos con su respuesta, o nada: un hueco no se rellena con «sin historial».
        return salida.keySet().containsAll(pedidos) ? Optional.of(Map.copyOf(salida)) : Optional.empty();
    }

    /** Vacio si la fila no es la respuesta a esta pregunta o no se entiende (puntaje que no es decimal, etc.). */
    private static Optional<OrdenPorCalificacion.Calificacion> calificacion(CalificacionDePersona p, List<UUID> tanda) {
        if (p == null || p.usuarioId() == null || !tanda.contains(p.usuarioId()) || p.tieneHistorial() == null) {
            return Optional.empty();
        }
        try {
            if (!p.tieneHistorial()) return Optional.of(OrdenPorCalificacion.Calificacion.sinHistorial(p.usuarioId()));
            if (p.puntaje() == null || p.modeloVersion() == null || p.calculadoEn() == null) return Optional.empty();
            List<OrdenPorCalificacion.Factor> factores = new ArrayList<>();
            for (FactorDeCalificacion f : p.factores() == null ? List.<FactorDeCalificacion>of() : p.factores()) {
                if (f == null || f.codigo() == null || f.contribucion() == null) return Optional.empty();
                BigDecimal contribucion = new BigDecimal(f.contribucion());
                // El contrato son dos decimales exactos: con mas, la respuesta no es la del contrato (REV-11 R11-06).
                if (contribucion.scale() > 2) return Optional.empty();
                factores.add(new OrdenPorCalificacion.Factor(f.codigo(), contribucion));
            }
            BigDecimal puntaje = new BigDecimal(p.puntaje());
            if (puntaje.signum() < 0 || puntaje.scale() > 2) return Optional.empty();
            return Optional.of(new OrdenPorCalificacion.Calificacion(
                    p.usuarioId(), true, puntaje, p.modeloVersion(), p.calculadoEn(), factores));
        } catch (NumberFormatException ilegible) {
            return Optional.empty();
        }
    }

    /** El cuerpo del contrato de transparencia ({@code CalificacionParaOrden}). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CalificacionDePersona(
            UUID usuarioId,
            Boolean tieneHistorial,
            String puntaje,
            String modeloVersion,
            OffsetDateTime calculadoEn,
            List<FactorDeCalificacion> factores) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record FactorDeCalificacion(String codigo, String contribucion) {}
}
