package bo.aportaya.identidad.web;

import bo.aportaya.identidad.socios.aplicacion.InvitacionesDeSocio;
import bo.aportaya.identidad.web.generado.UsuariosDeSocioApi;
import bo.aportaya.identidad.web.generado.modelo.EntradaInvitacionDeSocio;
import bo.aportaya.identidad.web.generado.modelo.SalidaInvitacionDeSocio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * MKT Ola 2 · CU-145 (lado identidad): la cuenta, el rol global {@code ANUNCIANTE} y la invitacion del usuario del
 * socio. SOLO {@code SERVICIO_PUBLICIDAD}: una sesion de persona recibe 403 (AP-CU145-06) antes de llegar aca, porque
 * el vinculo socio-usuario y su rol por socio son de publicidad y nadie mas lo puede afirmar.
 *
 * <p>Respuesta minima: ni el token ni el correo vuelven. Un correo sin cuenta responde {@code 501} sin escribir nada:
 * la base exige telefono y fecha de nacimiento que el contrato 1.3.0 no transporta (DECISION_REQUIRED L3-A7 del plan
 * del lote L3); publicidad lo trata como dependencia no disponible y no deja vinculo a medias.
 */
@RestController
public class UsuariosDeSocioController implements UsuariosDeSocioApi {

    private final InvitacionesDeSocio invitaciones;
    private final SesionDeLaPeticion sesion;

    public UsuariosDeSocioController(InvitacionesDeSocio invitaciones, SesionDeLaPeticion sesion) {
        this.invitaciones = invitaciones;
        this.sesion = sesion;
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaInvitacionDeSocio> invitarUsuarioDeSocio(
            UUID idempotencyKey, EntradaInvitacionDeSocio entrada) {
        var resultado = invitaciones.invitar(
                idempotencyKey,
                new InvitacionesDeSocio.Entrada(
                        entrada.getCorreo(), entrada.getNombre(), entrada.getSocioComercialId()),
                sesion.actual());
        if (resultado instanceof InvitacionesDeSocio.Invitado invitado) {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(new SalidaInvitacionDeSocio()
                            .usuarioId(invitado.usuarioId())
                            .yaExistia(invitado.yaExistia())
                            .invitacionEnviada(invitado.invitacionEnviada()));
        }
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<Void> revocarAccesoDeSocio(UUID usuarioId, UUID idempotencyKey) {
        return invitaciones.revocar(usuarioId, sesion.actual())
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
