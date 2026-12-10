package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.ConfigurarPagoAutomatico;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.web.generado.modelo.EntradaPagoAutomatico;
import bo.aportaya.aportes.web.generado.modelo.PagoAutomatico;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * H3.S1.M4 · las rutas con las que una persona ve y cambia el pago automatico de SU cuota. Aparte de
 * {@link AportesController} (limite del barrido: 300 lineas), con el mismo patron que {@link RutasDelCobroDeAportes}; el caso de
 * uso va por proveedor para que las pruebas web que no tocan estas rutas no tengan que mockearlo.
 */
abstract class RutasDelPagoAutomatico extends RutasDeObligacionesDelParticipante {

    private final SesionDeLaPeticion sesionDelPago;

    @Autowired
    private ObjectProvider<ConfigurarPagoAutomatico> pagoAutomatico;

    protected RutasDelPagoAutomatico(
            CU21CobrarAporte cu21,
            SesionDeLaPeticion sesion,
            HechosDeGrupos grupos,
            CU21PagarConSaldo conSaldo,
            ObjectProvider<ConsultarObligacionesDelParticipante> obligacionesDelParticipante) {
        super(cu21, sesion, grupos, conSaldo, obligacionesDelParticipante);
        this.sesionDelPago = sesion;
    }

    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<PagoAutomatico> consultarMiPagoAutomatico(UUID participanteId) {
        Traza.marcarCasoDeUso("CU-21", participanteId.toString());
        return pagoAutomatico
                .getObject()
                .consultar(participanteId, sesionDelPago.actual())
                .map(activo -> ResponseEntity.ok(salida(participanteId, activo)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<PagoAutomatico> configurarMiPagoAutomatico(
            UUID participanteId, EntradaPagoAutomatico cuerpo) {
        Traza.marcarCasoDeUso("CU-21", participanteId.toString());
        return pagoAutomatico
                .getObject()
                .cambiar(participanteId, cuerpo.getActivo(), sesionDelPago.actual())
                .map(activo -> ResponseEntity.ok(salida(participanteId, activo)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static PagoAutomatico salida(UUID participanteId, boolean activo) {
        var salida = new PagoAutomatico();
        salida.setParticipanteId(participanteId);
        salida.setActivo(activo);
        return salida;
    }
}
