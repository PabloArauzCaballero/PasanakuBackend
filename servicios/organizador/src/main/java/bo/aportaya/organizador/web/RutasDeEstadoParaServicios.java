package bo.aportaya.organizador.web;

import bo.aportaya.organizador.aplicacion.CU90ConsultarBandeja;
import bo.aportaya.organizador.aplicacion.CU90ResolverHabilitacion;
import bo.aportaya.organizador.aplicacion.ConsultarEstadoDeOrganizador;
import bo.aportaya.organizador.web.generado.modelo.EstadoDeOrganizador;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * La lectura de servicio que {@code publicidad} hace del estado de un organizador (H4.S5.M3), aparte de
 * {@link OrganizadoresController} (limite de tamano). Antes {@code publicidad} la hacia leyendo esta base; ahora pregunta
 * por contrato con la identidad {@code SERVICIO_PUBLICIDAD} (ADR-024). Un usuario final o backoffice recibe 403. Solo
 * identificadores en la traza (regla 90.2.1).
 *
 * <p>Por setter y con {@link ObjectProvider}: los constructores de la cadena no cambian.
 */
abstract class RutasDeEstadoParaServicios extends RutasDeHabilitacion {

    private SesionDeLaPeticion sesionDelServicio;
    private ObjectProvider<ConsultarEstadoDeOrganizador> estados;

    protected RutasDeEstadoParaServicios(
            CU90ResolverHabilitacion resolutor, CU90ConsultarBandeja bandeja, SesionDeLaPeticion sesion) {
        super(resolutor, bandeja, sesion);
    }

    @Autowired
    void conEstadoParaServicios(SesionDeLaPeticion sesion, ObjectProvider<ConsultarEstadoDeOrganizador> estados) {
        this.sesionDelServicio = sesion;
        this.estados = estados;
    }

    @Override
    @Permiso(ConsultarEstadoDeOrganizador.SERVICIO_PUBLICIDAD)
    public ResponseEntity<EstadoDeOrganizador> consultarEstadoDeOrganizador(UUID organizadorId) {
        Traza.marcarCasoDeUso("CU-110", organizadorId.toString());
        return estados.getObject()
                .ejecutar(organizadorId, comoServicio())
                .map(e -> {
                    var respuesta = new EstadoDeOrganizador();
                    respuesta.setOrganizadorId(e.organizadorId());
                    respuesta.setUsuarioId(e.usuarioId());
                    respuesta.setEstado(EstadoDeOrganizador.EstadoEnum.fromValue(e.estado()));
                    return ResponseEntity.ok(respuesta);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * La identidad de servicio tal como la emite identidad (ADR-024): el rol de servicio viaja en {@code permisos} y
     * {@code @Permiso} ya exigio que el token lo traiga. El contexto toma ese rol para que el caso de uso lo vuelva a
     * exigir; un token sin el permiso no se disfraza de servicio (mismo criterio que {@code IdentidadDeServicio} de
     * nucleo-financiero).
     */
    private ContextoSesion comoServicio() {
        ContextoSesion ctx = sesionDelServicio.actual();
        String servicio = ConsultarEstadoDeOrganizador.SERVICIO_PUBLICIDAD;
        if (servicio.equals(ctx.rol()) || !sesionDelServicio.permisos().contains(servicio)) {
            return ctx;
        }
        return new ContextoSesion(ctx.usuarioId(), servicio, ctx.traza(), ctx.dispositivo());
    }
}
