package bo.aportaya.tarifas.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.tarifas.dominio.puertos.DiasSinCotizacion;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@code GET /uif/operaciones/sin-cotizacion} de {@code cumplimiento}, con el token de quien pide la carga: decide con su
 * permiso. Pacto: {@code contratos/pactos/tarifas-cumplimiento-dias-sin-cotizacion.json}.
 *
 * <p>Falla CERRADO: sin respuesta, rechazo o cuerpo fuera de contrato es vacio, y ese dia viejo no se carga. Un 5xx sale
 * como servicio no disponible.
 */
@Component
public class DiasSinCotizacionPorHttp implements DiasSinCotizacion {

    private final ClienteDeServicio cumplimiento;

    public DiasSinCotizacionPorHttp(
            RestClient.Builder constructor, @Value("${aportaya.servicios.cumplimiento}") String url) {
        this.cumplimiento = new ClienteDeServicio(constructor, url, "cumplimiento");
    }

    @Override
    public Optional<Set<LocalDate>> pendientes() {
        return cumplimiento
                .consultar("/uif/operaciones/sin-cotizacion", JsonNode.class)
                .flatMap(DiasSinCotizacionPorHttp::leer);
    }

    private static Optional<Set<LocalDate>> leer(JsonNode cuerpo) {
        if (!cuerpo.path("dias").isArray()) {
            return Optional.empty();
        }
        Set<LocalDate> dias = new HashSet<>();
        try {
            for (JsonNode dia : cuerpo.path("dias")) {
                dias.add(LocalDate.parse(dia.path("fecha").asText()));
            }
        } catch (DateTimeParseException fueraDeForma) {
            return Optional.empty();
        }
        return Optional.of(dias);
    }
}
