package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Los recargos por atraso que quedan en el fondo al cerrar el grupo se reparten entre sus integrantes en proporcion a lo
 * que aporto cada uno (decision del dueno, 2026-12-30).
 *
 * <p>Redondeo declarado: cada parte se corta hacia abajo y los centavos que sobran se asignan de a uno, en orden de
 * identificador de participante ({@link ResiduoDeRedondeo}). La suma de las partes es siempre el sobrante.
 */
public final class SobranteDeRecargos {

    private SobranteDeRecargos() {}

    /** Vacio si no hay sobrante o nadie aporto: en ese caso la plata se queda en el fondo, no se inventa un dueno. */
    public static Map<UUID, Dinero> repartir(Dinero sobrante, Map<UUID, BigDecimal> aportado) {
        var partes = new ArrayList<ResiduoDeRedondeo.Parte>();
        new TreeMap<>(aportado).forEach((participante, monto) -> {
            if (monto.signum() > 0) {
                partes.add(new ResiduoDeRedondeo.Parte(participante, monto, 0, partes.size()));
            }
        });
        var reparto = new LinkedHashMap<UUID, Dinero>();
        if (sobrante.monto().signum() > 0 && !partes.isEmpty()) {
            ResiduoDeRedondeo.repartir(sobrante, partes).forEach(a -> reparto.put(a.participanteId(), a.monto()));
        }
        return reparto;
    }
}
