package bo.aportaya.identidad.infraestructura.clientes;

import bo.aportaya.identidad.dominio.BorradorOnboardingDatos;
import bo.aportaya.identidad.dominio.DocumentoDeIdentidad;
import bo.aportaya.identidad.dominio.puertos.AprobadasEnKyc;
import bo.aportaya.identidad.dominio.puertos.ExpedienteEnKyc;
import bo.aportaya.identidad.infraestructura.EmisorParaKyc;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * H4.S3.M4 · el adaptador de {@link ExpedienteEnKyc}: las rutas internas {@code /kyc/...} de {@code kyc.yaml}.
 *
 * <p><b>Quien firma.</b> Estas llamadas salen sin una persona detras (el alta corre sin sesion), asi que van con la
 * credencial de servicio de identidad ({@code SERVICIO_IDENTIDAD}, {@link EmisorParaKyc#deServicio}): un token de dos
 * minutos que identidad firma para si misma. kyc solo atiende esas rutas a ese rol (98.6).
 *
 * <p><b>Toda llamada remota falla (98.2).</b> Tiempo maximo (el {@code RestClient.Builder} de la plataforma) y circuit
 * breaker ({@link ClienteConCircuito}). Red caida, timeout, 5xx o circuito abierto: {@code AP-CU01-13}
 * (DEPENDIENTE_NO_DISPONIBLE), un error del contrato y no un 500. Un 422 de kyc se devuelve tal cual: es una respuesta
 * del negocio (documento de otra persona = {@code AP-CU01-03}, campo documento). Ningun dato de la llamada va al log.
 */
@Component
public class KycPorHttp implements ExpedienteEnKyc, AprobadasEnKyc {

    private static final Logger BITACORA = LoggerFactory.getLogger(KycPorHttp.class);

    /** El proceso del sistema que firma: el mismo «usuario» del contexto del alta (UsuariosController). */
    static final UUID PROCESO_DE_ALTA = UUID.fromString("00000000-0000-4000-8000-000000000001");

    static final Duration VIGENCIA_DEL_TOKEN = Duration.ofMinutes(2);

    private final ClienteConCircuito kyc;
    private final EmisorParaKyc emisor;

    @Autowired
    public KycPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.kyc}") String urlDeKyc,
            ConfiguracionDeCircuito circuito,
            EmisorParaKyc emisor) {
        this.kyc = new ClienteConCircuito(constructor, urlDeKyc, "kyc", circuito);
        this.emisor = emisor;
    }

    @Override
    public boolean documentoDisponible(String hashNumero, String lugarExpedicion, UUID exceptoUsuarioId) {
        return consultarDocumento(hashNumero, lugarExpedicion, exceptoUsuarioId).libre();
    }

    @Override
    public DisponibilidadDelDocumento consultarDocumento(
            String hashNumero, String lugarExpedicion, UUID exceptoUsuarioId) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("hashNumero", hashNumero);
        if (lugarExpedicion != null) cuerpo.put("lugarExpedicion", lugarExpedicion);
        if (exceptoUsuarioId != null) cuerpo.put("exceptoUsuarioId", exceptoUsuarioId);
        var respuesta = llamar("consultar disponibilidad del documento", rest -> rest.post()
                .uri("/kyc/documentos/disponibilidad")
                .headers(this::firmado)
                .body(cuerpo)
                .retrieve()
                .body(Disponibilidad.class));
        boolean libre = respuesta != null && Boolean.TRUE.equals(respuesta.disponible());
        return new DisponibilidadDelDocumento(
                libre, libre || respuesta == null ? Optional.empty() : Optional.ofNullable(respuesta.titularId()));
    }

    @Override
    public UUID registrarDocumentoDelAlta(UUID usuarioId, DocumentoDeIdentidad documento, String numeroCifrado) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("tipo", documento.tipo().name());
        cuerpo.put("hashNumero", documento.hashNumero());
        cuerpo.put("numeroCifrado", numeroCifrado);
        cuerpo.put("paisEmision", documento.paisEmision());
        if (documento.lugarExpedicion() != null) cuerpo.put("lugarExpedicion", documento.lugarExpedicion());
        if (documento.fechaExpiracion() != null)
            cuerpo.put("fechaExpiracion", documento.fechaExpiracion().toString());
        if (documento.huella() != null) {
            cuerpo.put("huellaNumero", documento.huella().numero());
            if (documento.huella().completa() != null)
                cuerpo.put("huellaCompleta", documento.huella().completa());
            cuerpo.put("huellaClave", documento.huella().claveId());
        }
        var abierta = llamar("registrar el documento del alta", rest -> rest.post()
                .uri("/kyc/altas/{usuarioId}/documento", usuarioId)
                .headers(this::firmado)
                // Clave estable por persona: el reintento de ESTA alta es la misma operacion para kyc.
                .header("Idempotency-Key", usuarioId.toString())
                .body(cuerpo)
                .retrieve()
                .body(Abierta.class));
        if (abierta == null || abierta.verificacionId() == null) {
            throw noDisponible();
        }
        return abierta.verificacionId();
    }

    @Override
    public BorradorDelAlta borradorDelAlta(String correo, UUID usuarioIncompleto) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("correo", correo);
        if (usuarioIncompleto != null) cuerpo.put("usuarioId", usuarioIncompleto);
        var deKyc = llamar("consultar el borrador del alta", rest -> rest.post()
                .uri("/kyc/borradores/consulta")
                .headers(this::firmado)
                .body(cuerpo)
                .retrieve()
                .body(RespuestaDeBorrador.class));
        if (deKyc == null) {
            return BorradorDelAlta.vacio();
        }
        return new BorradorDelAlta(
                Optional.ofNullable(deKyc.borrador()),
                Optional.ofNullable(deKyc.documento())
                        .map(d -> new DocumentoResumido(d.tipo(), d.lugarExpedicion(), d.fechaExpiracion())));
    }

    @Override
    public void eliminarBorrador(String correo) {
        llamar("eliminar el borrador del alta", rest -> rest.post()
                .uri("/kyc/borradores/eliminacion")
                .headers(this::firmado)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(Map.of("correo", correo))
                .retrieve()
                .toBodilessEntity());
    }

    @Override
    public List<Aprobada> aprobadasVigentes(Collection<UUID> usuarioIds) {
        var respuesta = llamar("consultar las aprobadas vigentes", rest -> rest.post()
                .uri("/kyc/verificaciones/aprobadas-vigentes")
                .headers(this::firmado)
                .body(Map.of("usuarioIds", usuarioIds))
                .retrieve()
                .body(AprobadasVigentes.class));
        if (respuesta == null || respuesta.aprobadas() == null) {
            throw noDisponible();
        }
        return respuesta.aprobadas();
    }

    private void firmado(HttpHeaders cabeceras) {
        ClienteDeServicio.propagarElToken(cabeceras);
        cabeceras.setBearerAuth(
                emisor.deServicio(PROCESO_DE_ALTA, VIGENCIA_DEL_TOKEN).token());
    }

    private <T> T llamar(String que, java.util.function.Function<RestClient, T> llamada) {
        try {
            return kyc.ejecutar(llamada);
        } catch (RestClientResponseException respondio) {
            if (respondio.getStatusCode().value() == 422) {
                throw delContrato(respondio);
            }
            BITACORA.warn("kyc respondio {} al {}", respondio.getStatusCode().value(), que);
            throw noDisponible();
        } catch (RuntimeException noRespondio) {
            BITACORA.warn(
                    "kyc no respondio al {}: {}", que, noRespondio.getClass().getSimpleName());
            throw noDisponible();
        }
    }

    /** El 422 de kyc: hoy solo puede ser el documento de otra persona (AP-CU01-03) o una regla del expediente. */
    private static ErrorDeNegocio delContrato(RestClientResponseException respondio) {
        ErrorDeKyc error;
        try {
            error = respondio.getResponseBodyAs(ErrorDeKyc.class);
        } catch (RuntimeException ilegible) {
            return noDisponible();
        }
        if (error == null || error.codigo() == null || !error.codigo().matches("AP-CU01-\\d{2}")) {
            return noDisponible();
        }
        int numero = Integer.parseInt(error.codigo().substring("AP-CU01-".length()));
        if (numero == 3) {
            return new ErrorDeNegocio(
                    CodigoError.de(1, 3),
                    "Ya hay una cuenta con ese documento. Podes recuperar el acceso.",
                    Map.of("campo", "documento"));
        }
        return new ErrorDeNegocio(CodigoError.de(1, numero), error.mensaje() == null ? "" : error.mensaje());
    }

    static ErrorDeNegocio noDisponible() {
        return new ErrorDeNegocio(
                CodigoError.de(1, 13),
                "No pudimos completar tu registro en este momento. Volve a intentar en unos minutos.");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Disponibilidad(Boolean disponible, UUID titularId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record AprobadasVigentes(List<Aprobada> aprobadas) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Abierta(UUID verificacionId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Resumido(String tipo, String lugarExpedicion, LocalDate fechaExpiracion) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RespuestaDeBorrador(BorradorOnboardingDatos borrador, Resumido documento) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ErrorDeKyc(String codigo, String mensaje) {}
}
