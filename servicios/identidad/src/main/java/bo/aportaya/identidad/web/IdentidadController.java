package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.AvisarASuperusuarios;
import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ExplicarMedida;
import bo.aportaya.identidad.aplicacion.CU134ExportarPadron;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.identidad.aplicacion.CU134ResolverApelacion;
import bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo;
import bo.aportaya.identidad.web.generado.modelo.EntradaAvisoDeAlarmas;
import bo.aportaya.identidad.web.generado.modelo.SalidaAvisoDeAlarmas;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * El unico controlador concreto de {@code IdentidadApi}: todo {@code /identidad/*} que sigue siendo de este servicio
 * (contacto en grupo y CU-134). Dos beans que implementaran la interfaz registrarian las mismas rutas dos veces.
 *
 * <p>H4.S3.M4: hasta el corte este papel lo cumplia {@code VerificacionesController}, que ademas atendia el portal de
 * riesgo ({@code /identidad/verificaciones*}). Ese portal se mudo a {@code kyc} con la misma ruta publica (Kong manda
 * la subruta a kyc), y aca queda solo la clase que cierra la cadena de herencia, y el aviso a los superusuarios (condicion 173).
 */
@RestController
public class IdentidadController extends RutasDePermisoDeAvisos {

    private final AvisarASuperusuarios avisos;
    private final SesionDeLaPeticion sesion;

    public IdentidadController(
            ConsultarContactoEnGrupo contactos,
            SesionDeLaPeticion sesion,
            CU134ConsultarParticipante consulta,
            CU134GestionarMedida medidas,
            CU134LiberarEntrega liberacion,
            CU134ExplicarMedida textos,
            CU134ResolverApelacion apelaciones,
            CU134ExportarPadron padron,
            HttpServletRequest peticion,
            AvisarASuperusuarios avisos) {
        super(contactos, sesion, consulta, medidas, liberacion, textos, apelaciones, padron, peticion);
        this.avisos = avisos;
        this.sesion = sesion;
    }

    /** Solo la cuenta de servicio que emite las alarmas: ningun cargo de persona tiene {@code ALARMA_EMITIR}. */
    @Override
    @Permiso("ALARMA_EMITIR")
    public ResponseEntity<SalidaAvisoDeAlarmas> avisarASuperusuarios(
            UUID idempotencyKey, EntradaAvisoDeAlarmas cuerpo) {
        Traza.marcarCasoDeUso("CU-08", idempotencyKey.toString());
        var alarmas = cuerpo.getAlarmas().stream()
                .map(a -> new AvisarASuperusuarios.Alarma(
                        a.getCodigo(), a.getSituacion().getValue(), Boolean.TRUE.equals(a.getPrueba())))
                .toList();
        var salida = new SalidaAvisoDeAlarmas();
        salida.setDestinatarios(avisos.avisar(idempotencyKey, alarmas, sesion.actual()));
        return ResponseEntity.accepted().body(salida);
    }
}
