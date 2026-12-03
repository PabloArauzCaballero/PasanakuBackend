package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarConsumoDeLimites;
import bo.aportaya.nucleofinanciero.web.generado.BilleteraApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ConsumoDeLimite;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ConsumoDeLimites;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * CU-40 · la lectura de servicio que {@code cumplimiento} hace del consumo de limites de una billetera (H4.S5.M2), aparte
 * de {@link BilleteraController} (al limite de largo del barrido). Antes {@code cumplimiento} la hacia leyendo esta base;
 * ahora pregunta por contrato con la identidad {@code SERVICIO_CUMPLIMIENTO} (ADR-024). Un usuario final recibe 403: el
 * consumo de otra persona no es una consulta de la app. Solo identificadores en la traza (regla 90.2.1).
 *
 * <p>Por setter y con {@link ObjectProvider}: el constructor de {@link BilleteraController} no cambia, y las pruebas de
 * la capa web que cargan ese controlador por otras rutas no tienen que declarar este caso de uso.
 */
abstract class RutasDeConsumoDeLimitesDeLaBilletera implements BilleteraApi {

    private static final String SERVICIO = "SERVICIO_CUMPLIMIENTO";

    private SesionDeLaPeticion sesionDelConsumo;
    private ObjectProvider<ConsultarConsumoDeLimites> consumos;

    @Autowired
    void conConsumoDeLimites(SesionDeLaPeticion sesion, ObjectProvider<ConsultarConsumoDeLimites> consumos) {
        this.sesionDelConsumo = sesion;
        this.consumos = consumos;
    }

    @Override
    @Permiso("SERVICIO_CUMPLIMIENTO")
    public ResponseEntity<ConsumoDeLimites> consultarConsumoDeLimites(UUID cuentaId) {
        Traza.marcarCasoDeUso("CU-40", cuentaId.toString());
        return consumos.getObject()
                .ejecutar(cuentaId, IdentidadDeServicio.como(sesionDelConsumo, SERVICIO))
                .map(RutasDeConsumoDeLimitesDeLaBilletera::respuesta)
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
