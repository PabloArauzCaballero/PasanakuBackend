package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.puertos.HechosDeLaObligacion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * El saldo pendiente y los dias de mora de una obligacion, preguntados a su dueno {@code aportes} por contrato
 * ({@code GET /aportes/obligaciones/{id}/hechos}, H1.S2.M2, regla 98.1.1; pacto
 * {@code garantia-aportes-hechos-de-la-obligacion}). Con la identidad de SERVICIO de garantia ({@code SERVICIO_GARANTIA},
 * ADR-024), nunca con el token de una sesion (regla 98.6). Un salto, tiempo maximo y circuit breaker
 * ({@link ClienteConCircuito}); sin reintento: es una lectura y declarar se reintenta entero.
 *
 * <p>FALLBACK declarado (falla CERRADO): sin credencial, red caida, timeout, circuito abierto, 5xx, cuerpo ilegible, la
 * respuesta de OTRA obligacion, un saldo negativo o con escala distinta de 2, o dias negativos son {@code NO_SE_SABE}: quien
 * declara responde 503 sin abrir nada. Un 404 es {@code NO_EXISTE} (respuesta valida del dueno, no abre el circuito).
 */
@Component
public class HechosDeLaObligacionPorHttp implements HechosDeLaObligacion {

    private final ClienteConCircuito aportes;
    private final CredencialDeServicio servicio;

    @Autowired
    public HechosDeLaObligacionPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.aportes}") String urlDeAportes,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.aportes = new ClienteConCircuito(constructor, urlDeAportes, "aportes", circuito);
        this.servicio = servicio;
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia `aportes`. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return aportes.estado();
    }

    @Override
    public Lectura de(UUID obligacionId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Lectura.noSeSabe();
        }
        try {
            JsonNode cuerpo = aportes.ejecutar(rest -> rest.get()
                    .uri("/aportes/obligaciones/{id}/hechos", obligacionId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
            return cuerpo == null ? Lectura.noSeSabe() : leer(cuerpo, obligacionId);
        } catch (HttpClientErrorException.NotFound noExiste) {
            return Lectura.noExiste();
        } catch (RuntimeException noSePudo) {
            return Lectura.noSeSabe();
        }
    }

    /** Cualquier cosa fuera del contrato es «no se pudo saber», nunca un valor por omision. */
    static Lectura leer(JsonNode c, UUID obligacionId) {
        try {
            if (!obligacionId.toString().equals(c.path("obligacionId").asText(null))
                    || !c.at("/saldoPendiente/monto").isTextual()
                    || !c.at("/saldoPendiente/moneda").isTextual()
                    || !c.path("diasMora").isInt()
                    || c.path("diasMora").asInt() < 0) {
                return Lectura.noSeSabe();
            }
            BigDecimal monto = new BigDecimal(c.at("/saldoPendiente/monto").asText());
            if (monto.signum() < 0 || monto.scale() != 2) {
                return Lectura.noSeSabe();
            }
            return Lectura.hay(new Hechos(
                    obligacionId,
                    UUID.fromString(c.path("grupoId").asText()),
                    UUID.fromString(c.path("periodoId").asText()),
                    UUID.fromString(c.path("cupoId").asText()),
                    UUID.fromString(c.path("participanteId").asText()),
                    Dinero.de(
                            monto, Moneda.valueOf(c.at("/saldoPendiente/moneda").asText())),
                    c.path("diasMora").asInt()));
        } catch (IllegalArgumentException | NullPointerException ilegible) {
            return Lectura.noSeSabe();
        }
    }
}
