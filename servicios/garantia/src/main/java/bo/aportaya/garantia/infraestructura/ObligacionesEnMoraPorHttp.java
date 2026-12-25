package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * {@link ObligacionesEnMora} por {@code GET /aportes/obligaciones/{id}/para-declaracion} de {@code aportes}, con la
 * identidad de SERVICIO de garantia (regla 98.6), tiempo maximo y circuit breaker ({@link ClienteConCircuito}), sin
 * reintento (es una lectura). Pacto {@code garantia-aportes-obligacion-para-declaracion}. Falla CERRADO: sin credencial,
 * red, timeout, circuito abierto, 401/403/5xx, cuerpo ilegible, la obligacion de OTRO id, un importe negativo o con escala
 * distinta de 2, moneda desconocida, dias negativos o una cuota en mora con saldo y cero dias → sin respuesta. Solo un 404 es «no existe».
 */
@Component
public class ObligacionesEnMoraPorHttp implements ObligacionesEnMora {

    private static final Set<String> EN_MORA = Set.of("EN_MORA", "VENCIDO");

    private final ClienteConCircuito aportes;
    private final CredencialDeServicio servicio;

    @Autowired
    public ObligacionesEnMoraPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.aportes}") String urlDeAportes,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.aportes = new ClienteConCircuito(constructor.clone(), urlDeAportes, "aportes-obligacion", circuito);
        this.servicio = servicio;
    }

    @Override
    public Resultado de(UUID obligacionId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Resultado.sinRespuesta();
        }
        JsonNode cuerpo;
        try {
            cuerpo = aportes.ejecutar(rest -> rest.get()
                    .uri("/aportes/obligaciones/{id}/para-declaracion", obligacionId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
        } catch (HttpClientErrorException.NotFound noExiste) {
            return Resultado.noExiste();
        } catch (RuntimeException noSePudo) {
            return Resultado.sinRespuesta();
        }
        return leer(cuerpo, obligacionId);
    }

    /** Lectura de referencia del pacto: cualquier cosa fuera de forma es «no se pudo saber». */
    static Resultado leer(JsonNode cuerpo, UUID obligacionId) {
        try {
            if (cuerpo == null
                    || !obligacionId
                            .toString()
                            .equals(cuerpo.path("obligacionId").asText(null))
                    || !cuerpo.path("saldoPendiente").isTextual()
                    || !cuerpo.path("moneda").isTextual()
                    || !cuerpo.path("diasMora").isInt()) {
                return Resultado.sinRespuesta();
            }
            BigDecimal monto = new BigDecimal(cuerpo.path("saldoPendiente").asText());
            int dias = cuerpo.path("diasMora").asInt();
            if (monto.signum() < 0 || monto.scale() != 2 || dias < 0) {
                return Resultado.sinRespuesta();
            }
            boolean enMora = EN_MORA.contains(cuerpo.path("estado").asText());
            if (enMora && monto.signum() > 0 && dias == 0) {
                return Resultado.sinRespuesta(); // se contradice: leerlo como «no esta en mora» callaria el expediente
            }
            return Resultado.de(new Lectura(
                    obligacionId,
                    UUID.fromString(cuerpo.path("grupoId").asText()),
                    UUID.fromString(cuerpo.path("periodoId").asText()),
                    UUID.fromString(cuerpo.path("cupoId").asText()),
                    UUID.fromString(cuerpo.path("participanteId").asText()),
                    Dinero.de(
                            monto.toPlainString(),
                            Moneda.valueOf(cuerpo.path("moneda").asText())),
                    dias));
        } catch (RuntimeException fueraDeForma) {
            return Resultado.sinRespuesta();
        }
    }
}
