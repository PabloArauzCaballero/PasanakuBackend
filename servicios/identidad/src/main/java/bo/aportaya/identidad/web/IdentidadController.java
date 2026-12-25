package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ExplicarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.identidad.aplicacion.CU134ResolverApelacion;
import bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.RestController;

/**
 * El unico controlador concreto de {@code IdentidadApi}: todo {@code /identidad/*} que sigue siendo de este servicio
 * (contacto en grupo y CU-134). Dos beans que implementaran la interfaz registrarian las mismas rutas dos veces.
 *
 * <p>H4.S3.M4: hasta el corte este papel lo cumplia {@code VerificacionesController}, que ademas atendia el portal de
 * riesgo ({@code /identidad/verificaciones*}). Ese portal se mudo a {@code kyc} con la misma ruta publica (Kong manda
 * la subruta a kyc), y aca queda solo la clase que cierra la cadena de herencia, sin operaciones propias.
 */
@RestController
public class IdentidadController extends RutasDePermisoDeAvisos {

    public IdentidadController(
            ConsultarContactoEnGrupo contactos,
            SesionDeLaPeticion sesion,
            CU134ConsultarParticipante consulta,
            CU134GestionarMedida medidas,
            CU134LiberarEntrega liberacion,
            CU134ExplicarMedida textos,
            CU134ResolverApelacion apelaciones,
            HttpServletRequest peticion) {
        super(contactos, sesion, consulta, medidas, liberacion, textos, apelaciones, peticion);
    }
}
