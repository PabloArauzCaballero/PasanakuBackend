package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.web.generado.CumplimientoApi;
import bo.aportaya.cumplimiento.web.generado.modelo.AvisoALosAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.AvisoPorOtroMedio;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaDeAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaDeEstimacion;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaPruebaDeContinuidad;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaSesionDeComite;
import bo.aportaya.cumplimiento.web.generado.modelo.ListaDeAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeActas;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeEventosDeRiesgo;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeIncidentes;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDePruebasDeContinuidad;
import bo.aportaya.cumplimiento.web.generado.modelo.PedidoDeCierreDelAviso;
import bo.aportaya.cumplimiento.web.generado.modelo.ResolucionDeAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaActaDeComite;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaPruebaDeContinuidad;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/**
 * Las colas de {@code /cumplimiento} que lee el backoffice (carril A · H9): eventos de riesgo (CU-54),
 * incidentes (CU-55), pruebas de continuidad (CU-56) y actas de comite (CU-94), que Auditoria lee, y el
 * registro de una prueba de continuidad.
 *
 * <p>Es la base de {@link CumplimientoController}: el generador agrupa todo {@code /cumplimiento} en una
 * sola interfaz que un solo controlador implementa, y ese controlador ya esta en el limite de tamano. Los
 * metodos implementan los de {@code CumplimientoApi} (el mapeo HTTP lo pone la interfaz). Implementa la
 * interfaz ella misma: si no, la validacion de metodos ve una jerarquia paralela y rechaza el controlador.
 */
abstract class ColasDeCumplimientoWeb implements CumplimientoApi {

    private final TableroDeCumplimientoWeb tablero;
    private final AccionesDeCumplimientoWeb acciones;
    private final AfectadosPorIncidenteWeb afectados;

    protected ColasDeCumplimientoWeb(
            TableroDeCumplimientoWeb tablero, AccionesDeCumplimientoWeb acciones, AfectadosPorIncidenteWeb afectados) {
        this.tablero = tablero;
        this.acciones = acciones;
        this.afectados = afectados;
    }

    // CU-56: Riesgos registra la prueba que ejecuto TI; quien la ejecuto es el dato que se registra.
    @Override
    @Permiso("RESPONSABLE_RIESGOS")
    public ResponseEntity<SalidaPruebaDeContinuidad> registrarPruebaDeContinuidad(
            UUID idempotencyKey, EntradaPruebaDeContinuidad cuerpo) {
        return acciones.registrarPrueba(cuerpo);
    }

    // CU-94: quien levanta el acta es la sesion; el cuerpo no lleva actor.
    @Override
    @Permiso("GOBIERNO_SESIONAR")
    public ResponseEntity<SalidaActaDeComite> sesionarComite(UUID idempotencyKey, EntradaSesionDeComite cuerpo) {
        return acciones.sesionar(cuerpo);
    }

    @Override
    @Permiso("RESPONSABLE_RIESGOS")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<PaginaDeEventosDeRiesgo> listarEventosDeRiesgo(
            List<String> estados, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        return tablero.eventos(estados, limite, antesDe, antesDeId);
    }

    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO", "AUDITORIA_LEER"})
    public ResponseEntity<PaginaDeIncidentes> listarIncidentesDeSeguridad(
            List<String> estados, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        return tablero.incidentes(estados, limite, antesDe, antesDeId);
    }

    // CU-55: a quienes afecto lo ven Seguridad y Cumplimiento, y nadie mas (ni Auditoria, que lee la cola).
    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO"})
    public ResponseEntity<AvisoALosAfectados> consultarAvisoALosAfectados(UUID incidenteId) {
        return afectados.consultar(incidenteId);
    }

    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO"})
    public ResponseEntity<ListaDeAfectados> cargarAfectados(
            UUID incidenteId, UUID idempotencyKey, EntradaDeAfectados cuerpo) {
        return afectados.cargar(incidenteId, cuerpo);
    }

    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO"})
    public ResponseEntity<Void> resolverListaDeAfectados(
            UUID incidenteId, UUID listaId, UUID idempotencyKey, ResolucionDeAfectados cuerpo) {
        return afectados.resolver(incidenteId, listaId, cuerpo);
    }

    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO"})
    public ResponseEntity<PaginaDeAfectados> listarAfectados(
            UUID incidenteId, String situacion, Integer limite, UUID despuesDe) {
        return afectados.personas(incidenteId, situacion, limite, despuesDe);
    }

    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO"})
    public ResponseEntity<Void> registrarAvisoPorOtroMedio(
            UUID incidenteId, UUID usuarioId, UUID idempotencyKey, AvisoPorOtroMedio cuerpo) {
        return afectados.porOtroMedio(incidenteId, usuarioId, cuerpo);
    }

    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO"})
    public ResponseEntity<Void> estimarAfectados(UUID incidenteId, UUID idempotencyKey, EntradaDeEstimacion cuerpo) {
        return afectados.estimar(incidenteId, cuerpo);
    }

    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO"})
    public ResponseEntity<Void> resolverEstimacion(
            UUID incidenteId, UUID estimacionId, UUID idempotencyKey, ResolucionDeAfectados cuerpo) {
        return afectados.resolverEstimacion(incidenteId, estimacionId, cuerpo);
    }

    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO"})
    public ResponseEntity<Void> pedirCierreDelAviso(
            UUID incidenteId, UUID idempotencyKey, PedidoDeCierreDelAviso cuerpo) {
        return afectados.pedirCierre(incidenteId, cuerpo);
    }

    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO"})
    public ResponseEntity<Void> resolverCierreDelAviso(
            UUID incidenteId, UUID cierreId, UUID idempotencyKey, ResolucionDeAfectados cuerpo) {
        return afectados.resolverCierre(incidenteId, cierreId, cuerpo);
    }

    @Override
    @Permiso("RESPONSABLE_SEGURIDAD")
    @PermisoAlternativo({"OFICIAL_CUMPLIMIENTO"})
    public ResponseEntity<Void> notificarTitulares(UUID incidenteId, UUID idempotencyKey) {
        return afectados.cerrar(incidenteId);
    }

    @Override
    @Permiso("RESPONSABLE_RIESGOS")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<PaginaDePruebasDeContinuidad> listarPruebasDeContinuidad(
            Integer limite, LocalDate antesDe, UUID antesDeId) {
        return tablero.pruebas(limite, antesDe, antesDeId);
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<PaginaDeActas> listarActasDeComite(Integer limite, LocalDate antesDe, UUID antesDeId) {
        return tablero.actas(limite, antesDe, antesDeId);
    }
}
