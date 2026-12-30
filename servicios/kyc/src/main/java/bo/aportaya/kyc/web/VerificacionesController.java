package bo.aportaya.kyc.web;

import bo.aportaya.kyc.aplicacion.CU02RevisarExpediente;
import bo.aportaya.kyc.dominio.ExpedienteDeIdentidad;
import bo.aportaya.kyc.dominio.MotivoDeLectura;
import bo.aportaya.kyc.dominio.TitularOfuscado;
import bo.aportaya.kyc.web.generado.IdentidadApi;
import bo.aportaya.kyc.web.generado.modelo.CaraDelExpediente;
import bo.aportaya.kyc.web.generado.modelo.DecisionDeVerificacion;
import bo.aportaya.kyc.web.generado.modelo.EnlaceDeFoto;
import bo.aportaya.kyc.web.generado.modelo.ExpedienteEnRevision;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.RestController;

/**
 * El portal de riesgo: la cola de expedientes, las fotos y la decision.
 *
 * <p>Las tres operaciones exigen permiso y ninguna es publica. Ver la foto de la
 * cedula de alguien es leer un dato personal sensible; decidir sobre su identidad le
 * abre o le cierra la billetera.
 *
 * <p>H4.S3.M4: se mudo de identidad con las mismas rutas publicas ({@code /identidad/verificaciones*}, Kong las manda a
 * kyc). Ya no hereda de {@code RutasDeContactoEnGrupo}: implementa la {@code IdentidadApi} de kyc, que solo tiene estas
 * cuatro operaciones. La respuesta de la decision se arma con {@link CU02RevisarExpediente#expediente}, que pide a
 * identidad UN titular, en vez de releer la cola entera.
 */
@RestController
public class VerificacionesController implements IdentidadApi {

    private final CU02RevisarExpediente revision;
    private final SesionDeLaPeticion sesion;

    public VerificacionesController(CU02RevisarExpediente revision, SesionDeLaPeticion sesion) {
        this.revision = revision;
        this.sesion = sesion;
    }

    /** Ver las fotos del documento y al titular sin ofuscar. Lo tienen los cargos de Cumplimiento (condicion 116). */
    private static final String VER_DOCUMENTO = "DOCUMENTO_IDENTIDAD_VER";

    /**
     * El mismo permiso que decidir: trabajar la cola. Quien ademas no tiene {@link #VER_DOCUMENTO} (la administracion
     * de la plataforma) recibe el expediente con el titular ofuscado, y las fotos no se las sirve nadie.
     */
    @Override
    @Permiso("VERIFICACION_RESOLVER")
    public ResponseEntity<List<ExpedienteEnRevision>> listarVerificaciones(String estado) {
        var expedientes = revision.cola(estado, ip(), sesion.actual());
        var niveles = revision.niveles(expedientes, sesion.actual());
        List<ExpedienteEnRevision> cola = expedientes.stream()
                .map(e -> aSalida(e, niveles.get(e.verificacionId())))
                .toList();
        return ResponseEntity.ok(cola);
    }

    /** Las cinco caras que el contrato declara; cualquier otra no existe. */
    private static final Set<String> CARAS =
            Set.of("ANVERSO", "REVERSO", "SELFIE", "PERFIL_IZQUIERDO", "PERFIL_DERECHO");

    @Override
    @Permiso("DOCUMENTO_IDENTIDAD_VER")
    public ResponseEntity<EnlaceDeFoto> verFotoDelExpediente(UUID verificacionId, String cara, String motivo) {
        // El contrato declara el enum, pero la interfaz generada lo entrega como texto: sin
        // esta guarda una cara inventada llegaba hasta la consulta y salia un 500 —un dato
        // que el borde tenia que rechazar, convertido en error del servidor—.
        if (!CARAS.contains(cara)) {
            throw new ErrorDeDominio("La cara del documento no existe: " + cara);
        }
        var enlace = revision.foto(verificacionId, cara, motivoDe(motivo), ip(), sesion.actual());
        return ResponseEntity.ok(new EnlaceDeFoto().url(enlace.url()).vigenteHasta(enlace.vigenteHasta()));
    }

