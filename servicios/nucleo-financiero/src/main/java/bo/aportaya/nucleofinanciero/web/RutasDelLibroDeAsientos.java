package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos.AsientoConLineas;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRepartos;
import bo.aportaya.nucleofinanciero.web.generado.modelo.AsientoDelMayor;
import bo.aportaya.nucleofinanciero.web.generado.modelo.LineaDelMayor;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OrigenDeAsiento;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeAsientos;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRepartos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-24 · el libro de asientos para operadores (2.2.0). Por setter: el constructor de {@link ContabilidadController} no cambia. */
abstract class RutasDelLibroDeAsientos extends RutasDelPozoParaAportes {

    private SesionDeLaPeticion sesionDeAsientos;
    private ObjectProvider<ConsultarLibroDeAsientos> asientos;
    private ObjectProvider<ConsultarRepartos> repartos;

    @Autowired
    void conLibroDeAsientos(
            SesionDeLaPeticion sesion,
            ObjectProvider<ConsultarLibroDeAsientos> asientos,
            ObjectProvider<ConsultarRepartos> repartos) {
        this.sesionDeAsientos = sesion;
        this.asientos = asientos;
        this.repartos = repartos;
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CONTABILIDAD"})
    public ResponseEntity<PaginaDeAsientos> listarAsientos(
            OrigenDeAsiento origenTipo,
            UUID origenId,
            LocalDate desde,
            LocalDate hasta,
            String cuentaCodigo,
            Integer limite,
            Long antesDeNumero) {
        Traza.marcarCasoDeUso("CU-24", "listado");
        var pagina = asientos.getObject()
                .listar(
                        new ConsultarLibroDeAsientos.Consulta(
                                Optional.ofNullable(origenTipo).map(OrigenDeAsiento::getValue),
                                Optional.ofNullable(origenId),
                                Optional.ofNullable(desde),
                                Optional.ofNullable(hasta),
                                Optional.ofNullable(cuentaCodigo),
                                Optional.ofNullable(antesDeNumero)),
                        limite == null ? 25 : limite,
                        OrigenDeLaPeticion.ip(),
                        sesionDeAsientos.actual());
        var respuesta = new PaginaDeAsientos();
        respuesta.setItems(
                pagina.items().stream().map(RutasDelLibroDeAsientos::asiento).toList());
        pagina.proximoAntesDeNumero().ifPresent(respuesta::setProximoAntesDeNumero);
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CONTABILIDAD"})
    public ResponseEntity<AsientoDelMayor> verAsiento(UUID asientoId) {
        Traza.marcarCasoDeUso("CU-24", asientoId.toString());
        return ResponseEntity.ok(
                asiento(asientos.getObject().ver(asientoId, OrigenDeLaPeticion.ip(), sesionDeAsientos.actual())));
    }

    /** CU-215 · lo que no se pudo pagar de los grupos que terminaron. */
    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<PaginaDeRepartos> listarRepartosPorRevisar(Integer limite, UUID despuesDe) {
        Traza.marcarCasoDeUso("CU-215", "por-revisar");
        var pagina = repartos.getObject()
                .porRevisar(
                        Optional.ofNullable(despuesDe),
                        limite == null ? 20 : limite,
                        OrigenDeLaPeticion.ip(),
                        sesionDeAsientos.actual());
        return ResponseEntity.ok(MapeoDeRepartos.pagina(pagina, true));
    }

    /** CU-215 · los grupos que terminaron y no quedaron en cero, o que esperan el asiento de una entrega. */
    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeCierresPorRevisar>
            listarCierresPorRevisar(Integer limite, UUID despuesDe) {
        Traza.marcarCasoDeUso("CU-215", "cierres-por-revisar");
        return ResponseEntity.ok(MapeoDeRepartos.cierres(repartos.getObject()
                .cierresPorRevisar(
                        Optional.ofNullable(despuesDe),
                        limite == null ? 20 : limite,
                        OrigenDeLaPeticion.ip(),
                        sesionDeAsientos.actual())));
    }

    private static AsientoDelMayor asiento(AsientoConLineas x) {
        var a = x.asiento();
        var salida = new AsientoDelMayor();
        salida.setAsientoId(a.id());
        salida.setNumero(a.numero());
        salida.setFecha(a.fecha());
        salida.setGlosa(a.glosa());
        salida.setOrigenTipo(OrigenDeAsiento.fromValue(a.origenTipo()));
        salida.setOrigenId(a.origenId());
        a.grupoId().ifPresent(salida::setGrupoId);
        salida.setEstado(AsientoDelMayor.EstadoEnum.fromValue(a.estado()));
        a.reversaDe().ifPresent(salida::setReversaDe);
        a.reversadoPor().ifPresent(salida::setReversadoPor);
        // R-AUD-12: un asiento no mezcla monedas y no existe sin lineas, asi que la de la primera es la de todas.
        salida.setMoneda(AsientoDelMayor.MonedaEnum.fromValue(x.lineas().get(0).moneda()));
        salida.setTotalDebe(importe(x.totalDebe()));
        salida.setTotalHaber(importe(x.totalHaber()));
        salida.setLineas(x.lineas().stream()
                .map(l -> {
                    var linea = new LineaDelMayor();
                    linea.setCuentaCodigo(l.codigo());
                    linea.setCuentaNombre(l.nombre());
                    linea.setDebe(importe(l.debe()));
                    linea.setHaber(importe(l.haber()));
                    return linea;
                })
                .toList());
        return salida;
    }

    private static String importe(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}
