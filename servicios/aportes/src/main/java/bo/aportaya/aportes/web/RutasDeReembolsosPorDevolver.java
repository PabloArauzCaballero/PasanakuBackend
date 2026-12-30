package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.ReembolsosPorDevolver;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeReembolsosPorDevolver;
import bo.aportaya.aportes.web.generado.modelo.ReembolsoPorDevolver;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-19 · lo aprobado que todavia no llego a la persona: lo miran Tesoreria y Auditoria. */
abstract class RutasDeReembolsosPorDevolver extends RutasDeRecargosPorDevolver {

    private SesionDeLaPeticion sesionDeQuienMira;
    private ObjectProvider<ReembolsosPorDevolver> porDevolver;

    /** Por setter: el constructor de {@link PagosController} no cambia. */
    @Autowired
    void conPorDevolver(SesionDeLaPeticion sesion, ObjectProvider<ReembolsosPorDevolver> porDevolver) {
        this.sesionDeQuienMira = sesion;
        this.porDevolver = porDevolver;
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<PaginaDeReembolsosPorDevolver> listarReembolsosPorDevolver(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-19", "por-devolver");
        // Un cursor a medias es entrada mal formada (400 AP-VAL-02), como en los pendientes.
        if ((despuesDe == null) != (despuesDeId == null)) {
            throw new jakarta.validation.ConstraintViolationException("cursor a medias", java.util.Set.of());
        }
        var pagina = porDevolver
                .getObject()
                .listar(despuesDe, despuesDeId, limite == null ? 25 : limite, sesionDeQuienMira.actual());
        var salida = new PaginaDeReembolsosPorDevolver();
        salida.setItems(pagina.items().stream()
                .map(r -> new ReembolsoPorDevolver(
                        r.reembolsoId(),
                        r.pagoId(),
                        r.canal(),
                        MapeoDeAportes.dinero(Dinero.de(r.monto(), Moneda.valueOf(r.moneda()))),
                        r.motivo(),
                        r.aprobadoEn()))
                .toList());
        if (pagina.hayMas()) {
            var ultimo = pagina.items().get(pagina.items().size() - 1);
            salida.setProximoDespuesDe(ultimo.aprobadoEn());
            salida.setProximoDespuesDeId(ultimo.reembolsoId());
        }
        return ResponseEntity.ok(salida);
    }
}
