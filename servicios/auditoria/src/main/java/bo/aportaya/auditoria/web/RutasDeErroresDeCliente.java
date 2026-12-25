package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.aplicacion.CU189RegistrarErrorDeCliente;
import bo.aportaya.auditoria.dominio.ErrorDeCliente;
import bo.aportaya.auditoria.web.generado.modelo.EntradaErrorDeCliente;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/**
 * CU-189 · La recepcion de errores de los clientes. Sin sesion: el error que mas importa es el que no deja entrar. Lo
 * que la protege es el contrato cerrado, el tope de cuerpo y de frecuencia, y que nada de lo recibido se devuelve.
 */
abstract class RutasDeErroresDeCliente extends RutasDeIncidentes {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000e189");

    private final CU189RegistrarErrorDeCliente cu189;

    RutasDeErroresDeCliente(
            CU189RegistrarErrorDeCliente cu189, CU159GestionarIncidente cu159, SesionDeLaPeticion sesion) {
        super(cu159, sesion);
        this.cu189 = cu189;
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
