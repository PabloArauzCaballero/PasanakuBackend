package bo.aportaya.garantia.dominio;

import static bo.aportaya.garantia.dominio.AporteAlFondo.CUENTA_POR_COBRAR_AL_MOROSO;
import static bo.aportaya.garantia.dominio.AporteAlFondo.FONDO_DEL_GRUPO;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

/**
 * El asiento del cierre (ADR-056, tabla de cuentas): la compensacion con la devolucion del moroso y el incobrable que
 * pagan los demas, las dos {@code D FONDO_DEL_GRUPO / H CUENTA_POR_COBRAR_AL_MOROSO} y en lineas separadas. La
 * devolucion la asienta {@code fondo_devuelto}.
 */
public final class AsientosDelCierreA5 {

    private AsientosDelCierreA5() {}

    public static Map<String, Object> castigo(UUID fondoId, RepartoDelCierreA5.Cierre cierre) {
        var partidas = new ArrayList<>(Partidas.dos(FONDO_DEL_GRUPO, CUENTA_POR_COBRAR_AL_MOROSO, cierre.compensado()));
        partidas.addAll(Partidas.dos(FONDO_DEL_GRUPO, CUENTA_POR_COBRAR_AL_MOROSO, cierre.repartido()));
        return Map.of("origenTipo", "AJUSTE", "origenId", fondoId.toString(), "partidas", partidas);
    }
}
