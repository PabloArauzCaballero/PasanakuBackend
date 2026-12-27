package bo.aportaya.aportes.infraestructura.clientes;

import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos.Rotulo;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Le pregunta a {@code grupos} de quien es una participacion, con la identidad de SERVICIO de aportes (de madrugada no hay
 * sesion de nadie). Pacto: {@code contratos/pactos/aportes-grupos-titular-para-cobro.json}.
 *
 * <p>Falla CERRADO: sin credencial, red caida, 4xx, 5xx, cuerpo ilegible o de OTRA participacion es vacio, y esa cuota no se
 * cobra en esta corrida. El 404 del pacto, sin cuerpo, es una respuesta: {@link Titular#NADIE}.
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.pago-automatico.habilitado", havingValue = "true")
public class TitularParaCobroPorHttp implements DatosAjenosDelPagoAutomatico {

    private final ClienteConCircuito grupos;
    private final CredencialDeServicio servicio;

    public TitularParaCobroPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String url,
            @Value("${aportaya.aportes.mayor.cuenta-servicio.telefono:}") String cuentaDeServicio,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        if (cuentaDeServicio.isBlank()) {
            throw new IllegalStateException(
                    "PAGO_AUTOMATICO_HABILITADO exige la cuenta de servicio de aportes (APORTES_SERVICIO_TELEFONO): sin ella se"
                            + " ofreceria un pago automatico que no cobra. aportes no arranca.");
        }
        this.grupos = new ClienteConCircuito(constructor, url, "grupos-titular-para-cobro", circuito);
        this.servicio = servicio;
    }

    @Override
    public boolean conectado() {
        return true;
    }

    @Override
    public Optional<Titular> titular(UUID participanteId, UUID periodoId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            JsonNode cuerpo = grupos.ejecutar(rest -> rest.get()
                    .uri("/grupos/participantes/{p}/periodos/{q}/titular-para-cobro", participanteId, periodoId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
            return cuerpo == null ? Optional.empty() : leer(cuerpo, participanteId, periodoId);
        } catch (HttpClientErrorException.NotFound nadie) {
            // El 404 del contrato va sin cuerpo. Con cuerpo es de una ruta que no existe: grupos sin desplegar, y no se
            // sabe nada.
            return nadie.getResponseBodyAsByteArray().length == 0 ? Optional.of(Titular.NADIE) : Optional.empty();
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    static Optional<Titular> leer(JsonNode cuerpo, UUID participanteId, UUID periodoId) {
        if (!participanteId.toString().equals(cuerpo.path("participanteId").asText(null))
                || !periodoId.toString().equals(cuerpo.path("periodoId").asText(null))
                || !cuerpo.path("usuarioId").isTextual()
                || !cuerpo.path("periodoAbierto").isBoolean()) {
            return Optional.empty();
        }
        String nombre = cuerpo.path("grupoNombre").asText("");
        int numero = cuerpo.path("periodoNumero").asInt(0);
        try {
            return Optional.of(new Titular(
                    UUID.fromString(cuerpo.path("usuarioId").asText()),
                    cuerpo.path("periodoAbierto").asBoolean(),
                    nombre.isBlank() || numero <= 0 ? Optional.empty() : Optional.of(new Rotulo(nombre, numero))));
        } catch (IllegalArgumentException ilegible) {
            return Optional.empty();
        }
    }
}
