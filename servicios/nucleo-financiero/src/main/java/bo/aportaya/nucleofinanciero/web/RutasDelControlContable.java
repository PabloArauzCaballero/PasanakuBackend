package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU192ControlarElLibro;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.PedirReversoDesdeElLibro;
import bo.aportaya.nucleofinanciero.dominio.SituacionContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ClaseDeOperacion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ControlContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OperacionContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OperacionesCruzadas;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeAsientos;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeMovimientosPorRevisar;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.validation.ConstraintViolationException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-192 · de la operacion a su asiento y el control de lo que falta. Solo lectura; por setter, como las demas rutas. */
abstract class RutasDelControlContable extends RutasDelPozoParaAportes {

    private SesionDeLaPeticion sesionDelControl;
    private ObjectProvider<CU192ControlarElLibro> control;
    private ObjectProvider<ConsultarLibroDeAsientos> libroDelControl;
    private ObjectProvider<PedirReversoDesdeElLibro> pedirReverso;

    @Autowired
    void conControlContable(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU192ControlarElLibro> control,
            ObjectProvider<ConsultarLibroDeAsientos> libro,
            ObjectProvider<PedirReversoDesdeElLibro> pedirReverso) {
        this.sesionDelControl = sesion;
        this.control = control;
        this.libroDelControl = libro;
        this.pedirReverso = pedirReverso;
    }

    @Override
    @Permiso("CONTABILIDAD_LIBRO_LEER")
    public ResponseEntity<OperacionContable> verOperacionContable(ClaseDeOperacion clase, UUID operacionId) {
        Traza.marcarCasoDeUso("CU-192", operacionId.toString());
        var operacion = operaciones(clase, List.of(operacionId)).get(0);
        var salida = MapeoDelLibro.operacion(operacion);
        pedirReverso
                .getObject()
                .de(operacion.movimientos(), sesionDelControl.actual())
                .map(MapeoDeSolicitudesDeReverso::pedido)
                .ifPresent(salida::setReverso);
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("CONTABILIDAD_LIBRO_LEER")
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
    @Permiso("CONTABILIDAD_LIBRO_LEER")
    public ResponseEntity<ControlContable> resumirControlContable(LocalDate desde, LocalDate hasta) {
        Traza.marcarCasoDeUso("CU-192", "resumen");
        var caso = control.getObject();
        var periodo = caso.periodo(Optional.ofNullable(desde), Optional.ofNullable(hasta));
        return ResponseEntity.ok(
                MapeoDelLibro.control(caso.resumir(periodo, OrigenDeLaPeticion.ip(), sesionDelControl.actual())));
    }

    @Override
    @Permiso("CONTABILIDAD_LIBRO_LEER")
    public ResponseEntity<PaginaDeMovimientosPorRevisar> listarMovimientosPorRevisar(
            LocalDate desde, LocalDate hasta, String situacion, Integer limite, Long antesDeSecuencia) {
        Traza.marcarCasoDeUso("CU-192", "por-revisar");
        var caso = control.getObject();
        var periodo = caso.periodo(Optional.ofNullable(desde), Optional.ofNullable(hasta));
        return ResponseEntity.ok(MapeoDelLibro.porRevisar(caso.porRevisar(
                periodo,
                Optional.ofNullable(situacion).map(RutasDelControlContable::situacionPedida),
                Optional.ofNullable(antesDeSecuencia),
                limite,
                OrigenDeLaPeticion.ip(),
                sesionDelControl.actual())));
    }

    @Override
    @Permiso("CONTABILIDAD_LIBRO_LEER")
    public ResponseEntity<PaginaDeAsientos> listarAsientosQueNoCuadran(
            LocalDate desde, LocalDate hasta, Integer limite, Long antesDeNumero) {
        Traza.marcarCasoDeUso("CU-192", "no-cuadran");
        var periodo = control.getObject().periodo(Optional.ofNullable(desde), Optional.ofNullable(hasta));
        return ResponseEntity.ok(MapeoDelLibro.pagina(libroDelControl
                .getObject()
                .queNoCuadran(
                        periodo,
                        Optional.ofNullable(antesDeNumero),
                        limite,
                        OrigenDeLaPeticion.ip(),
                        sesionDelControl.actual())));
    }

    /** El contrato publica las tres que se pueden pedir; otra es un pedido mal hecho (400), no una falla nuestra. */
    private static SituacionContable situacionPedida(String situacion) {
        return Arrays.stream(SituacionContable.values())
                .filter(s -> s.name().equals(situacion) && s.seRevisa())
                .findFirst()
                .orElseThrow(() -> new ConstraintViolationException("situacion: valor no admitido", Set.of()));
    }
}
