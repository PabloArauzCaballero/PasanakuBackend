package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU193ExportarElLibro;
import bo.aportaya.nucleofinanciero.aplicacion.CU193ReportesDelLibro;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos.Consulta;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRepartos;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Situacion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.AsientoDelMayor;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OrigenDeAsiento;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeAsientos;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRepartos;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SituacionDeAsiento;
import bo.aportaya.nucleofinanciero.web.generado.modelo.TipoDeMovimiento;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * CU-24, CU-193 · el libro de asientos para operadores. Por setter: el constructor de {@link ContabilidadController} no cambia.
 */
abstract class RutasDelLibroDeAsientos extends RutasDelControlContable {

    private SesionDeLaPeticion sesionDeAsientos;
    private ObjectProvider<ConsultarLibroDeAsientos> asientos;
    private ObjectProvider<CU193ExportarElLibro> exportador;
    private ObjectProvider<ConsultarRepartos> repartos;
    private ObjectProvider<CU193ReportesDelLibro> reportes;

    @Autowired
    void conLibroDeAsientos(
            SesionDeLaPeticion sesion,
            ObjectProvider<ConsultarLibroDeAsientos> asientos,
            ObjectProvider<CU193ExportarElLibro> exportador,
            ObjectProvider<ConsultarRepartos> repartos,
            ObjectProvider<CU193ReportesDelLibro> reportes) {
        this.sesionDeAsientos = sesion;
        this.asientos = asientos;
        this.exportador = exportador;
        this.repartos = repartos;
        this.reportes = reportes;
    }

    @Override
    @Permiso("CONTABILIDAD_LIBRO_LEER")
    public ResponseEntity<PaginaDeAsientos> listarAsientos(
            OrigenDeAsiento origenTipo,
            UUID origenId,
            LocalDate desde,
            LocalDate hasta,
            String cuentaCodigo,
            Integer limite,
            Long antesDeNumero,
            String moneda,
            SituacionDeAsiento situacion,
            TipoDeMovimiento tipoDeMovimiento) {
        Traza.marcarCasoDeUso("CU-24", "listado");
        var consulta = consulta(
                origenTipo, origenId, desde, hasta, cuentaCodigo, moneda, situacion, tipoDeMovimiento, antesDeNumero);
        var pagina = asientos.getObject()
                .listar(consulta, limite == null ? 25 : limite, OrigenDeLaPeticion.ip(), sesionDeAsientos.actual());
        return ResponseEntity.ok(MapeoDelLibro.pagina(pagina));
    }

    @Override
    @Permiso("CONTABILIDAD_LIBRO_LEER")
    public ResponseEntity<AsientoDelMayor> verAsiento(UUID asientoId) {
        Traza.marcarCasoDeUso("CU-24", asientoId.toString());
        return ResponseEntity.ok(MapeoDelLibro.asiento(
                asientos.getObject().ver(asientoId, OrigenDeLaPeticion.ip(), sesionDeAsientos.actual())));
    }

    /** El permiso de los reportes contables y no el de lectura: mirar una pagina no habilita a llevarse el libro. */
    @Override
    @Permiso("CONTABILIDAD_ERP_REPORTES")
    public ResponseEntity<Resource> exportarAsientos(
            OrigenDeAsiento origenTipo,
            UUID origenId,
            LocalDate desde,
            LocalDate hasta,
            String cuentaCodigo,
            String moneda,
            SituacionDeAsiento situacion,
            TipoDeMovimiento tipoDeMovimiento) {
        Traza.marcarCasoDeUso("CU-193", "exportacion");
        var consulta =
                consulta(origenTipo, origenId, desde, hasta, cuentaCodigo, moneda, situacion, tipoDeMovimiento, null);
        var archivo = exportador.getObject().exportar(consulta, OrigenDeLaPeticion.ip(), sesionDeAsientos.actual());
        return csv("libro-de-asientos", archivo.hash(), archivo.contenido());
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_REPORTES")
    public ResponseEntity<Resource> exportarSumasYSaldos(LocalDate desde, LocalDate hasta) {
        Traza.marcarCasoDeUso("CU-193", "sumas-y-saldos");
        var archivo =
                reportes.getObject().sumasYSaldos(desde, hasta, OrigenDeLaPeticion.ip(), sesionDeAsientos.actual());
        return csv("sumas-y-saldos", archivo.hash(), archivo.contenido());
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_REPORTES")
    public ResponseEntity<Resource> exportarMayor(String cuentaCodigo, LocalDate desde, LocalDate hasta) {
        Traza.marcarCasoDeUso("CU-193", "mayor");
        var archivo = reportes.getObject()
                .mayor(cuentaCodigo, desde, hasta, OrigenDeLaPeticion.ip(), sesionDeAsientos.actual());
        return csv("mayor", archivo.hash(), archivo.contenido());
    }

    private static ResponseEntity<Resource> csv(String nombre, String hash, byte[] contenido) {
        return ResponseEntity.ok()
                .header("X-Hash-Contenido", hash)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + nombre + "-" + hash.substring(0, 8) + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(new ByteArrayResource(contenido));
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

    private static Consulta consulta(
            OrigenDeAsiento origenTipo,
            UUID origenId,
            LocalDate desde,
            LocalDate hasta,
            String cuentaCodigo,
            String moneda,
            SituacionDeAsiento situacion,
            TipoDeMovimiento tipoDeMovimiento,
            Long antesDeNumero) {
        return new Consulta(
                Optional.ofNullable(origenTipo).map(OrigenDeAsiento::getValue),
                Optional.ofNullable(origenId),
                Optional.ofNullable(desde),
                Optional.ofNullable(hasta),
                Optional.ofNullable(cuentaCodigo),
                Optional.ofNullable(moneda),
                Optional.ofNullable(situacion).map(s -> Situacion.valueOf(s.getValue())),
                Optional.ofNullable(tipoDeMovimiento).map(TipoDeMovimiento::getValue),
                Optional.ofNullable(antesDeNumero));
    }
}
