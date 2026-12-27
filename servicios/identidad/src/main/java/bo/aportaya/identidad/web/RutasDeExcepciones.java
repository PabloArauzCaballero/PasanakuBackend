package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.ExcepcionesDeSegregacion;
import bo.aportaya.identidad.aplicacion.ExcepcionesDeSegregacion.Conflicto;
import bo.aportaya.identidad.aplicacion.ExcepcionesDeSegregacion.Pedido;
import bo.aportaya.identidad.dominio.ExcepcionDeSegregacion;
import bo.aportaya.identidad.web.generado.RolesApi;
import bo.aportaya.identidad.web.generado.modelo.ConflictoDeRol;
import bo.aportaya.identidad.web.generado.modelo.EntradaDeExcepcion;
import bo.aportaya.identidad.web.generado.modelo.EntradaDeResolucionDeRol;
import bo.aportaya.identidad.web.generado.modelo.ParIncompatible;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** La excepcion temporal de segregacion (ADR-095): aca solo se traduce. */
abstract class RutasDeExcepciones implements RolesApi {

    private final ExcepcionesDeSegregacion excepciones;
    protected final SesionDeLaPeticion sesion;

    protected RutasDeExcepciones(ExcepcionesDeSegregacion excepciones, SesionDeLaPeticion sesion) {
        this.excepciones = excepciones;
        this.sesion = sesion;
    }

    @Override
    @Permiso("ROLES_INTERNOS_LEER")
    @PermisoAlternativo("SEGREGACION_EXCEPCION_APROBAR")
    public ResponseEntity<List<bo.aportaya.identidad.web.generado.modelo.ExcepcionDeSegregacion>>
            listarExcepcionesDeSegregacion() {
        return ResponseEntity.ok(excepciones.abiertas(sesion.actual()).stream()
                .map(RutasDeExcepciones::salida)
                .toList());
    }

    @Override
    @Permiso("ACCESOS_ADMINISTRAR")
    @PermisoAlternativo("USUARIOS_INTERNOS_GESTIONAR")
    public ResponseEntity<ConflictoDeRol> consultarConflictoDeRol(UUID usuarioId, UUID rolId) {
        Conflicto c = excepciones.conflictoDe(usuarioId, rolId, sesion.actual());
        ConflictoDeRol salida = new ConflictoDeRol();
        salida.setPares(c.pares().stream()
                .map(p -> {
                    ParIncompatible par = new ParIncompatible();
                    par.setPermisoUno(p.uno());
                    par.setPermisoOtro(p.otro());
                    par.setAdmiteExcepcion(p.admiteExcepcion());
                    return par;
                })
                .toList());
        salida.setAdmiteExcepcion(c.admiteExcepcion());
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("ACCESOS_ADMINISTRAR")
    @PermisoAlternativo("USUARIOS_INTERNOS_GESTIONAR")
    public ResponseEntity<bo.aportaya.identidad.web.generado.modelo.ExcepcionDeSegregacion> pedirExcepcionDeSegregacion(
            UUID idempotencyKey, EntradaDeExcepcion entrada) {
        ExcepcionDeSegregacion creada = excepciones.pedir(
                new Pedido(
                        entrada.getUsuarioId(),
                        entrada.getRolId(),
                        entrada.getVenceEn(),
                        entrada.getMotivo(),
                        entrada.getEvidenciaMfa()),
                sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(salida(creada));
    }

    @Override
    @Permiso("SEGREGACION_EXCEPCION_APROBAR")
    public ResponseEntity<bo.aportaya.identidad.web.generado.modelo.ExcepcionDeSegregacion>
            aprobarExcepcionDeSegregacion(UUID idempotencyKey, UUID excepcionId, EntradaDeResolucionDeRol entrada) {
        return ResponseEntity.ok(salida(
                excepciones.aprobar(excepcionId, entrada.getMotivo(), entrada.getEvidenciaMfa(), sesion.actual())));
    }

    @Override
    @Permiso("SEGREGACION_EXCEPCION_APROBAR")
    public ResponseEntity<bo.aportaya.identidad.web.generado.modelo.ExcepcionDeSegregacion>
            rechazarExcepcionDeSegregacion(UUID idempotencyKey, UUID excepcionId, EntradaDeResolucionDeRol entrada) {
        return ResponseEntity.ok(salida(
                excepciones.rechazar(excepcionId, entrada.getMotivo(), entrada.getEvidenciaMfa(), sesion.actual())));
    }

    private static bo.aportaya.identidad.web.generado.modelo.ExcepcionDeSegregacion salida(ExcepcionDeSegregacion e) {
        var salida = new bo.aportaya.identidad.web.generado.modelo.ExcepcionDeSegregacion();
        salida.setId(e.id());
        salida.setUsuarioId(e.usuarioId());
        salida.setRolId(e.rolId());
        salida.setRolCodigo(e.rolCodigo());
        salida.setUsuarioNombre(e.usuarioNombre().orElse(null));
        salida.setPedidaPorNombre(e.pedidaPorNombre().orElse(null));
        salida.setEstado(
                bo.aportaya.identidad.web.generado.modelo.ExcepcionDeSegregacion.EstadoEnum.fromValue(e.estado()));
        salida.setMotivo(e.motivo());
        salida.setPedidaPor(e.pedidaPor());
        salida.setPedidaEn(e.pedidaEn());
        salida.setVenceEn(e.venceEn());
        salida.setResueltaPor(e.resueltaPor().orElse(null));
        salida.setResueltaEn(e.resueltaEn().orElse(null));
        return salida;
    }
}
