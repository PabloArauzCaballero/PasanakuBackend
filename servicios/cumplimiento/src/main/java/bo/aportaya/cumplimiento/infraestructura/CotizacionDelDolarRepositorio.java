package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.CotizacionDelDolar;
import bo.aportaya.cumplimiento.dominio.CotizacionDelDolar.EnDolares;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

/**
 * Que cotizacion rige el dia de una operacion (R-UIF-04). Lee {@code catalogo.tipo_cambio}, el catalogo compartido, donde
 * {@code tarifas} guarda cada dia la oficial del BCB (dolar a boliviano) y, si falta, la que cargan dos personas de Tesoreria.
 *
 * <p>Un dia habil rige solo la suya; en fin de semana o feriado, la ultima publicada ({@code fn_uif_cotizacion_desde}), con la
 * antiguedad maxima de la configuracion. El mismo dia, la oficial antes que la manual. Sin ninguna, la operacion queda pendiente
 * de medir, nunca se da por no alcanzada. Una corregida deja de regir.
 */
@Repository
public class CotizacionDelDolarRepositorio {

    private final int vigenciaEnDias;

    public CotizacionDelDolarRepositorio(
            @Value("${cumplimiento.umbrales-uif.cotizacion.vigencia-dias}") int vigenciaEnDias) {
        if (vigenciaEnDias < 0) {
            throw new IllegalStateException("La vigencia de la cotizacion no puede ser negativa");
        }
        this.vigenciaEnDias = vigenciaEnDias;
    }

    public int vigenciaEnDias() {
        return vigenciaEnDias;
    }

    public Optional<EnDolares> convertir(DSLContext dsl, BigDecimal monto, String moneda, LocalDate dia) {
        return switch (moneda) {
            case "USD" -> Optional.of(EnDolares.sinConvertir(monto));
            case "BOB" -> vigente(dsl, dia).map(cotizacion -> cotizacion.convertir(monto));
            default -> Optional.empty();
        };
    }

    private Optional<CotizacionDelDolar> vigente(DSLContext dsl, LocalDate dia) {
        return dsl.fetchOptional(
                        """
                        SELECT id, tipo_cambio, fecha, fuente FROM catalogo.tipo_cambio
                         WHERE moneda_origen = 'USD' AND moneda_destino = 'BOB' AND fuente IN ('BCB', 'MANUAL')
                           AND fecha BETWEEN cumplimiento.fn_uif_cotizacion_desde(?::date, ?) AND ?::date AND reemplazado_en IS NULL
                         ORDER BY fecha DESC, (fuente = 'BCB') DESC LIMIT 1
                        """,
                        dia,
                        vigenciaEnDias,
                        dia)
                .map(f -> new CotizacionDelDolar(
                        f.get("id", UUID.class),
                        f.get("tipo_cambio", BigDecimal.class),
                        f.get("fecha", LocalDate.class),
                        f.get("fuente", String.class)));
    }
}
