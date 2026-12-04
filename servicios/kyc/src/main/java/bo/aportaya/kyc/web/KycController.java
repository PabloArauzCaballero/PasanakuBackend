package bo.aportaya.kyc.web;

import bo.aportaya.kyc.aplicacion.BorradoresDelAlta;
import bo.aportaya.kyc.aplicacion.DocumentosDelAlta;
import bo.aportaya.kyc.web.generado.KycApi;
import bo.aportaya.kyc.web.generado.modelo.BorradorDelAlta;
import bo.aportaya.kyc.web.generado.modelo.ConsultaDeBorrador;
import bo.aportaya.kyc.web.generado.modelo.ConsultaDeDocumento;
import bo.aportaya.kyc.web.generado.modelo.DisponibilidadDeDocumento;
import bo.aportaya.kyc.web.generado.modelo.DocumentoDelAlta;
import bo.aportaya.kyc.web.generado.modelo.DocumentoResumido;
import bo.aportaya.kyc.web.generado.modelo.VerificacionAbierta;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * H4.S3.M4 (AMB-F5, AMB-F11) · las operaciones INTERNAS de kyc ({@code /kyc/...}): las llama solo identidad, con su
 * credencial de servicio ({@code SERVICIO_IDENTIDAD}). Cualquier otra sesion recibe 403 y la falta de token 401, antes
 * de tocar nada (la guardia de permiso decide primero).
 *
 * <p>Ninguna lleva datos de personas en la URL (regla 90.2.2): el documento viaja hasheado y cifrado en el cuerpo, y el
 * correo del borrador tambien en el cuerpo. La unica ruta con identificador es la del alta, y es un UUID.
 */
@RestController
public class KycController implements KycApi {

    private final DocumentosDelAlta documentos;
    private final BorradoresDelAlta borradores;

    public KycController(DocumentosDelAlta documentos, BorradoresDelAlta borradores) {
        this.documentos = documentos;
        this.borradores = borradores;
    }

    /** Si el documento esta libre, ANTES de que identidad cree la cuenta (AMB-F11). */
    @Override
    @Permiso("SERVICIO_IDENTIDAD")
    public ResponseEntity<DisponibilidadDeDocumento> consultarDisponibilidadDeDocumento(ConsultaDeDocumento cuerpo) {
        Traza.marcarCasoDeUso("CU-01", "disponibilidad-documento");
        boolean libre = documentos.disponible(
                cuerpo.getHashNumero(),
                cuerpo.getLugarExpedicion() == null
                        ? null
                        : cuerpo.getLugarExpedicion().getValue(),
                cuerpo.getExceptoUsuarioId(),
                Traza.actual());
        return ResponseEntity.ok(new DisponibilidadDeDocumento(libre));
    }

    /** El documento del alta: 201 si abrio la verificacion, 200 si era un reintento de la misma persona. */
    @Override
    @Permiso("SERVICIO_IDENTIDAD")
    public ResponseEntity<VerificacionAbierta> registrarDocumentoDelAlta(
            UUID usuarioId, UUID idempotencyKey, DocumentoDelAlta cuerpo) {
        Traza.marcarCasoDeUso("CU-01", usuarioId.toString());
        var registro = documentos.registrar(
                usuarioId, MapeoDelAlta.documentoDelAlta(cuerpo), cuerpo.getNumeroCifrado(), Traza.actual());
        return ResponseEntity.status(registro.creado() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(new VerificacionAbierta(registro.verificacionId()));
    }

    /** El borrador vigente de ese correo y, si identidad conoce la cuenta incompleta, su documento sin el numero. */
    @Override
    @Permiso("SERVICIO_IDENTIDAD")
    public ResponseEntity<BorradorDelAlta> consultarBorradorDelAlta(ConsultaDeBorrador cuerpo) {
        Traza.marcarCasoDeUso("CU-01", "consultar-borrador");
        var loDelAlta = borradores.consultar(cuerpo.getCorreo(), cuerpo.getUsuarioId(), Traza.actual());
        var salida = new BorradorDelAlta();
        loDelAlta.borrador().ifPresent(b -> salida.setBorrador(MapeoDelBorrador.aModelo(b)));
        loDelAlta.documento().ifPresent(d -> {
            var resumen = new DocumentoResumido();
            resumen.setTipo(d.tipo());
            resumen.setLugarExpedicion(d.lugarExpedicion());
            resumen.setFechaExpiracion(d.fechaExpiracion());
            salida.setDocumento(resumen);
        });
        return ResponseEntity.ok(salida);
    }

    /** Idempotente: borrar un borrador que ya no esta tambien es 204. */
    @Override
    @Permiso("SERVICIO_IDENTIDAD")
    public ResponseEntity<Void> eliminarBorradorDelAlta(UUID idempotencyKey, ConsultaDeBorrador cuerpo) {
        Traza.marcarCasoDeUso("CU-01", "eliminar-borrador");
        borradores.eliminar(cuerpo.getCorreo(), Traza.actual());
        return ResponseEntity.noContent().build();
    }
}
