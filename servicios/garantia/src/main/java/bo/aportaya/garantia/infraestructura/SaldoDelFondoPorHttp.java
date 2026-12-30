package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * El saldo del fondo segun el mayor ({@code GET /contabilidad/grupos/{grupoId}/saldo-del-fondo}, pacto
 * {@code garantia-nucleo-financiero-saldo-del-fondo}), con la identidad de servicio de garantia.
 *
 * <p>FALLA CERRADO: sin credencial, red caida, timeout, circuito abierto, cualquier 4xx o 5xx, cuerpo ilegible, otro
 * grupo, otra moneda o un saldo negativo → vacio, que quien pregunta NUNCA lee como cero.
 */
@Component
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class SaldoDelFondoPorHttp implements SaldoDelFondoEnElMayor {

    private static final Logger LOG = LoggerFactory.getLogger(SaldoDelFondoPorHttp.class);
    private static final Pattern IMPORTE = Pattern.compile("\\d{1,14}\\.\\d{2}");

    private final ClienteConCircuito mayor;
    private final CredencialDeServicio servicio;

    public SaldoDelFondoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.mayor = new ClienteConCircuito(constructor, url, "nucleo-financiero", circuito);
        this.servicio = servicio;
    }

    @Override
    public Optional<Dinero> saldoDelFondo(UUID grupoId, Moneda moneda) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            LOG.warn("saldo del fondo: garantia no tiene credencial de servicio vigente");
            return Optional.empty();
        }
        try {
            JsonNode cuerpo = mayor.ejecutar(rest -> rest.get()
                    .uri("/contabilidad/grupos/{grupoId}/saldo-del-fondo?moneda={moneda}", grupoId, moneda.name())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
            return leer(cuerpo, grupoId, moneda);
        } catch (RuntimeException noSePudo) {
            LOG.warn(
                    "saldo del fondo: el mayor no respondio ({})",
                    noSePudo.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    static Optional<Dinero> leer(JsonNode cuerpo, UUID grupoId, Moneda moneda) {
        if (cuerpo == null
                || !grupoId.toString().equals(cuerpo.path("grupoId").asText())
                || !moneda.name().equals(cuerpo.path("saldo").path("moneda").asText())) {
            return Optional.empty();
        }
        var monto = cuerpo.path("saldo").path("monto");
        if (!monto.isTextual() || !IMPORTE.matcher(monto.asText()).matches()) {
            return Optional.empty();
        }
        return Optional.of(Dinero.de(monto.asText(), moneda));
    }
}
