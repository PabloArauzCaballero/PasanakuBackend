package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.ConsultarAportadoDelGrupo;
import bo.aportaya.aportes.aplicacion.ConsultarHechosDeLaObligacion;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.web.generado.modelo.AportadoDeUnParticipante;
import bo.aportaya.aportes.web.generado.modelo.AportadoDelGrupo;
import bo.aportaya.aportes.web.generado.modelo.AportadoEnUnaMoneda;
import bo.aportaya.aportes.web.generado.modelo.Dinero;
import bo.aportaya.aportes.web.generado.modelo.HechosDeLaObligacion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * Lo que {@code garantia} lee de aportes para disolver un grupo con las cifras de su dueno (CU-67, dec8, decision de
 * Pablo 2026-12-10): lo aportado por cada participante. Aparte de {@link AportesController} para no crecer una pieza que
 * ya tiene muchas rutas. Por setter y con {@link ObjectProvider}: el constructor del controlador no cambia. Solo
 * identificadores en la traza (regla 90.2.1).
 */
abstract class RutasDelAportadoParaGarantia extends RutasDeObligacionesDelParticipante {

    private SesionDeLaPeticion sesionDelAportado;
    private ObjectProvider<ConsultarAportadoDelGrupo> aportadoDelGrupo;
    private ObjectProvider<ConsultarHechosDeLaObligacion> hechosDeLaObligacion;

    protected RutasDelAportadoParaGarantia(
            CU21CobrarAporte cu21,
            SesionDeLaPeticion sesion,
            HechosDeGrupos grupos,
            CU21PagarConSaldo conSaldo,
            ObjectProvider<ConsultarObligacionesDelParticipante> obligacionesDelParticipante) {
        super(cu21, sesion, grupos, conSaldo, obligacionesDelParticipante);
    }

    @Autowired
    void conAportadoParaGarantia(
            SesionDeLaPeticion sesion,
            ObjectProvider<ConsultarAportadoDelGrupo> aportado,
            ObjectProvider<ConsultarHechosDeLaObligacion> hechos) {
        this.sesionDelAportado = sesion;
        this.aportadoDelGrupo = aportado;
        this.hechosDeLaObligacion = hechos;
    }

    /** H1.S2.M2: garantia pide el saldo pendiente y los dias de mora de la obligacion; no los afirma quien declara. */
    @Override
    @Permiso("SERVICIO_GARANTIA")
    public ResponseEntity<HechosDeLaObligacion> consultarHechosDeLaObligacion(UUID obligacionId) {
        Traza.marcarCasoDeUso("CU-25", obligacionId.toString());
        return hechosDeLaObligacion
                .getObject()
                .de(obligacionId, sesionDelAportado.actual())
                .map(h -> {
                    var saldo = new Dinero();
                    saldo.setMonto(h.saldoPendiente().monto().toPlainString());
                    saldo.setMoneda(Dinero.MonedaEnum.fromValue(
                            h.saldoPendiente().moneda().name()));
                    var r = new HechosDeLaObligacion();
                    r.setObligacionId(h.obligacionId());
                    r.setGrupoId(h.grupoId());
                    r.setPeriodoId(h.periodoId());
                    r.setCupoId(h.cupoId());
                    r.setParticipanteId(h.participanteId());
                    r.setTipo(h.tipo());
                    r.setEstado(h.estado());
                    r.setSaldoPendiente(saldo);
                    r.setDiasMora(h.diasMora());
                    return ResponseEntity.ok(r);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** CU-67 (dec8): garantia pide lo aportado por cada participante para disolver con las cifras de su dueno. */
    @Override
    @Permiso("SERVICIO_GARANTIA")
    public ResponseEntity<AportadoDelGrupo> consultarAportadoPorParticipante(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-67", grupoId.toString());
        var salida = aportadoDelGrupo.getObject().de(grupoId, sesionDelAportado.actual());
        var respuesta = new AportadoDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setPorMoneda(salida.stream()
                .map(m -> {
                    var b = new AportadoEnUnaMoneda();
                    b.setMoneda(AportadoEnUnaMoneda.MonedaEnum.fromValue(m.moneda()));
                    b.setTotal(m.total().toPlainString());
                    b.setPorParticipante(m.porParticipante().stream()
                            .map(p -> {
                                var x = new AportadoDeUnParticipante();
                                x.setParticipanteId(p.participanteId());
                                x.setAportado(p.aportado().toPlainString());
                                return x;
                            })
                            .toList());
                    return b;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }
}
