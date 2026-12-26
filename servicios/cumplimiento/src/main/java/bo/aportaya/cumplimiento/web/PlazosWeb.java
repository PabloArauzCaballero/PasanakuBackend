package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.aplicacion.ConsultarPlazos;
import bo.aportaya.cumplimiento.aplicacion.RegistrarRevisionDeConocimiento;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Cursor;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Situacion;
import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento.Hecha;
import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento.Resultado;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaRevisionDeConocimiento;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDePlazos;
import bo.aportaya.cumplimiento.web.generado.modelo.PlazoPendiente;
import bo.aportaya.cumplimiento.web.generado.modelo.RevisionDeConocimiento;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaRevisionDeConocimiento;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** Traduce los plazos al contrato. El permiso lo declara {@code UifController}. */
@Component
class PlazosWeb {

    private final ConsultarPlazos consulta;
    private final RegistrarRevisionDeConocimiento revisiones;
    private final SesionDeLaPeticion sesion;

    PlazosWeb(ConsultarPlazos consulta, RegistrarRevisionDeConocimiento revisiones, SesionDeLaPeticion sesion) {
        this.consulta = consulta;
        this.revisiones = revisiones;
        this.sesion = sesion;
    }

    ResponseEntity<PaginaDePlazos> listar(Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-06", "plazos");
        Optional<Cursor> desde = despuesDe == null || despuesDeId == null
                ? Optional.empty()
                : Optional.of(new Cursor(despuesDe, despuesDeId));
        var p = consulta.pagina(desde, limite, sesion.actual());
        var salida = new PaginaDePlazos();
        salida.setItems(p.items().stream().map(PlazosWeb::fila).toList());
        salida.setVencidos(p.totales().get(Situacion.VENCIDO));
        salida.setPorVencer(p.totales().get(Situacion.POR_VENCER));
        salida.setSinPlazo(p.totales().get(Situacion.SIN_PLAZO));
        salida.setProximoDespuesDe(p.proximo().map(Cursor::venceEn).orElse(null));
        salida.setProximoDespuesDeId(p.proximo().map(Cursor::id).orElse(null));
        return ResponseEntity.ok(salida);
    }

    ResponseEntity<RevisionDeConocimiento> revision(UUID calificacionId) {
        Traza.marcarCasoDeUso("CU-06", "revision");
        var r = revisiones.consultar(calificacionId, sesion.actual());
        return ResponseEntity.ok(new RevisionDeConocimiento()
                .calificacionId(r.calificacionId())
                .usuarioId(r.usuarioId())
                .nivelDeRiesgo(RevisionDeConocimiento.NivelDeRiesgoEnum.fromValue(r.nivelDeRiesgo()))
                .cadaCuantosMeses(r.cadaCuantosMeses())
                .venceEl(r.venceEl())
                .anteriorEl(r.anterior().map(Hecha::fecha).orElse(null))
                .anteriorResultado(r.anterior().map(Hecha::resultado).orElse(null)));
    }

    ResponseEntity<SalidaRevisionDeConocimiento> registrar(UUID calificacionId, EntradaRevisionDeConocimiento cuerpo) {
        Traza.marcarCasoDeUso("CU-06", "revision");
        var r = revisiones.registrar(
                calificacionId,
                Resultado.valueOf(cuerpo.getResultado().getValue()),
                cuerpo.getFundamento(),
                cuerpo.getRespaldo(),
                sesion.actual());
        return ResponseEntity.status(r.esNueva() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(new SalidaRevisionDeConocimiento()
                        .revisionId(r.revisionId())
                        .resultado(SalidaRevisionDeConocimiento.ResultadoEnum.fromValue(
                                r.resultado().name()))
                        .registradaEl(r.registradaEl())
                        .proximaEl(r.proximaEl()));
    }

    private static PlazoPendiente fila(PlazoDeCumplimiento p) {
        return new PlazoPendiente()
                .tipo(PlazoPendiente.TipoEnum.fromValue(p.tipo().name()))
                .referenciaId(p.referenciaId())
                .referencia(p.referencia().orElse(null))
                .venceEl(p.venceEl().orElse(null))
                .situacion(PlazoPendiente.SituacionEnum.fromValue(p.situacion().name()));
    }
}
