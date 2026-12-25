package bo.aportaya.identidad.web;

import bo.aportaya.identidad.socios.aplicacion.InvitacionesDeSocio;
import bo.aportaya.identidad.socios.aplicacion.PersonasDeSocio;
import bo.aportaya.identidad.socios.dominio.PersonaDeSocio;
import bo.aportaya.identidad.web.generado.UsuariosDeSocioApi;
import bo.aportaya.identidad.web.generado.modelo.ConsultaDeTitulares;
import bo.aportaya.identidad.web.generado.modelo.CorreoAComprobar;
import bo.aportaya.identidad.web.generado.modelo.EntradaInvitacionDeSocio;
import bo.aportaya.identidad.web.generado.modelo.PersonaParaSocio;
import bo.aportaya.identidad.web.generado.modelo.SalidaInvitacionDeSocio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * MKT Ola 2 · CU-145 (lado identidad): la cuenta, el rol global {@code ANUNCIANTE} y la invitacion del usuario del
 * socio. SOLO {@code SERVICIO_PUBLICIDAD}: una sesion de persona recibe 403 (AP-CU145-06) antes de llegar aca, porque
 * el vinculo socio-usuario y su rol por socio son de publicidad y nadie mas lo puede afirmar.
 *
 * <p>Respuesta minima: ni el token ni el correo completo vuelven.
 */
@RestController
public class UsuariosDeSocioController implements UsuariosDeSocioApi {

    private final InvitacionesDeSocio invitaciones;
    private final PersonasDeSocio personas;
    private final SesionDeLaPeticion sesion;

    public UsuariosDeSocioController(
            InvitacionesDeSocio invitaciones, PersonasDeSocio personas, SesionDeLaPeticion sesion) {
        this.invitaciones = invitaciones;
        this.personas = personas;
        this.sesion = sesion;
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaInvitacionDeSocio> invitarUsuarioDeSocio(
            UUID idempotencyKey, EntradaInvitacionDeSocio entrada) {
        var resultado = invitaciones.invitar(
                idempotencyKey,
                new InvitacionesDeSocio.Entrada(
                        entrada.getCorreo(),
                        entrada.getNombre(),
                        entrada.getSocioComercialId(),
                        entrada.getTelefono(),
                        entrada.getFechaNacimiento()),
                sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(salida(resultado));
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<Void> revocarAccesoDeSocio(UUID usuarioId, UUID idempotencyKey) {
        return invitaciones.revocar(usuarioId, sesion.actual())
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaInvitacionDeSocio> reenviarInvitacionDeSocio(UUID usuarioId, UUID idempotencyKey) {
        return invitaciones
                .reenviar(idempotencyKey, usuarioId, sesion.actual())
                .map(i -> ResponseEntity.ok(salida(i)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaInvitacionDeSocio> habilitarAccesoDeSocio(UUID usuarioId, UUID idempotencyKey) {
        return invitaciones
                .habilitar(idempotencyKey, usuarioId, sesion.actual())
                .map(i -> ResponseEntity.ok(salida(i)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<PersonaParaSocio> buscarPersonaParaSocio(CorreoAComprobar entrada) {
        return personas.buscar(entrada.getCorreo(), sesion.actual())
                .map(p -> ResponseEntity.ok(persona(p)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<List<PersonaParaSocio>> consultarAccesosDeSocio(ConsultaDeTitulares entrada) {
        return ResponseEntity.ok(personas.consultar(entrada.getUsuarioIds(), sesion.actual()).stream()
                .map(UsuariosDeSocioController::persona)
                .toList());
    }

    private static SalidaInvitacionDeSocio salida(InvitacionesDeSocio.Invitado i) {
        return new SalidaInvitacionDeSocio()
                .usuarioId(i.usuarioId())
                .yaExistia(i.yaExistia())
                .invitacionEnviada(i.invitacionEnviada());
    }

    private static PersonaParaSocio persona(PersonaDeSocio p) {
        return new PersonaParaSocio()
                .usuarioId(p.usuarioId())
                .nombres(p.nombres())
                .apellidos(p.apellidos())
                .correoEnmascarado(p.correoEnmascarado())
                .nivelKyc(PersonaParaSocio.NivelKycEnum.fromValue(p.nivelKyc()))
                .estadoDeAcceso(
                        PersonaParaSocio.EstadoDeAccesoEnum.fromValue(p.acceso().name()))
                .invitacionVenceEn(p.invitacionVenceEn())
                .personalInterno(p.personalInterno());
    }
}
