package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.aplicacion.ConsultarPlazos;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Situacion;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDePlazos;
import bo.aportaya.cumplimiento.web.generado.modelo.PlazoPendiente;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** Traduce los plazos al contrato. El permiso lo declara {@code UifController}. */
@Component
class PlazosWeb {

    private final ConsultarPlazos consulta;
    private final SesionDeLaPeticion sesion;

    PlazosWeb(ConsultarPlazos consulta, SesionDeLaPeticion sesion) {
        this.consulta = consulta;
        this.sesion = sesion;
    }

    ResponseEntity<PaginaDePlazos> listar(Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-06", "plazos");
        var p = consulta.pagina(
                Optional.ofNullable(despuesDe), Optional.ofNullable(despuesDeId), limite, sesion.actual());
        var salida = new PaginaDePlazos();
        salida.setItems(p.items().stream().map(PlazosWeb::fila).toList());
        salida.setVencidos(p.totales().get(Situacion.VENCIDO));
        salida.setPorVencer(p.totales().get(Situacion.POR_VENCER));
        salida.setSinPlazo(p.totales().get(Situacion.SIN_PLAZO));
        salida.setProximoDespuesDe(
                p.ultimo().flatMap(PlazoDeCumplimiento::venceEn).orElse(null));
        salida.setProximoDespuesDeId(
                p.ultimo().map(PlazoDeCumplimiento::referenciaId).orElse(null));
        return ResponseEntity.ok(salida);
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
