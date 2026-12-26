package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.web.generado.UifApi;
import bo.aportaya.cumplimiento.web.generado.modelo.ControlDeOperaciones;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaEnvioReporte;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaGeneracionReporte;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaRequerimientoDeAutoridad;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaRespuestaRequerimiento;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaRevisionDeConocimiento;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeFormulariosDeOperacion;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDePlazos;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeReportesRegulatorios;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeRequerimientos;
import bo.aportaya.cumplimiento.web.generado.modelo.RespuestaPreparada;
import bo.aportaya.cumplimiento.web.generado.modelo.RevisionDeConocimiento;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaReporteRegulatorio;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaRequerimientoDeAutoridad;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaRevisionDeConocimiento;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * La pagina de {@code /uif}: formularios de operaciones (CU-41, CU-42), reportes regulatorios (CU-43) y requerimientos de autoridad (CU-45) para el
 * oficial de cumplimiento (backoffice carril A · H9): las colas, que Auditoria tambien lee, y las acciones.
 */
@RestController
public class UifController implements UifApi {

    private final TableroDeCumplimientoWeb tablero;
    private final AccionesDeCumplimientoWeb acciones;
    private final OperacionesUifWeb operaciones;
    private final PlazosWeb plazos;

    public UifController(
            TableroDeCumplimientoWeb tablero,
            AccionesDeCumplimientoWeb acciones,
            OperacionesUifWeb operaciones,
            PlazosWeb plazos) {
        this.tablero = tablero;
        this.acciones = acciones;
        this.operaciones = operaciones;
        this.plazos = plazos;
    }

    // Permiso propio y sin alternativa: ver los formularios no se hereda de reportar ni de auditar.
    @Override
    @Permiso("OPERACIONES_RELEVANTES_VER")
    public ResponseEntity<PaginaDeFormulariosDeOperacion> listarFormulariosDeOperacion(
            String periodo,
            List<String> formularios,
            Boolean soloSinDeclaracion,
            Integer limite,
            OffsetDateTime antesDe,
            UUID antesDeId) {
        return operaciones.formularios(periodo, formularios, soloSinDeclaracion, limite, antesDe, antesDeId);
    }

    @Override
    @Permiso("OPERACIONES_RELEVANTES_VER")
    public ResponseEntity<ControlDeOperaciones> consultarControlDeOperaciones() {
        return operaciones.control();
    }

    @Override
    @Permiso("CUMPLIMIENTO_REPORTAR")
    public ResponseEntity<PaginaDePlazos> listarPlazosDeCumplimiento(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        return plazos.listar(limite, despuesDe, despuesDeId);
    }

    @Override
    @Permiso("CUMPLIMIENTO_REPORTAR")
    public ResponseEntity<RevisionDeConocimiento> consultarRevisionDeConocimiento(UUID calificacionId) {
        return plazos.revision(calificacionId);
    }

    // Quien la hizo es la sesion: el cuerpo no lleva actor ni fecha (R-UIF-25).
    @Override
    @Permiso("CUMPLIMIENTO_REPORTAR")
    public ResponseEntity<SalidaRevisionDeConocimiento> registrarRevisionDeConocimiento(
            UUID idempotencyKey, UUID calificacionId, EntradaRevisionDeConocimiento cuerpo) {
        return plazos.registrar(calificacionId, cuerpo);
    }

    @Override
    @Permiso("CUMPLIMIENTO_REPORTAR")
    public ResponseEntity<SalidaReporteRegulatorio> generarReporteRegulatorio(
            UUID idempotencyKey, EntradaGeneracionReporte cuerpo) {
        return acciones.generar(cuerpo);
    }

    // El aprobador es la sesion: el CU exige que no sea quien genero (R-SEG-04).
    @Override
    @Permiso("CUMPLIMIENTO_REPORTAR")
    public ResponseEntity<SalidaReporteRegulatorio> aprobarYEnviarReporte(
            UUID idempotencyKey, EntradaEnvioReporte cuerpo) {
        return acciones.enviar(cuerpo);
    }

    @Override
    @Permiso("REQUERIMIENTO_AUTORIDAD_GESTIONAR")
    public ResponseEntity<SalidaRequerimientoDeAutoridad> registrarRequerimientoDeAutoridad(
            UUID idempotencyKey, EntradaRequerimientoDeAutoridad cuerpo) {
        return acciones.registrar(cuerpo);
    }

    @Override
    @Permiso("REQUERIMIENTO_AUTORIDAD_GESTIONAR")
    public ResponseEntity<SalidaRequerimientoDeAutoridad> prepararRespuestaDeRequerimiento(
            UUID idempotencyKey, UUID requerimientoId, EntradaRespuestaRequerimiento cuerpo) {
        return acciones.preparar(requerimientoId, cuerpo);
    }

    @Override
    @Permiso("REQUERIMIENTO_AUTORIDAD_APROBAR")
    public ResponseEntity<RespuestaPreparada> consultarRespuestaDeRequerimiento(UUID requerimientoId) {
        return acciones.respuestaPreparada(requerimientoId);
    }

    @Override
    @Permiso("REQUERIMIENTO_AUTORIDAD_APROBAR")
    public ResponseEntity<SalidaRequerimientoDeAutoridad> aprobarRespuestaDeRequerimiento(
            UUID idempotencyKey, UUID requerimientoId, EntradaRespuestaRequerimiento cuerpo) {
        return acciones.aprobar(requerimientoId, cuerpo);
    }

    @Override
    @Permiso("CUMPLIMIENTO_REPORTAR")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<PaginaDeReportesRegulatorios> listarReportesRegulatorios(
            List<String> estados, Integer limite, LocalDate antesDe, UUID antesDeId) {
        return tablero.reportes(estados, limite, antesDe, antesDeId);
    }

    @Override
    @Permiso("REQUERIMIENTO_AUTORIDAD_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<PaginaDeRequerimientos> listarRequerimientosDeAutoridad(
            List<String> estados, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        return tablero.requerimientos(estados, limite, antesDe, antesDeId);
    }
}
