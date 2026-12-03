package bo.aportaya.transparencia.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.transparencia.aplicacion.ConsultarCalificacionesParaOrden;
import bo.aportaya.transparencia.web.generado.modelo.CalificacionParaOrden;
import bo.aportaya.transparencia.web.generado.modelo.FactorDeCalificacion;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * ADR-059 · La calificacion vigente de varias personas para que {@code grupos} fije el orden de cobro al iniciar un
 * grupo (CU-137). Es parte de {@link bo.aportaya.transparencia.web.generado.ReputacionApi} (el generador agrupa por
 * {@code /reputacion}) y vive en su propia clase, como {@link RutasDePerfilEnGrupo} y {@link RutasDeEtapas}.
 */
abstract class RutasDeCalificaciones extends RutasDePerfilEnGrupo {

    private final SesionDeLaPeticion sesion;
    private ConsultarCalificacionesParaOrden calificaciones;

    protected RutasDeCalificaciones(SesionDeLaPeticion sesion) {
        super(sesion);
        this.sesion = sesion;
    }

    /** Por setter, como {@link RutasDePerfilEnGrupo#conPerfiles}: el controlador ya recibe muchas dependencias. */
    @Autowired
    void conCalificaciones(ConsultarCalificacionesParaOrden calificaciones) {
        this.calificaciones = calificaciones;
    }

    /**
     * [CONTRATO · SOLO SERVICIO] El puntaje exacto de otras personas, con sus factores. Solo la identidad de servicio
     * de grupos: una sesion de persona —aunque comparta el grupo— y cualquier otro servicio reciben 403. El tamaño
     * (1 a 60) lo valida el contrato en la ruta, y el caso lo vuelve a exigir.
     */
    @Override
    @Permiso("SERVICIO_GRUPOS")
    public ResponseEntity<List<CalificacionParaOrden>> consultarCalificacionesParaOrden(List<UUID> usuarioId) {
        Traza.marcarCasoDeUso("CU-137", "calificaciones");

        return ResponseEntity.ok(calificaciones.ejecutar(usuarioId, sesion.actual()).stream()
                .map(RutasDeCalificaciones::aSalida)
                .toList());
    }

    static CalificacionParaOrden aSalida(ConsultarCalificacionesParaOrden.Calificacion c) {
        var factores = c.factores().stream()
                .map(f -> new FactorDeCalificacion(f.codigo(), decimal(f.contribucion())))
                .toList();
        var salida = new CalificacionParaOrden(c.usuarioId(), c.tieneHistorial(), factores);
        salida.setPuntaje(c.puntaje() == null ? null : decimal(c.puntaje()));
        salida.setModeloVersion(c.modeloVersion());
        salida.setCalculadoEn(c.calculadoEn());
        return salida;
    }

    /** NUMERIC(6,2) en la base: la escala ya es 2, UNNECESSARY lo afirma en vez de redondear en silencio. */
    private static String decimal(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}
