package bo.aportaya.kyc.web;

import bo.aportaya.kyc.aplicacion.BorradoresDelAlta;
import bo.aportaya.kyc.aplicacion.CompararDocumento;
import bo.aportaya.kyc.aplicacion.CompararDocumentosDeListas;
import bo.aportaya.kyc.aplicacion.ControlDeHuellas;
import bo.aportaya.kyc.aplicacion.DocumentosDelAlta;
import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.kyc.web.generado.KycApi;
import bo.aportaya.kyc.web.generado.modelo.AprobadaVigente;
import bo.aportaya.kyc.web.generado.modelo.AprobadasVigentes;
import bo.aportaya.kyc.web.generado.modelo.BorradorDelAlta;
import bo.aportaya.kyc.web.generado.modelo.CoincidenciaDeDocumento;
import bo.aportaya.kyc.web.generado.modelo.CoincidenciasDeDocumentos;
import bo.aportaya.kyc.web.generado.modelo.ComparacionDeDocumento;
import bo.aportaya.kyc.web.generado.modelo.ConjuntoDePersonas;
import bo.aportaya.kyc.web.generado.modelo.ConsultaDeAprobadasVigentes;
import bo.aportaya.kyc.web.generado.modelo.ConsultaDeBorrador;
import bo.aportaya.kyc.web.generado.modelo.ConsultaDeDiligenciaReforzada;
import bo.aportaya.kyc.web.generado.modelo.ConsultaDeDocumento;
import bo.aportaya.kyc.web.generado.modelo.DiligenciaReforzada;
import bo.aportaya.kyc.web.generado.modelo.DisponibilidadDeDocumento;
import bo.aportaya.kyc.web.generado.modelo.DocumentoDelAlta;
import bo.aportaya.kyc.web.generado.modelo.DocumentoResumido;
import bo.aportaya.kyc.web.generado.modelo.DocumentosDeListas;
import bo.aportaya.kyc.web.generado.modelo.ResultadoDeComparacion;
import bo.aportaya.kyc.web.generado.modelo.VerificacionAbierta;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * H4.S3.M4 (AMB-F5, AMB-F11) · las operaciones INTERNAS de kyc ({@code /kyc/...}): las del alta las llama solo
 * identidad, con su credencial de servicio ({@code SERVICIO_IDENTIDAD}); la de diligencia reforzada (R-UIF-09) solo
 * organizador ({@code SERVICIO_ORGANIZADOR}); la comparacion de un documento, solo publicidad; las de las listas, solo cumplimiento. Cualquier otra sesion recibe 403 y la falta de token 401, antes de tocar
 * nada (la guardia de permiso decide primero).
 *
 * <p>Ninguna lleva datos de personas en la URL (regla 90.2.2): el documento viaja hasheado y cifrado en el cuerpo, y el
 * correo del borrador tambien en el cuerpo. La unica ruta con identificador es la del alta, y es un UUID.
 */
@RestController
public class KycController implements KycApi {

    private final DocumentosDelAlta documentos;
    private final BorradoresDelAlta borradores;
    private final LecturasDelExpediente lecturas;
    private final CompararDocumento comparacion;
    private final ControlDeHuellas huellas;
    private final CompararDocumentosDeListas comparacionDeListas;
    private final SesionDeLaPeticion sesion;

    public KycController(
            DocumentosDelAlta documentos,
            BorradoresDelAlta borradores,
            LecturasDelExpediente lecturas,
            CompararDocumento comparacion,
            ControlDeHuellas huellas,
            CompararDocumentosDeListas comparacionDeListas,
            SesionDeLaPeticion sesion) {
        this.documentos = documentos;
        this.borradores = borradores;
        this.lecturas = lecturas;
        this.comparacion = comparacion;
        this.comparacionDeListas = comparacionDeListas;
        this.huellas = huellas;
        this.sesion = sesion;
    }

    /** Si el documento esta libre, ANTES de que identidad cree la cuenta (AMB-F11). */
    @Override
    @Permiso("SERVICIO_IDENTIDAD")
    public ResponseEntity<DisponibilidadDeDocumento> consultarDisponibilidadDeDocumento(ConsultaDeDocumento cuerpo) {
        Traza.marcarCasoDeUso("CU-01", "disponibilidad-documento");
        var disponibilidad = documentos.disponibilidad(
                cuerpo.getHashNumero(),
                cuerpo.getLugarExpedicion() == null
                        ? null
                        : cuerpo.getLugarExpedicion().getValue(),
                cuerpo.getExceptoUsuarioId(),
                Traza.actual());
        return ResponseEntity.ok(
                new DisponibilidadDeDocumento(disponibilidad.libre()).titularId(disponibilidad.titularId()));
    }

