package bo.aportaya.organizador.infraestructura;

import bo.aportaya.organizador.dominio.DiligenciasReforzadas;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * R-UIF-09 (H4.S3.M4) · la diligencia reforzada preguntada a {@code kyc} por su contrato
 * ({@code POST /kyc/diligencias-reforzadas/comprobacion}) en vez de una FK a su base (regla 98.1.1).
 *
 * <p>Con la identidad de SERVICIO de organizador ({@code SERVICIO_ORGANIZADOR}, ADR-024), nunca con el token de quien
 * postula (regla 98.6): una persona no tiene por que poder preguntarle a kyc por verificaciones. La traza de la peticion
 * viaja igual ({@link ClienteDeServicio#propagarElToken}). Tiempo maximo explicito (regla 98.2.1) y circuit breaker
 * ({@link ClienteConCircuito}); sin reintento: la consulta no escribe y la repite quien postula.
 *
 * <p>FALLBACK declarado (falla CERRADO): sin credencial, red caida, timeout, circuito abierto, cualquier 4xx o 5xx, un
 * cuerpo ilegible o un nivel fuera del enumerado terminan en {@code AP-CU90-07} (422): un error del contrato que se
 * reintenta, nunca un 500 ni una postulacion aceptada a ciegas. No se registra nada de lo que viaja (regla 90.2.1).
 */
@Component
public class KycPorHttp implements DiligenciasReforzadas {

    static final CodigoError KYC_NO_DISPONIBLE = CodigoError.de(90, 7);

    private static final Set<String> NIVELES = Set.of("NINGUNO", "BASICO", "INTERMEDIO", "AVANZADO");
    private static final Logger BITACORA = LoggerFactory.getLogger(KycPorHttp.class);

    private final ClienteConCircuito kyc;
    private final CredencialDeServicio servicio;

    @Autowired
    public KycPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.kyc}") String urlDeKyc,
            @Value("${aportaya.organizador.kyc.timeout:PT3S}") Duration tiempoMaximo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.kyc = new ClienteConCircuito(conTiempoMaximo(constructor, tiempoMaximo), urlDeKyc, "kyc", circuito);
        this.servicio = servicio;
    }

    /** El tiempo maximo propio de este cliente, explicito, y no solo el global de la plataforma (regla 98.2.1). */
    private static RestClient.Builder conTiempoMaximo(RestClient.Builder constructor, Duration tiempoMaximo) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(1));
        fabrica.setReadTimeout(tiempoMaximo);
        return constructor.clone().requestFactory(fabrica);
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia {@code kyc}. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return kyc.estado();
    }

    @Override
    public Comprobacion comprobar(UUID verificacionId, UUID usuarioId) {
        String token = servicio.vigente().orElseThrow(() -> noDisponible("sin credencial de servicio"));
        JsonNode cuerpo;
        try {
            cuerpo = kyc.ejecutar(rest -> rest.post()
                    .uri("/kyc/diligencias-reforzadas/comprobacion")
                    .headers(cabeceras -> {
                        ClienteDeServicio.propagarElToken(cabeceras);
                        cabeceras.setBearerAuth(token);
                    })
                    .body(Map.of("verificacionId", verificacionId, "usuarioId", usuarioId))
                    .retrieve()
                    .body(JsonNode.class));
        } catch (RuntimeException noSePudo) {
            throw noDisponible(noSePudo.getClass().getSimpleName());
        }
        return leer(cuerpo);
    }

    /** La lectura de referencia del contrato: cualquier cosa fuera de forma es «no se pudo saber». */
    static Comprobacion leer(JsonNode cuerpo) {
        if (cuerpo == null
                || !cuerpo.path("existe").isBoolean()
                || !cuerpo.path("aprobada").isBoolean()
                || !cuerpo.path("delTitular").isBoolean()) {
            throw noDisponible("respuesta fuera del contrato");
        }
        String nivel = cuerpo.hasNonNull("nivel") ? cuerpo.get("nivel").asText() : null;
        if (nivel != null && !NIVELES.contains(nivel)) {
            throw noDisponible("nivel fuera del contrato");
        }
        return new Comprobacion(
                cuerpo.get("existe").asBoolean(),
                cuerpo.get("aprobada").asBoolean(),
                cuerpo.get("delTitular").asBoolean(),
                nivel);
    }

    private static ErrorDeNegocio noDisponible(String motivo) {
        // Solo el motivo tecnico: ni identificadores de personas ni lo que viajaba.
        BITACORA.warn("kyc no disponible para organizador: {}", motivo);
        return new ErrorDeNegocio(
                KYC_NO_DISPONIBLE,
                "No pudimos comprobar tu diligencia reforzada en este momento. Proba de nuevo en unos minutos.");
    }
}
