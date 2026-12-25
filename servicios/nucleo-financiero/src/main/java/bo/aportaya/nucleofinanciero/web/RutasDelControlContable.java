package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU192ControlarElLibro;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos;
import bo.aportaya.nucleofinanciero.dominio.SituacionContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ClaseDeOperacion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ControlContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OperacionContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OperacionesCruzadas;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeAsientos;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeMovimientosSinAsiento;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-192 · de la operacion a su asiento y el control de lo que falta. Solo lectura; por setter, como las demas rutas. */
abstract class RutasDelControlContable extends RutasDelPozoParaAportes {

    private static final int LIMITE = 25;

    private SesionDeLaPeticion sesionDelControl;
    private ObjectProvider<CU192ControlarElLibro> control;
    private ObjectProvider<ConsultarLibroDeAsientos> libroDelControl;

    @Autowired
    void conControlContable(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU192ControlarElLibro> control,
            ObjectProvider<ConsultarLibroDeAsientos> libro) {
        this.sesionDelControl = sesion;
        this.control = control;
        this.libroDelControl = libro;
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CONTABILIDAD"})
    public ResponseEntity<OperacionContable> verOperacionContable(ClaseDeOperacion clase, UUID operacionId) {
        Traza.marcarCasoDeUso("CU-192", operacionId.toString());
        return ResponseEntity.ok(
                MapeoDelLibro.operacion(operaciones(clase, List.of(operacionId)).get(0)));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CONTABILIDAD"})
    public ResponseEntity<OperacionesCruzadas> cruzarOperacionesConElLibro(ClaseDeOperacion clase, List<UUID> ids) {
        Traza.marcarCasoDeUso("CU-192", "cruce");
        return ResponseEntity.ok(MapeoDelLibro.cruce(operaciones(clase, ids)));
    }

    private List<CU192ControlarElLibro.Operacion> operaciones(ClaseDeOperacion clase, List<UUID> ids) {
        return control.getObject()
                .operaciones(
                        bo.aportaya.nucleofinanciero.dominio.ClaseDeOperacion.valueOf(clase.getValue()),
                        ids,
                        OrigenDeLaPeticion.ip(),
                        sesionDelControl.actual());
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CONTABILIDAD"})
    public ResponseEntity<ControlContable> resumirControlContable(LocalDate desde, LocalDate hasta) {
        Traza.marcarCasoDeUso("CU-192", "resumen");
        var caso = control.getObject();
        var periodo = caso.periodo(Optional.ofNullable(desde), Optional.ofNullable(hasta));
        return ResponseEntity.ok(
                MapeoDelLibro.control(caso.resumir(periodo, OrigenDeLaPeticion.ip(), sesionDelControl.actual())));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CONTABILIDAD"})
    public ResponseEntity<PaginaDeMovimientosSinAsiento> listarMovimientosSinAsiento(
            LocalDate desde, LocalDate hasta, String situacion, Integer limite, Long antesDeSecuencia) {
        Traza.marcarCasoDeUso("CU-192", "sin-asiento");
        var caso = control.getObject();
        var periodo = caso.periodo(Optional.ofNullable(desde), Optional.ofNullable(hasta));
        return ResponseEntity.ok(MapeoDelLibro.sinAsiento(caso.sinAsiento(
                periodo,
                Optional.ofNullable(situacion).map(SituacionContable::valueOf),
                Optional.ofNullable(antesDeSecuencia),
                limite == null ? LIMITE : limite,
                OrigenDeLaPeticion.ip(),
                sesionDelControl.actual())));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CONTABILIDAD"})
    public ResponseEntity<PaginaDeAsientos> listarAsientosQueNoCuadran(
            LocalDate desde, LocalDate hasta, Integer limite, Long antesDeNumero) {
        Traza.marcarCasoDeUso("CU-192", "no-cuadran");
        var periodo = control.getObject().periodo(Optional.ofNullable(desde), Optional.ofNullable(hasta));
        return ResponseEntity.ok(MapeoDelLibro.pagina(libroDelControl
                .getObject()
                .queNoCuadran(
                        periodo,
                        Optional.ofNullable(antesDeNumero),
                        limite == null ? LIMITE : limite,
                        OrigenDeLaPeticion.ip(),
                        sesionDelControl.actual())));
    }
}
