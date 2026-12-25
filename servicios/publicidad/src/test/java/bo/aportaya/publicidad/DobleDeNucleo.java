package bo.aportaya.publicidad;

import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DOBLE DECLARADO de nucleo-financiero 1.9.0: misma clave → misma retencion (como R-BIL-06/R-BIL-19); despues de
 * ejecutar, pagar otra vez devuelve la misma transaccion (R-BIL-24). Los resultados se programan por prueba.
 */
final class DobleDeNucleo implements BilleteraDeCompras {
    volatile Resultado alRetener = Resultado.HECHO;
    volatile Resultado alMarcar = Resultado.HECHO;
    volatile Resultado alPagar = Resultado.HECHO;
    final Map<String, UUID> retenciones = new ConcurrentHashMap<>();
    final Map<UUID, UUID> pagos = new ConcurrentHashMap<>();
    final List<String> clavesDeRetencion = java.util.Collections.synchronizedList(new ArrayList<>());
    final List<String> clavesDePago = java.util.Collections.synchronizedList(new ArrayList<>());
    final List<UUID> liberaciones = java.util.Collections.synchronizedList(new ArrayList<>());
    final List<String> orden = java.util.Collections.synchronizedList(new ArrayList<>());

    @Override
    public Respuesta retener(
            UUID cuenta, BigDecimal monto, String moneda, UUID compraId, OffsetDateTime expira, String clave) {
        clavesDeRetencion.add(clave);
        if (alRetener != Resultado.HECHO) {
            return Respuesta.de(alRetener);
        }
        orden.add("retener");
        return Respuesta.hecho(retenciones.computeIfAbsent(clave, k -> UUID.randomUUID()), expira);
    }

    @Override
    public Respuesta marcarEjecucionPendiente(UUID retencionId, String clave) {
        orden.add("marcar");
        return alMarcar == Resultado.HECHO ? Respuesta.hecho(retencionId, null) : Respuesta.de(alMarcar);
    }

    @Override
    public Respuesta pagar(UUID retencionId, String clave) {
        clavesDePago.add(clave);
        if (alPagar != Resultado.HECHO) {
            return Respuesta.de(alPagar);
        }
        orden.add("pagar");
        return Respuesta.hecho(pagos.computeIfAbsent(retencionId, k -> UUID.randomUUID()), null);
    }

    @Override
    public Respuesta liberar(UUID retencionId, String clave) {
        liberaciones.add(retencionId);
        return Respuesta.hecho(retencionId, null);
    }
}
