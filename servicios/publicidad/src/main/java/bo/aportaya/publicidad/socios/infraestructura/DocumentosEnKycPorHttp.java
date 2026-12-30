package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.socios.dominio.DocumentosEnKyc;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@link DocumentosEnKyc} por {@code POST /kyc/documentos/comparacion}, con la identidad de SERVICIO de publicidad. Los documentos
 * van en el cuerpo, de a {@value #POR_PEDIDO}. FALLBACK declarado (falla cerrado): si un pedido no se contesta bien, no se
 * contesta nada. En la bitacora nunca va un documento.
 */
@Component
public class DocumentosEnKycPorHttp implements DocumentosEnKyc {

    /** El tope de {@code ComparacionDeDocumento} en el contrato de kyc. */
    static final int POR_PEDIDO = 20;

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    public DocumentosEnKycPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.kyc}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor.clone(), url, "kyc-documentos", circuito);
        this.servicio = servicio;
    }

    @Override
    public Optional<Comparacion> comparar(UUID usuarioId, List<String> documentos) {
        var peor = Comparacion.DISTINTO;
        // Sin documentos que comparar igual se pregunta, con uno sin letras ni numeros: no coincide con nada y kyc
        // contesta si la
        // persona tiene un documento comparable (SIN_COMPARAR si no).
        var pedidos = documentos.isEmpty() ? List.of("-") : documentos;
        for (int i = 0; i < pedidos.size(); i += POR_PEDIDO) {
            var parte = pedir(usuarioId, pedidos.subList(i, Math.min(i + POR_PEDIDO, pedidos.size())));
            if (parte.isEmpty() || parte.get().coincide()) {
                return parte;
            }
            peor = parte.get() == Comparacion.SIN_COMPARAR ? Comparacion.SIN_COMPARAR : peor;
        }
        return Optional.of(peor);
    }

    private Optional<Comparacion> pedir(UUID usuarioId, List<String> documentos) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            JsonNode r = cliente.ejecutar(rest -> rest.post()
                    .uri("/kyc/documentos/comparacion")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .body(Map.of("usuarioId", usuarioId.toString(), "documentos", documentos))
                    .retrieve()
                    .body(JsonNode.class));
            return Optional.of(Comparacion.valueOf(r.path("resultado").asText()));
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }
}
