package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarOperacionesConfirmadas;
import bo.aportaya.nucleofinanciero.dominio.OperacionDelLibro;
import bo.aportaya.nucleofinanciero.web.generado.BilleteraApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OperacionConfirmada;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeOperacionesConfirmadas;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * CU-41 y CU-42 · las operaciones confirmadas que {@code cumplimiento} evalua, con la identidad
 * {@code SERVICIO_CUMPLIMIENTO} (ADR-024). Una persona, un operador y cualquier otro servicio reciben 403.
 *
 * <p>Por setter y con {@link ObjectProvider}, como {@link RutasDeConsumoDeLimitesDeLaBilletera}.
 */
abstract class RutasDeOperacionesConfirmadas implements BilleteraApi {

    private static final String SERVICIO = "SERVICIO_CUMPLIMIENTO";

    private SesionDeLaPeticion sesionDeOperaciones;
    private ObjectProvider<ConsultarOperacionesConfirmadas> operaciones;

    @Autowired
    void conOperacionesConfirmadas(
            SesionDeLaPeticion sesion, ObjectProvider<ConsultarOperacionesConfirmadas> operaciones) {
        this.sesionDeOperaciones = sesion;
        this.operaciones = operaciones;
    }

    @Override
    @Permiso("SERVICIO_CUMPLIMIENTO")
    public ResponseEntity<PaginaDeOperacionesConfirmadas> listarOperacionesConfirmadas(Long despuesDe, Integer limite) {
        Traza.marcarCasoDeUso("CU-41", "operaciones");
        var pagina = new PaginaDeOperacionesConfirmadas();
        pagina.setOperaciones(
                operaciones
                        .getObject()
                        .despuesDe(despuesDe, limite, IdentidadDeServicio.como(sesionDeOperaciones, SERVICIO))
                        .stream()
                        .map(RutasDeOperacionesConfirmadas::respuesta)
                        .toList());
        return ResponseEntity.ok(pagina);
    }

    @Override
    @Permiso("SERVICIO_CUMPLIMIENTO")
    public ResponseEntity<PaginaDeOperacionesConfirmadas> listarOperacionesDeUnaPersona(
            UUID titularId, OffsetDateTime desde, Long despuesDe, Integer limite) {
        Traza.marcarCasoDeUso("CU-41", titularId.toString());
        var pagina = new PaginaDeOperacionesConfirmadas();
        pagina.setOperaciones(operaciones
                .getObject()
                .deLaPersona(
                        titularId, desde, despuesDe, limite, IdentidadDeServicio.como(sesionDeOperaciones, SERVICIO))
                .stream()
                .map(RutasDeOperacionesConfirmadas::respuesta)
                .toList());
        return ResponseEntity.ok(pagina);
    }

    @Override
    @Permiso("SERVICIO_CUMPLIMIENTO")
    public ResponseEntity<OperacionConfirmada> verOperacionConfirmada(UUID transaccionId) {
        Traza.marcarCasoDeUso("CU-41", transaccionId.toString());
        return operaciones
                .getObject()
                .ver(transaccionId, IdentidadDeServicio.como(sesionDeOperaciones, SERVICIO))
                .map(RutasDeOperacionesConfirmadas::respuesta)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static OperacionConfirmada respuesta(OperacionDelLibro operacion) {
        var monto = new Dinero();
        monto.setMonto(operacion.monto().monto().setScale(2).toPlainString());
        monto.setMoneda(Dinero.MonedaEnum.fromValue(operacion.monto().moneda().name()));
        var respuesta = new OperacionConfirmada();
        respuesta.setTransaccionId(operacion.id());
        respuesta.setSecuencia(operacion.secuencia());
        respuesta.setTipo(operacion.tipo());
        operacion.titularId().ifPresent(respuesta::setTitularId);
        respuesta.setMonto(monto);
        respuesta.setOcurridaEn(operacion.ocurridaEn());
        return respuesta;
    }
}
