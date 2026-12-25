package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConfirmacionDePago;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PagarCuotaConfirmada;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoDeLaPersona;
import bo.aportaya.aportes.web.generado.modelo.EntradaPagoAutomatico;
import bo.aportaya.aportes.web.generado.modelo.PagoAutomaticoDelParticipante;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;

/**
 * H3.S1.M4 · las rutas con las que una persona enciende, apaga y consulta el pago automatico de SU cuota. Separadas de
 * {@link AportesController} por tamano (regla del barrido: 300 lineas), con el mismo patron que
 * {@link RutasDeObligacionesDelParticipante}. La participacion ajena es 404 sin cuerpo y no se escribe nada. El caso de uso
 * va por proveedor para que las pruebas web que no tocan estas rutas no tengan que mockearlo.
 */
abstract class RutasDelPagoAutomatico extends RutasDeLaPuntualidadParaTransparencia {

    private final SesionDeLaPeticion sesion;
    private final ObjectProvider<PagoAutomaticoDeLaPersona> pagoAutomatico;

    protected RutasDelPagoAutomatico(
            CU21CobrarAporte cu21,
            SesionDeLaPeticion sesion,
            HechosDeGrupos grupos,
            PagarCuotaConfirmada conSaldo,
            ObjectProvider<ConsultarObligacionesDelParticipante> obligacionesDelParticipante,
            ObjectProvider<PagoAutomaticoDeLaPersona> pagoAutomatico) {
        super(cu21, sesion, grupos, conSaldo, obligacionesDelParticipante);
        this.sesion = sesion;
        this.pagoAutomatico = pagoAutomatico;
    }

    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<PagoAutomaticoDelParticipante> consultarMiPagoAutomatico(UUID participanteId) {
        Traza.marcarCasoDeUso("CU-21", participanteId.toString());
        return respuesta(participanteId, pagoAutomatico.getObject().ver(participanteId, sesion.actual()));
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<PagoAutomaticoDelParticipante> fijarMiPagoAutomatico(
            UUID participanteId, EntradaPagoAutomatico entrada) {
        Traza.marcarCasoDeUso("CU-21", participanteId.toString());
        return respuesta(
                participanteId,
                pagoAutomatico
                        .getObject()
                        .fijar(
                                participanteId,
                                entrada.getActivo(),
                                ConfirmacionDePago.Presentada.de(
                                        entrada.getCuentaBilleteraId(), entrada.getEvidenciaMfa()),
                                sesion.actual()));
    }

    private ResponseEntity<PagoAutomaticoDelParticipante> respuesta(UUID participanteId, Optional<Boolean> activo) {
        return activo.map(a -> {
                    var salida = new PagoAutomaticoDelParticipante();
                    salida.setParticipanteId(participanteId);
                    salida.setActivo(a);
                    salida.setDisponible(pagoAutomatico.getObject().disponible());
                    return ResponseEntity.ok(salida);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
