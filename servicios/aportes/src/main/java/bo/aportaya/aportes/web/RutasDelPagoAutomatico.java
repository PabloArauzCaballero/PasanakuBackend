package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoDeLaPersona;
import bo.aportaya.aportes.web.generado.modelo.EntradaPagoAutomatico;
import bo.aportaya.aportes.web.generado.modelo.PagoAutomaticoDelParticipante;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.seguridad.SesionRestringida;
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
            CU21PagarConSaldo conSaldo,
            ObjectProvider<ConsultarObligacionesDelParticipante> obligacionesDelParticipante,
            ObjectProvider<PagoAutomaticoDeLaPersona> pagoAutomatico) {
        super(cu21, sesion, grupos, conSaldo, obligacionesDelParticipante);
        this.sesion = sesion;
        this.pagoAutomatico = pagoAutomatico;
    }

    @Override
    @Permiso("BILLETERA_VER")
    @PermitidoEnRestriccion
    public ResponseEntity<PagoAutomaticoDelParticipante> consultarMiPagoAutomatico(UUID participanteId) {
        Traza.marcarCasoDeUso("CU-21", participanteId.toString());
        return respuesta(participanteId, pagoAutomatico.getObject().ver(participanteId, sesion.actual()));
    }

    /**
     * CU-134: con la cuenta suspendida se puede apagar, para que no se le siga cobrando, y consultar. Encenderlo no: autoriza cobros
     * nuevos y no es de lo que esa sesion puede hacer.
     */
    @Override
    @Permiso("BILLETERA_OPERAR")
    @PermitidoEnRestriccion
    public ResponseEntity<PagoAutomaticoDelParticipante> fijarMiPagoAutomatico(
            UUID participanteId, EntradaPagoAutomatico entrada) {
        Traza.marcarCasoDeUso("CU-21", participanteId.toString());
        if (entrada.getActivo() && sesion.restringida()) {
            throw new SesionRestringida("encender el pago automatico con la sesion restringida");
        }
        return respuesta(
                participanteId, pagoAutomatico.getObject().fijar(participanteId, entrada.getActivo(), sesion.actual()));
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
