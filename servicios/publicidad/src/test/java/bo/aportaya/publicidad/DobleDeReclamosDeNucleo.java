package bo.aportaya.publicidad;

import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.dominio.RetencionEnReclamo;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DOBLE DECLARADO (regla 65) del contrato de reclamo de {@code nucleo-financiero} 3.53.0: congelar y resolver son
 * idempotentes por reclamo y la decision contraria se rechaza. NO es el nucleo: falta verificar contra el real.
 */
final class DobleDeReclamosDeNucleo implements RetencionEnReclamo {

    volatile Resultado alCongelar = Resultado.HECHO;
    volatile Resultado alResolver = Resultado.HECHO;
    final Map<UUID, UUID> congeladas = new ConcurrentHashMap<>();
    final Map<UUID, String> resueltas = new ConcurrentHashMap<>();
    final List<String> claves = new ArrayList<>();

    @Override
    public synchronized Respuesta congelar(UUID retencionId, UUID reclamoId, String clave) {
        claves.add(clave);
        if (alCongelar != Resultado.HECHO) {
            return Respuesta.de(alCongelar);
        }
        congeladas.putIfAbsent(retencionId, reclamoId);
        return Respuesta.hecho(retencionId, null);
    }

    @Override
    public synchronized Respuesta resolver(UUID retencionId, UUID reclamoId, String aFavorDe, String clave) {
        claves.add(clave);
        if (alResolver != Resultado.HECHO) {
            return Respuesta.de(alResolver);
        }
        if (!reclamoId.equals(congeladas.get(retencionId))) {
            return Respuesta.de(Resultado.RECHAZADA);
        }
        String previa = resueltas.putIfAbsent(retencionId, aFavorDe);
        return previa == null || previa.equals(aFavorDe)
                ? Respuesta.hecho(retencionId, null)
                : Respuesta.de(Resultado.YA_CERRADA);
    }
}
