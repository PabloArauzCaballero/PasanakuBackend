package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPuntualidadDelGrupo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PagarCuotaConfirmada;
import bo.aportaya.aportes.web.generado.modelo.CuotaPuntual;
import bo.aportaya.aportes.web.generado.modelo.PuntualidadDeUnParticipante;
import bo.aportaya.aportes.web.generado.modelo.PuntualidadDelGrupo;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * Lo que {@code transparencia} lee de aportes para otorgar «Grupo perfecto» (H3.S7.M3): si cada participante pago en
 * fecha cada cuota del ciclo. Aparte de {@link AportesController} para no crecer una pieza que ya tiene muchas rutas; por
 * setter y con {@link ObjectProvider}, el constructor del controlador no cambia. Solo identificadores en la traza (regla
 * 90.2.1).
 */
abstract class RutasDeLaPuntualidadParaTransparencia extends RutasDelAportadoParaGarantia {

    private SesionDeLaPeticion sesionDeLaPuntualidad;
    private ObjectProvider<ConsultarPuntualidadDelGrupo> puntualidadDelGrupo;

    protected RutasDeLaPuntualidadParaTransparencia(
            CU21CobrarAporte cu21,
            SesionDeLaPeticion sesion,
            HechosDeGrupos grupos,
            PagarCuotaConfirmada conSaldo,
            ObjectProvider<ConsultarObligacionesDelParticipante> obligacionesDelParticipante) {
        super(cu21, sesion, grupos, conSaldo, obligacionesDelParticipante);
    }

    @Autowired
    void conPuntualidadParaTransparencia(
            SesionDeLaPeticion sesion, ObjectProvider<ConsultarPuntualidadDelGrupo> puntualidad) {
        this.sesionDeLaPuntualidad = sesion;
        this.puntualidadDelGrupo = puntualidad;
    }

    @Override
    @Permiso("SERVICIO_TRANSPARENCIA")
    public ResponseEntity<PuntualidadDelGrupo> consultarPuntualidadDelGrupo(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-74", grupoId.toString());
        var salida = puntualidadDelGrupo
                .getObject()
                .de(grupoId, sesionDeLaPuntualidad.comoServicio("SERVICIO_TRANSPARENCIA"));
        var respuesta = new PuntualidadDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setResueltas(salida.resueltas());
        respuesta.setParticipantes(salida.participantes().stream()
                .map(p -> {
                    var x = new PuntualidadDeUnParticipante();
                    x.setParticipanteId(p.participanteId());
                    x.setCuotas(p.cuotas().stream()
                            .map(c -> {
                                var q = new CuotaPuntual();
                                q.setObligacionId(c.obligacionId());
                                q.setVencimiento(c.vencimiento());
                                q.setPuntual(c.puntual());
                                return q;
                            })
                            .toList());
                    return x;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }
}
