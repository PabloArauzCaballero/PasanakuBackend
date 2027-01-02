package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCelular;
import bo.aportaya.identidad.aplicacion.ConsumirInvitacion;
import bo.aportaya.identidad.aplicacion.SolicitarVerificacionCelular;
import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import bo.aportaya.identidad.web.generado.modelo.CanalesDeVerificacion;
import bo.aportaya.identidad.web.generado.modelo.ConfirmacionVerificacionTelefono;
import bo.aportaya.identidad.web.generado.modelo.SolicitudVerificacionTelefono;
import bo.aportaya.identidad.web.generado.modelo.VerificacionTelefonoConfirmada;
import bo.aportaya.identidad.web.generado.modelo.VerificacionTelefonoSolicitada;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** {@code /usuarios/verificaciones/canales} y {@code /telefono}: publicas, porque son antes de que exista la cuenta. */
abstract class RutasDeCelular extends InvitacionesController {

    /** El «usuario» del contexto mientras todavia no hay usuario. */
    private static final UUID PROCESO_DE_ALTA = UUID.fromString("00000000-0000-4000-8000-000000000001");

    private SolicitarVerificacionCelular solicitarCelular;
    private ConfirmarVerificacionCelular confirmarCelular;
    private CodigoPorWhatsApp whatsApp;

    RutasDeCelular(ConsumirInvitacion consumo, SesionDeLaPeticion sesion, HttpServletRequest peticion) {
        super(consumo, sesion, peticion);
    }

    /** Por setter, como las demas rutas de la cadena: el constructor del controlador ya esta al limite. */
    @Autowired(required = false) // los cortes web de otras rutas no arman el celular; en el servicio estan siempre
    void conCelular(
            SolicitarVerificacionCelular solicitar,
            ConfirmarVerificacionCelular confirmar,
            CodigoPorWhatsApp pasarela) {
        this.solicitarCelular = solicitar;
        this.confirmarCelular = confirmar;
        this.whatsApp = pasarela;
    }

    @Override
    @Publico("CU-01: el alta pregunta por donde se puede confirmar antes de que exista la cuenta")
    public ResponseEntity<CanalesDeVerificacion> canalesDeVerificacion() {
        boolean conWhatsApp = whatsApp != null && whatsApp.habilitado();
        return ResponseEntity.ok(
                new CanalesDeVerificacion(conWhatsApp ? List.of("CORREO", "WHATSAPP") : List.of("CORREO")));
    }

    @Override
    @Publico("CU-01: el codigo del celular se pide antes de crear la cuenta")
    public ResponseEntity<VerificacionTelefonoSolicitada> solicitarVerificacionTelefono(
            UUID idempotencyKey, SolicitudVerificacionTelefono cuerpo) {
        Traza.marcarCasoDeUso("CU-01", "celular");
        var salida =
                solicitarCelular.ejecutar(cuerpo.getTelefonoE164(), idempotencyKey, ip(), agente(), contextoDelAlta());
        return ResponseEntity.accepted()
                .body(new VerificacionTelefonoSolicitada(
                        salida.verificacionId(),
                        salida.destinoEnmascarado(),
                        salida.expiraEn(),
                        Math.toIntExact(salida.reenviarEnSegundos())));
    }

    @Override
    @Publico("CU-01: el codigo del celular se confirma antes de crear la cuenta")
    public ResponseEntity<VerificacionTelefonoConfirmada> confirmarVerificacionTelefono(
            UUID verificacionId, ConfirmacionVerificacionTelefono cuerpo) {
        Traza.marcarCasoDeUso("CU-01", "confirmar-celular");
        confirmarCelular.ejecutar(
                verificacionId, cuerpo.getTelefonoE164(), cuerpo.getCodigo(), ip(), agente(), contextoDelAlta());
        return ResponseEntity.ok(new VerificacionTelefonoConfirmada(true));
    }

    private static ContextoSesion contextoDelAlta() {
        return ContextoSesion.deSistema(PROCESO_DE_ALTA, new bo.aportaya.plataforma.dominio.Traza(Traza.actual()));
    }
}
