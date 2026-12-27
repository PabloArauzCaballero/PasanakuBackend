package bo.aportaya.aportes.infraestructura.clientes;

import bo.aportaya.aportes.aplicacion.TitularDeLaCuota;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Le pregunta a {@code grupos} de quien es una cuota ({@code consultarTitularDelParticipante}), con la identidad de servicio de
 * {@code aportes}: quien aprueba un reembolso no tiene por que ser participante. Todo lo que no sea un 200 legible de ESE
 * participante es vacio, y quien pregunta no aprueba (falla cerrado).
 */
@Component
public class TitularDeLaCuotaPorHttp implements TitularDeLaCuota {

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    public TitularDeLaCuotaPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, url, "grupos-titular", circuito);
        this.servicio = servicio;
    }

    @Override
    public Optional<UUID> usuarioDe(UUID participanteId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(cliente.ejecutar(rest -> rest.get()
                            .uri("/grupos/participantes/{id}/titular", participanteId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                            .retrieve()
                            .body(Respuesta.class)))
                    .filter(r -> participanteId.equals(r.participanteId()))
                    .map(Respuesta::usuarioId);
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    private record Respuesta(UUID participanteId, UUID usuarioId) {}
}
