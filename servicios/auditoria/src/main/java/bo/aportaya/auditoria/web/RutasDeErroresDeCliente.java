package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.aplicacion.CU189RegistrarErrorDeCliente;
import bo.aportaya.auditoria.aplicacion.CU190AtenderErroresDeClientes;
import bo.aportaya.auditoria.dominio.ErrorDeCliente;
import bo.aportaya.auditoria.web.generado.modelo.EntradaCambiarEstadoDeError;
import bo.aportaya.auditoria.web.generado.modelo.EntradaErrorDeCliente;
import bo.aportaya.auditoria.web.generado.modelo.EstadoDeErrorDeCliente;
import bo.aportaya.auditoria.web.generado.modelo.FichaDeErrorDeCliente;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeErroresDeCliente;
import bo.aportaya.auditoria.web.generado.modelo.SuperficieDeCliente;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/**
 * CU-189 y CU-190 · La recepcion de errores de los clientes y su atencion. Recibir va sin sesion: el error que mas importa es el que no deja entrar. Lo
 * que la protege es el contrato cerrado, el tope de cuerpo y de frecuencia, y que nada de lo recibido se devuelve.
 */
abstract class RutasDeErroresDeCliente extends RutasDeColasMuertas {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000e189");

    private final CU189RegistrarErrorDeCliente cu189;
    private final CU190AtenderErroresDeClientes cu190;
    private final SesionDeLaPeticion sesion;

    RutasDeErroresDeCliente(
            CU189RegistrarErrorDeCliente cu189,
            CU190AtenderErroresDeClientes cu190,
            CU159GestionarIncidente cu159,
            bo.aportaya.auditoria.aplicacion.CU191AtenderColasMuertas cu191,
            SesionDeLaPeticion sesion) {
        super(cu191, cu159, sesion);
        this.cu189 = cu189;
        this.cu190 = cu190;
        this.sesion = sesion;
    }

    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<PaginaDeErroresDeCliente> listarErroresDeCliente(
            EstadoDeErrorDeCliente estado, SuperficieDeCliente superficie, Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-190", "listar");
        return ResponseEntity.ok(MapeoDeErroresDeCliente.aContrato(
                cu190.listar(
                        Optional.ofNullable(estado).map(EstadoDeErrorDeCliente::getValue),
                        Optional.ofNullable(superficie).map(SuperficieDeCliente::getValue),
                        pagina == null ? 1 : pagina,
                        limite == null ? 50 : limite,
                        sesion.actual()),
                cu189.descartadosEnLaUltimaHora()));
    }

    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<FichaDeErrorDeCliente> consultarErrorDeCliente(UUID errorId) {
        Traza.marcarCasoDeUso("CU-190", errorId.toString());
        return ResponseEntity.ok(MapeoDeErroresDeCliente.aContrato(cu190.ficha(errorId, sesion.actual())));
    }

    @Override
    @Permiso("INCIDENTE_GESTIONAR")
    public ResponseEntity<FichaDeErrorDeCliente> cambiarEstadoDeErrorDeCliente(
            UUID idempotencyKey, UUID errorId, EntradaCambiarEstadoDeError e) {
        Traza.marcarCasoDeUso("CU-190", errorId.toString());
        return ResponseEntity.ok(MapeoDeErroresDeCliente.aContrato(cu190.cambiarEstado(
                errorId,
                e.getDesde().getValue(),
                e.getHacia().getValue(),
                e.getNota().trim(),
                sesion.actual())));
    }

    @Override
    @Publico("CU-189: un error puede ocurrir antes de ingresar; lo acotan el contrato, el tamano y la frecuencia")
    public ResponseEntity<Void> registrarErrorDeCliente(EntradaErrorDeCliente e) {
        Traza.marcarCasoDeUso("CU-189", "recibir");
        cu189.registrar(
                ErrorDeCliente.limpio(
                        e.getSuperficie().getValue(),
                        e.getVersion(),
                        e.getPlataforma(),
                        e.getPantalla(),
                        e.getTipo(),
                        Optional.ofNullable(e.getCodigo()),
                        e.getPasos(),
                        e.getSesionId(),
                        Optional.ofNullable(e.getCorrelacion()),
                        e.getVeces()),
                ContextoSesion.deSistema(PROCESO, new bo.aportaya.plataforma.dominio.Traza(Traza.actual())));
        return ResponseEntity.accepted().build();
    }
}
