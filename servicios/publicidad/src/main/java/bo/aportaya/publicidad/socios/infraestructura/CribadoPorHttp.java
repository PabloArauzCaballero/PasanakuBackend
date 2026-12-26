package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@link CribadoDeCumplimiento} por {@code POST /cribados} de cumplimiento 1.2.0 ({@code cribarContraparte}), con la
 * identidad de SERVICIO ({@code SERVICIO_PUBLICIDAD}) y la MISMA {@code Idempotency-Key} del pedido. Razon social y NIT
 * van en el cuerpo, nunca en la URL ni en la bitacora (regla 90.2.2). FALLBACK (falla cerrado): cualquier cosa que no
 * sea un 2xx con un cribado de ESE socio y un resultado del enumerado → vacio (503 AP-CU143-08 arriba).
 */
@Component
public class CribadoPorHttp implements CribadoDeCumplimiento {

    private static final Set<String> RESULTADOS =
            Set.of("SIN_COINCIDENCIA", "COINCIDENCIA_POTENCIAL", "CONFIRMADA", "DESCARTADA");

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    public CribadoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.cumplimiento}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor.clone(), url, "cumplimiento", circuito);
        this.servicio = servicio;
    }

    @Override
    public Optional<Cribado> cribar(Pedido pedido, String clave) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("tipoContraparte", "PERSONA_JURIDICA");
        cuerpo.put("referenciaId", pedido.socioId().toString());
        cuerpo.put("razonSocial", pedido.razonSocial());
        cuerpo.put("nit", pedido.nit());
        if (pedido.representante() != null) {
            cuerpo.put(
                    "representanteUsuarioId", pedido.representante().usuarioId().toString());
            cuerpo.put("representanteNombre", pedido.representante().nombre());
        }
        if (pedido.beneficiario() != null) {
            cuerpo.put(
                    "beneficiario",
                    Map.of(
                            "nombre", pedido.beneficiario().nombre(),
                            "documento", pedido.beneficiario().documento()));
        }
        JsonNode r;
        try {
            r = cliente.ejecutar(rest -> rest.post()
                    .uri("/cribados")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .header("Idempotency-Key", clave)
                    .body(cuerpo)
                    .retrieve()
                    .body(JsonNode.class));
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
        return leer(r, pedido.socioId());
    }

    static Optional<Cribado> leer(JsonNode r, UUID socioId) {
        if (r == null
                || !socioId.toString().equals(r.path("referenciaId").asText(null))
                || !RESULTADOS.contains(r.path("resultado").asText(""))) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Cribado(
                    UUID.fromString(r.path("cribadoId").asText()),
                    r.path("resultado").asText(),
                    r.path("listasSimuladas").asBoolean(true))); // si no lo dice, no se da por real
        } catch (IllegalArgumentException noEsUuid) {
            return Optional.empty();
        }
    }
}
