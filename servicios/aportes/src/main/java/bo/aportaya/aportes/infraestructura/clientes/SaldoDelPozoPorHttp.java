package bo.aportaya.aportes.infraestructura.clientes;

import bo.aportaya.aportes.aplicacion.SaldoDelPozoEnElMayor;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/**
 * El saldo del pozo del mayor, preguntado a {@code nucleo-financiero} por contrato (H3.S1.M5): {@code GET
 * /contabilidad/grupos/{grupoId}/saldo-del-pozo?moneda=BOB}, con la identidad de SERVICIO de aportes
 * ({@code SERVICIO_APORTES}, ADR-024), nunca con el token de la sesion (regla 98.6). Pacto:
 * {@code contratos/pactos/aportes-nucleo-financiero-saldo-del-pozo.json}.
 *
 * <p>FALLBACK declarado (falla CERRADO): sin credencial, red caida, timeout, circuito abierto, cualquier 4xx o 5xx, cuerpo
 * ilegible, saldo negativo o mal formado, o la respuesta de OTRO grupo u otra moneda, todo es vacio y el recaudo del periodo
 * no se informa (503 reintentable). Nunca se supone el saldo.
 */
@Component
public class SaldoDelPozoPorHttp implements SaldoDelPozoEnElMayor {

    private final ClienteConCircuito mayor;
    private final CredencialDeServicio servicio;

    @Autowired
    public SaldoDelPozoPorHttp(
            org.springframework.web.client.RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String urlDelNucleo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.mayor = new ClienteConCircuito(constructor, urlDelNucleo, "nucleo-financiero-saldo-del-pozo", circuito);
        this.servicio = servicio;
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia el mayor. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return mayor.estado();
    }

    @Override
    public Optional<Dinero> saldoDelPozo(UUID grupoId, Moneda moneda) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            JsonNode cuerpo = mayor.ejecutar(rest -> rest.get()
                    .uri(u -> u.path("/contabilidad/grupos/{grupoId}/saldo-del-pozo")
                            .queryParam("moneda", "{moneda}")
                            .build(grupoId, moneda.name()))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
            return cuerpo == null ? Optional.empty() : leer(cuerpo, grupoId, moneda);
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    /** La lectura de referencia del pacto: cualquier cosa fuera de forma es «no se pudo saber». */
    static Optional<Dinero> leer(JsonNode cuerpo, UUID grupoId, Moneda moneda) {
        var saldo = cuerpo.path("saldo");
        if (!grupoId.toString().equals(cuerpo.path("grupoId").asText(null))
                || !saldo.path("monto").isTextual()
                || !moneda.name().equals(saldo.path("moneda").asText(null))) {
            return Optional.empty();
        }
        try {
            var monto = new BigDecimal(saldo.path("monto").asText());
            if (monto.signum() < 0 || monto.scale() != 2) {
                return Optional.empty();
            }
            return Optional.of(Dinero.de(monto, moneda));
        } catch (NumberFormatException ilegible) {
            return Optional.empty();
        }
    }
}