    /**
     * Los bytes, no el enlace. El almacen no es publico —red interna, sin puerto ni
     * dominio— asi que la URL prefirmada de arriba sirve entre servicios y es
     * inservible en un navegador. Aca la sirve el servicio dueno, despues de validar
     * sesion y permiso, que es lo que manda el ADR-034.
     */
    @Override
    @Permiso("DOCUMENTO_IDENTIDAD_VER")
    public ResponseEntity<org.springframework.core.io.Resource> verContenidoDeFoto(
            UUID verificacionId, String cara, String motivo) {
        if (!CARAS.contains(cara)) {
            throw new ErrorDeDominio("La cara del documento no existe: " + cara);
        }
        var contenido = revision.contenido(verificacionId, cara, motivoDe(motivo), ip(), sesion.actual());
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        contenido.tipoMime() == null ? "application/octet-stream" : contenido.tipoMime()))
                .contentLength(contenido.bytes())
                // `no-store`: una cedula no se queda en la cache del navegador ni en la
                // de ningun intermediario. El enlace muere con la respuesta.
                .header("Cache-Control", "no-store")
                .body(new org.springframework.core.io.InputStreamResource(contenido.datos()));
    }

    // Decision del dueno: decide una identidad solo quien puede ver el documento. Se piden los dos permisos.
    @Override
    @Permiso("VERIFICACION_RESOLVER")
    public ResponseEntity<ExpedienteEnRevision> resolverVerificacion(
            UUID verificacionId, UUID idempotencyKey, DecisionDeVerificacion cuerpo) {
        if (!sesion.permisos().contains(VER_DOCUMENTO)) {
            throw new AccessDeniedException("falta " + VER_DOCUMENTO);
        }
        revision.resolver(verificacionId, cuerpo.getDecision().getValue(), cuerpo.getMotivo(), sesion.actual());
        var decidido = revision.expediente(verificacionId, ip(), sesion.actual());
        return ResponseEntity.ok(aSalida(
                decidido, revision.niveles(List.of(decidido), sesion.actual()).get(verificacionId)));
    }

    /** Como la cara: el contrato declara la lista, pero la interfaz generada la entrega como texto. */
    private static MotivoDeLectura motivoDe(String motivo) {
        try {
            return MotivoDeLectura.valueOf(motivo);
        } catch (IllegalArgumentException e) {
            throw new ErrorDeDominio("El motivo de lectura no existe");
        }
    }

    private ExpedienteEnRevision aSalida(ExpedienteDeIdentidad e, String nivel) {
        boolean completo = sesion.permisos().contains(VER_DOCUMENTO);
        var salida = new ExpedienteEnRevision()
                .verificacionId(e.verificacionId())
                .usuarioId(e.usuarioId())
                .nivelSolicitado(nivel == null ? null : ExpedienteEnRevision.NivelSolicitadoEnum.fromValue(nivel))
                .nombreCompleto(completo ? e.nombreCompleto() : TitularOfuscado.nombre(e.nombreCompleto()))
                .telefono(completo ? e.telefono() : TitularOfuscado.telefono(e.telefono()))
                .correo(completo ? e.correo() : TitularOfuscado.correo(e.correo()))
                .fechaNacimiento(completo ? e.fechaNacimiento() : null)
                .edad(completo ? e.edad() : null)
                .documento(e.documento())
                .estado(ExpedienteEnRevision.EstadoEnum.fromValue(e.estado()))
                .iniciadaEn(e.iniciadaEn())
                .resueltaEn(e.resueltaEn())
                .motivoRechazo(e.motivoRechazo())
                .fechaExpiracionDocumento(e.fechaExpiracionDocumento())
                .documentoVigente(revision.documentoVigente(e));
        e.fotos().forEach(f -> salida.addFotosItem(CaraDelExpediente.fromValue(f)));
        return salida;
    }

    /** Desde donde se lee: va a la bitacora de lectura (regla 90.2.7), nunca al log. Patron de entregas. */
    private static String ip() {
        return ((org.springframework.web.context.request.ServletRequestAttributes)
                        org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes())
                .getRequest()
                .getRemoteAddr();
    }
}