    /** Condicion 125: quienes tienen un documento de las listas. El de la persona no sale. */
    @Override
    @Permiso("SERVICIO_CUMPLIMIENTO")
    public ResponseEntity<CoincidenciasDeDocumentos> compararDocumentosDeListas(DocumentosDeListas cuerpo) {
        Traza.marcarCasoDeUso("CU-143", "documentos-de-listas");
        var documentos = cuerpo.getDocumentos().stream()
                .map(d -> DocumentoNormalizado.de(d.getNumero(), d.getExtension(), d.getComplemento()))
                .toList();
        var salida = new CoincidenciasDeDocumentos();
        comparacionDeListas
                .coincidencias(documentos, OrigenDeLaPeticion.ip(), sesion.actual())
                .forEach(c -> salida.addCoincidenciasItem(new CoincidenciaDeDocumento(
                        c.posicion(),
                        c.usuarioId(),
                        CoincidenciaDeDocumento.ComparacionEnum.fromValue(
                                c.comparacion().name()))));
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("SERVICIO_CUMPLIMIENTO")
    public ResponseEntity<ConjuntoDePersonas> consultarDocumentosSinComparar(ConjuntoDePersonas cuerpo) {
        Traza.marcarCasoDeUso("CU-143", "documentos-sin-comparar");
        return ResponseEntity.ok(new ConjuntoDePersonas(List.copyOf(
                comparacionDeListas.sinComparar(cuerpo.getUsuarioIds(), OrigenDeLaPeticion.ip(), sesion.actual()))));
    }

    /** El documento del alta: 201 si abrio la verificacion, 200 si era un reintento de la misma persona. */
    @Override
    @Permiso("SERVICIO_IDENTIDAD")
    public ResponseEntity<VerificacionAbierta> registrarDocumentoDelAlta(
            UUID usuarioId, UUID idempotencyKey, DocumentoDelAlta cuerpo) {
        Traza.marcarCasoDeUso("CU-01", usuarioId.toString());
        var documento = MapeoDelAlta.documentoDelAlta(cuerpo);
        var registro = documentos.registrar(usuarioId, documento, cuerpo.getNumeroCifrado(), Traza.actual());
        huellas.recibida(documento.huella());
        return ResponseEntity.status(registro.creado() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(new VerificacionAbierta(registro.verificacionId()));
    }

    /** El borrador vigente de ese correo y, si identidad conoce la cuenta incompleta, su documento sin el numero. */
    @Override
    @Permiso("SERVICIO_IDENTIDAD")
    public ResponseEntity<BorradorDelAlta> consultarBorradorDelAlta(ConsultaDeBorrador cuerpo) {
        Traza.marcarCasoDeUso("CU-01", "consultar-borrador");
        var loDelAlta = borradores.loDelAlta(cuerpo.getCorreo(), cuerpo.getUsuarioId(), Traza.actual());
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

    /**
     * R-UIF-09 (H4.S3.M4, decision de Pablo 2026-12-04): organizador pregunta, antes de aceptar una postulacion, si la
     * verificacion que presenta la persona existe, esta APROBADA, es suya y de que nivel. Solo booleanos y el nivel.
     */
    @Override
    @Permiso("SERVICIO_ORGANIZADOR")
    public ResponseEntity<DiligenciaReforzada> comprobarDiligenciaReforzada(ConsultaDeDiligenciaReforzada cuerpo) {
        Traza.marcarCasoDeUso("CU-90", "diligencia-reforzada");
        var salida = new DiligenciaReforzada(false, false, false);
        lecturas.hechosDe(cuerpo.getVerificacionId(), sesion.actual()).ifPresent(h -> {
            salida.setExiste(true);
            salida.setAprobada(h.aprobada());
            salida.setDelTitular(h.de(cuerpo.getUsuarioId()));
            salida.setNivel(h.nivel() == null ? null : DiligenciaReforzada.NivelEnum.fromValue(h.nivel()));
        });
        return ResponseEntity.ok(salida);
    }

    /** Identidad pregunta quien esta aprobado HOY antes de activar una cuenta que quedo en revision. */
    @Override
    @Permiso("SERVICIO_IDENTIDAD")
    public ResponseEntity<AprobadasVigentes> consultarAprobadasVigentes(ConsultaDeAprobadasVigentes cuerpo) {
        Traza.marcarCasoDeUso("CU-02", "aprobadas-vigentes");
        var salida = lecturas.aprobadasVigentes(cuerpo.getUsuarioIds(), sesion.actual()).stream()
                .map(a -> new AprobadaVigente(
                        a.usuarioId(),
                        a.verificacionId(),
                        AprobadaVigente.NivelKycEnum.fromValue(a.nivelOtorgado()),
                        a.revisadaPor()))
                .toList();
        return ResponseEntity.ok(new AprobadasVigentes(salida));
    }

    /** Condicion 190: si alguno de los documentos declarados de un negocio es de esa persona. Ninguno se guarda. */
    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<ResultadoDeComparacion> compararDocumento(ComparacionDeDocumento cuerpo) {
        Traza.marcarCasoDeUso("CU-145", "comparar-documento");
        var resultado = comparacion.comparar(
                cuerpo.getUsuarioId(), cuerpo.getDocumentos(), OrigenDeLaPeticion.ip(), sesion.actual());
        huellas.comparada(resultado);
        return ResponseEntity.ok(
                new ResultadoDeComparacion(ResultadoDeComparacion.ResultadoEnum.fromValue(resultado.name())));
    }
}
