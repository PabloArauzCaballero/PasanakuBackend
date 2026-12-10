package bo.aportaya.kyc.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.kyc.dominio.puertos.CorreoConfirmado;
import bo.aportaya.kyc.dominio.puertos.TitularesDeIdentidad;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * H4.S3.M4 (AMB-F10, AMB-F5 a) · lo que kyc le pregunta a identidad: los titulares de los expedientes y si una
 * verificacion de correo ya se confirmo.
 *
 * <p><b>Quien firma.</b> La credencial de SERVICIO de kyc ({@code SERVICIO_KYC}, emitida por identidad y renovada
 * sola), nunca el token de quien esta en la peticion: el operador del backoffice no tiene por que poder leer titulares
 * de identidad, y el alta ni siquiera tiene sesion. La traza de la peticion viaja igual ({@link ClienteDeServicio}).
 *
 * <p><b>A nombre de quien se lee (P-F6-2, decision de Pablo 2026-12-04: «registrar con el operador»).</b> En la
 * consulta de titulares viaja ADEMAS el token de acceso de quien esta en la peticion de kyc (el operador del backoffice,
 * o la cuenta de servicio de entregas en el cotejo), en {@code Token-Del-Operador}: es el patron del token del usuario
 * reenviado ({@link ClienteDeServicio#propagarElToken}), en otra cabecera porque el {@code Authorization} es de la
 * credencial de servicio. identidad lo verifica con el JWKS y deja el rastro de la lectura a SU nombre. Sin ese token
 * (no hay sesion con un JWT) no sale ninguna peticion: {@code AP-CU01-13}, igual que sin credencial de servicio.
 *
 * <p><b>Cuando identidad no esta.</b> Tiempo maximo explicito y circuit breaker ({@link ClienteConCircuito}). Red
 * caida, timeout, 5xx, circuito abierto, una respuesta que no se puede leer o la falta de credencial terminan en el
 * MISMO {@code AP-CU01-13} (422): un error del contrato que el cliente sabe reintentar, nunca un 500 ni una respuesta
 * con datos a medias. No se registra nada de lo que viaja (nombres, telefonos, correos, tokens: regla 90.2.1).
 */
@Component
public class IdentidadPorHttp implements TitularesDeIdentidad, CorreoConfirmado {

    /** El tope de identificadores por pedido que acepta {@code /usuarios/titulares/consulta}. */
    static final int LOTE = 200;

    /** Donde viaja el token de quien origino la lectura (contrato {@code consultarTitulares} de identidad). */
    static final String CABECERA_DEL_OPERADOR = "Token-Del-Operador";

    static final CodigoError IDENTIDAD_NO_DISPONIBLE = CodigoError.de(1, 13);

    private static final Logger BITACORA = LoggerFactory.getLogger(IdentidadPorHttp.class);

    private final ClienteConCircuito identidad;
    private final CredencialDeServicio servicio;

    @Autowired
    public IdentidadPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.identidad}") String urlDeIdentidad,
            @Value("${aportaya.kyc.identidad.timeout:PT3S}") Duration tiempoMaximo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.identidad = new ClienteConCircuito(
                conTiempoMaximo(constructor, tiempoMaximo), urlDeIdentidad, "identidad", circuito);
        this.servicio = servicio;
    }

    /** El tiempo maximo propio de este cliente, explicito, y no solo el global de la plataforma (regla 98.2.1). */
    private static RestClient.Builder conTiempoMaximo(RestClient.Builder constructor, Duration tiempoMaximo) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(1));
        fabrica.setReadTimeout(tiempoMaximo);
        return constructor.clone().requestFactory(fabrica);
    }

    @Override
    public Map<UUID, Titular> de(Collection<UUID> usuarioIds) {
        return aNombreDe(usuarioIds, null);
    }

    /** AMB-F15: con el token reenviado (la persona del cotejo) si vino; si no, el de la peticion en curso. */
    @Override
    public Map<UUID, Titular> aNombreDe(Collection<UUID> usuarioIds, String reenviado) {
        List<UUID> pedidos = usuarioIds.stream().distinct().toList();
        Map<UUID, Titular> titulares = new LinkedHashMap<>();
        if (pedidos.isEmpty()) {
            return titulares;
        }
        String token = credencial();
        String operador = reenviado != null && !reenviado.isBlank() ? reenviado : tokenDelOperador();
        for (int desde = 0; desde < pedidos.size(); desde += LOTE) {
            List<UUID> lote = new ArrayList<>(pedidos.subList(desde, Math.min(desde + LOTE, pedidos.size())));
            Titular[] respuesta = llamar(rest -> rest.post()
                    .uri("/usuarios/titulares/consulta")
                    .headers(cabeceras -> firmar(cabeceras, token))
                    .header(CABECERA_DEL_OPERADOR, operador)
                    .body(Map.of("usuarioIds", lote))
                    .retrieve()
                    .body(Titular[].class));
            if (respuesta == null) {
                throw noDisponible("respuesta vacia");
            }
            for (Titular t : respuesta) {
                if (t != null && t.usuarioId() != null) {
                    titulares.put(t.usuarioId(), t);
                }
            }
        }
        return titulares;
    }

    @Override
    public void comprobar(UUID verificacionId, String correo) {
        String token = credencial();
        try {
            identidad.ejecutar(rest -> rest.post()
                    .uri("/usuarios/verificaciones/correo/{verificacionId}/comprobacion", verificacionId)
                    .headers(cabeceras -> firmar(cabeceras, token))
                    .body(Map.of("correo", correo))
                    .retrieve()
                    .toBodilessEntity());
        } catch (RestClientResponseException respondio) {
            if (respondio.getStatusCode().value() == 422) {
                // La respuesta de negocio de identidad: no existe, no esta confirmada o es de otro correo. Las tres
                // eran AP-CU01-09 cuando esto se leia de la base, y siguen siendolo.
                throw new ErrorDeNegocio(CodigoError.de(1, 9), "La verificacion no corresponde al correo indicado.");
            }
            throw noDisponible("respondio " + respondio.getStatusCode().value());
        } catch (RuntimeException otra) {
            throw noDisponible(otra.getClass().getSimpleName());
        }
    }

    private <T> T llamar(java.util.function.Function<RestClient, T> llamada) {
        try {
            return identidad.ejecutar(llamada);
        } catch (RestClientResponseException respondio) {
            throw noDisponible("respondio " + respondio.getStatusCode().value());
        } catch (RuntimeException otra) {
            throw noDisponible(otra.getClass().getSimpleName());
        }
    }

    /** El token de acceso verificado de la peticion en curso; sin el, no se pregunta (falla cerrado). */
    private static String tokenDelOperador() {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion != null && autenticacion.getPrincipal() instanceof Jwt jwt) {
            return jwt.getTokenValue();
        }
        throw noDisponible("sin operador en la peticion");
    }

    private String credencial() {
        return servicio.vigente().orElseThrow(() -> noDisponible("sin credencial de servicio"));
    }

    /** La traza de la peticion en curso y, encima, la credencial de servicio de kyc (pisa cualquier otro Bearer). */
    private static void firmar(HttpHeaders cabeceras, String token) {
        ClienteDeServicio.propagarElToken(cabeceras);
        cabeceras.setBearerAuth(token);
    }

    private static ErrorDeNegocio noDisponible(String motivo) {
        // Solo el motivo tecnico: ni identificadores de personas ni lo que viajaba.
        BITACORA.warn("identidad no disponible para kyc: {}", motivo);
        return new ErrorDeNegocio(
                IDENTIDAD_NO_DISPONIBLE,
                "No pudimos consultar los datos de identidad en este momento. Proba de nuevo en unos minutos.");
    }
}
