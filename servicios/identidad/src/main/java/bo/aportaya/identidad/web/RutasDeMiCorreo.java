package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.ConfirmarMiCorreo;
import bo.aportaya.identidad.web.generado.SesionApi;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

/**
 * {@code /sesion/correo}: el operador confirma el correo de SU cuenta (CU-194). Ni la cuenta ni el correo vienen en el pedido.
 * {@link SesionController} la completa: todo {@code /sesion/*} es una sola interfaz generada.
 */
abstract class RutasDeMiCorreo implements SesionApi {

    private ConfirmarMiCorreo miCorreo;
    private SesionDeLaPeticion sesionActual;
    private HttpServletRequest peticionActual;

    @Autowired
    void conMiCorreo(ConfirmarMiCorreo correo, SesionDeLaPeticion sesion, HttpServletRequest peticion) {
        this.miCorreo = correo;
        this.sesionActual = sesion;
        this.peticionActual = peticion;
    }

    @Override
    @Permiso("BACKOFFICE")
    @PermisoAlternativo("OPERADOR")
    public ResponseEntity<SalidaEstadoDeMiCorreo> consultarMiCorreo() {
        Traza.marcarCasoDeUso("CU-194", "consultar-correo");
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(aModelo(miCorreo.estado(sesionActual.actual())));
    }

    @Override
    @Permiso("BACKOFFICE")
    @PermisoAlternativo("OPERADOR")
    public ResponseEntity<VerificacionCorreoSolicitada> enviarCodigoDeMiCorreo(UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-194", "enviar-codigo");
        var salida = miCorreo.enviarCodigo(idempotencyKey, ipDelPedido(), agenteDelPedido(), sesionActual.actual());
        return ResponseEntity.accepted()
                .body(new VerificacionCorreoSolicitada(
                        salida.verificacionId(), salida.destinoEnmascarado(), salida.expiraEn()));
    }

    @Override
    @Permiso("BACKOFFICE")
    @PermisoAlternativo("OPERADOR")
    public ResponseEntity<SalidaEstadoDeMiCorreo> confirmarMiCorreo(EntradaConfirmacionDeMiCorreo cuerpo) {
        Traza.marcarCasoDeUso("CU-194", "confirmar-correo");
        return ResponseEntity.ok(aModelo(miCorreo.confirmar(
                cuerpo.getVerificacionId(),
                cuerpo.getCodigo(),
                ipDelPedido(),
                agenteDelPedido(),
                sesionActual.actual())));
    }

    private static SalidaEstadoDeMiCorreo aModelo(ConfirmarMiCorreo.Estado estado) {
        var salida = new SalidaEstadoDeMiCorreo(estado.confirmado());
        salida.setDestinoEnmascarado(estado.destinoEnmascarado().orElse(null));
        return salida;
    }

    private String ipDelPedido() {
        return Optional.ofNullable(peticionActual.getRemoteAddr()).orElse("0.0.0.0");
    }

    private String agenteDelPedido() {
        return Optional.ofNullable(peticionActual.getHeader("User-Agent")).orElse("desconocido");
    }
}
