package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio;
import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio.Vinculo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lo que se le pregunta a {@code publicidad} para una firma: una vez por persona y negocio, y con un tope para todas juntas. Sin el, un
 * lote de muchos negocios con {@code publicidad} lenta tardaria mas que el pedido entero. Lo que no se pudo saber no se firma.
 */
final class QuienTieneParte {

    private static final CodigoError SIN_COMPROBAR = CodigoError.de(11, 26);
    private static final int REINTENTAR_EN_SEGUNDOS = 30;

    private final VinculosDelNegocio vinculos;
    private final long hasta;
    private final Map<List<UUID>, Boolean> sabidos = new HashMap<>();

    QuienTieneParte(VinculosDelNegocio vinculos, Duration tope) {
        this.vinculos = vinculos;
        this.hasta = System.nanoTime() + tope.toNanos();
    }

    boolean en(UUID negocio, UUID persona) {
        return sabidos.computeIfAbsent(List.of(negocio, persona), nueva -> preguntar(negocio, persona));
    }

    private boolean preguntar(UUID negocio, UUID persona) {
        if (System.nanoTime() - hasta >= 0) {
            throw sinComprobar(
                    "No llegamos a comprobar todos esos negocios. No se firmo nada: proba con menos retiros.");
        }
        Vinculo vinculo;
        try {
            vinculo = vinculos.entre(negocio, persona);
        } catch (RuntimeException sinRespuesta) {
            vinculo = Vinculo.NO_SE_SABE;
        }
        if (vinculo == Vinculo.NO_SE_SABE) {
            throw sinComprobar(
                    "No pudimos comprobar quien puede firmar. No se firmo nada: volve a intentar en un momento.");
        }
        return vinculo == Vinculo.PARTE;
    }

    private static ServicioNoDisponible sinComprobar(String mensaje) {
        return new ServicioNoDisponible(SIN_COMPROBAR, mensaje, REINTENTAR_EN_SEGUNDOS);
    }
}
