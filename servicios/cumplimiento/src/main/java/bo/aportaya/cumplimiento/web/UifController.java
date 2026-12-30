package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.web.generado.UifApi;
import bo.aportaya.cumplimiento.web.generado.modelo.ControlDeOperaciones;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaEnvioReporte;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaGeneracionReporte;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaRequerimientoDeAutoridad;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaRespuestaRequerimiento;
import bo.aportaya.cumplimiento.web.generado.modelo.OperacionesSinCotizacion;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeFormulariosDeOperacion;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeReportesRegulatorios;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeRequerimientos;
import bo.aportaya.cumplimiento.web.generado.modelo.PedidosDeAutoridadVencidos;
import bo.aportaya.cumplimiento.web.generado.modelo.RespuestaPreparada;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaReporteRegulatorio;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaRequerimientoDeAutoridad;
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

    public UifController(
            TableroDeCumplimientoWeb tablero, AccionesDeCumplimientoWeb acciones, OperacionesUifWeb operaciones) {
        this.tablero = tablero;
        this.acciones = acciones;
        this.operaciones = operaciones;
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

    // Condicion 102: Tesoreria ve cuantas esperan cotizacion y de que dias, nunca cuales.
    @Override
    @Permiso("TESORERIA_OPERAR")
    @PermisoAlternativo({"OPERACIONES_RELEVANTES_VER"})
    public ResponseEntity<OperacionesSinCotizacion> contarOperacionesSinCotizacion() {
        return operaciones.sinCotizacion();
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

    // Solo Cumplimiento y sin alternativa (ni auditoria): para los demas el indicador no existe.
    @Override
    @Permiso("REQUERIMIENTO_AUTORIDAD_VER")
    public ResponseEntity<PedidosDeAutoridadVencidos> contarRequerimientosVencidos() {
        return tablero.requerimientosVencidos();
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
