package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.ConfirmarMiCorreo;
import bo.aportaya.identidad.web.generado.CorreoDeLaCuentaApi;
import bo.aportaya.identidad.web.generado.modelo.EntradaConfirmacionDeMiCorreo;
import bo.aportaya.identidad.web.generado.modelo.SalidaEstadoDeMiCorreo;
import bo.aportaya.identidad.web.generado.modelo.VerificacionCorreoSolicitada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** {@code /sesion/correo}: el operador confirma el correo de SU cuenta. Ni la cuenta ni el correo vienen en el pedido. */
@RestController
public class CorreoDeLaCuentaController implements CorreoDeLaCuentaApi {

    private final ConfirmarMiCorreo correo;
    private final SesionDeLaPeticion sesion;
    private final HttpServletRequest peticion;

    public CorreoDeLaCuentaController(
            ConfirmarMiCorreo correo, SesionDeLaPeticion sesion, HttpServletRequest peticion) {
        this.correo = correo;
        this.sesion = sesion;
        this.peticion = peticion;
    }

    @Override
    @Permiso("BACKOFFICE")
    @PermisoAlternativo("OPERADOR")
    public ResponseEntity<SalidaEstadoDeMiCorreo> consultarMiCorreo() {
        Traza.marcarCasoDeUso("CU-194", "consultar-correo");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(aModelo(correo.estado(sesion.actual())));
    }

    @Override
    @Permiso("BACKOFFICE")
    @PermisoAlternativo("OPERADOR")
    public ResponseEntity<VerificacionCorreoSolicitada> enviarCodigoDeMiCorreo(UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-194", "enviar-codigo");
        var salida = correo.enviarCodigo(idempotencyKey, ip(), agente(), sesion.actual());
        return ResponseEntity.accepted()
                .body(new VerificacionCorreoSolicitada(
                        salida.verificacionId(), salida.destinoEnmascarado(), salida.expiraEn()));
    }

    @Override
    @Permiso("BACKOFFICE")
    @PermisoAlternativo("OPERADOR")
    public ResponseEntity<SalidaEstadoDeMiCorreo> confirmarMiCorreo(EntradaConfirmacionDeMiCorreo cuerpo) {
        Traza.marcarCasoDeUso("CU-194", "confirmar-correo");
        return ResponseEntity.ok(aModelo(correo.confirmar(
                cuerpo.getVerificacionId(), cuerpo.getCodigo(), ip(), agente(), sesion.actual())));
    }

    private static SalidaEstadoDeMiCorreo aModelo(ConfirmarMiCorreo.Estado estado) {
        var salida = new SalidaEstadoDeMiCorreo(estado.confirmado());
        salida.setDestinoEnmascarado(estado.destinoEnmascarado().orElse(null));
        return salida;
    }

    private String ip() {
        return Optional.ofNullable(peticion.getRemoteAddr()).orElse("0.0.0.0");
    }

    private String agente() {
        return Optional.ofNullable(peticion.getHeader("User-Agent")).orElse("desconocido");
    }
}
