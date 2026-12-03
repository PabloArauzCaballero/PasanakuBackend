package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarConsumoDeLimites;
import bo.aportaya.nucleofinanciero.web.generado.ConsumosDeLimiteApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ConsumoDeLimite;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ConsumoDeLimites;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * CU-40 · la lectura de servicio que {@code cumplimiento} hace del consumo de limites (H4.S5.M2). Antes la hacia
 * leyendo esta base; ahora pregunta por contrato con la identidad {@code SERVICIO_CUMPLIMIENTO} (ADR-024). Un usuario
 * final recibe 403: el consumo de otra persona no es una consulta de la app.
 *
 * <p>Solo identificadores en la traza (regla 90.2.1): la cuenta, nunca los importes.
 */
@RestController
public class ConsumoDeLimitesController implements ConsumosDeLimiteApi {

    private static final String SERVICIO = "SERVICIO_CUMPLIMIENTO";

    private final ConsultarConsumoDeLimites consumos;
    private final SesionDeLaPeticion sesion;

    public ConsumoDeLimitesController(ConsultarConsumoDeLimites consumos, SesionDeLaPeticion sesion) {
        this.consumos = consumos;
        this.sesion = sesion;
    }

    @Override
    @Permiso(SERVICIO)
    public ResponseEntity<ConsumoDeLimites> consultarConsumoDeLimites(UUID cuentaId) {
        Traza.marcarCasoDeUso("CU-40", cuentaId.toString());
        return consumos.ejecutar(cuentaId, IdentidadDeServicio.como(sesion, SERVICIO))
                .map(ConsumoDeLimitesController::respuesta)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static ConsumoDeLimites respuesta(ConsultarConsumoDeLimites.Salida salida) {
        var respuesta = new ConsumoDeLimites();
        respuesta.setCuentaId(salida.cuentaId());
        respuesta.setNivelDebidaDiligencia(salida.nivelDebidaDiligencia());
        respuesta.setAlCorteDe(salida.alCorteDe());
        respuesta.setConsumos(salida.consumos().stream()
                .map(c -> {
                    var item = new ConsumoDeLimite();
                    item.setLimiteId(c.limiteId());
                    item.setVentanaInicio(c.ventanaInicio());
                    item.setVentanaFin(c.ventanaFin());
                    var monto = new Dinero();
                    monto.setMonto(c.montoAcumulado().toString());
                    monto.setMoneda(Dinero.MonedaEnum.fromValue(c.moneda().name()));
                    item.setMontoAcumulado(monto);
                    item.setCantidadAcumulada(c.cantidadAcumulada());
                    return item;
                })
                .toList());
        return respuesta;
    }
}
