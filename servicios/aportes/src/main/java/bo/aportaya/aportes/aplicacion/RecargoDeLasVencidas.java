package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.RecargoDeMora;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CU-21 · El recargo diario de las cuotas vencidas, dentro de la transaccion de {@link CU21CobrarAporte#generarRecargos}.
 *
 * <p>**Uno por obligacion, no uno por corrida**: el repositorio solo devuelve las vencidas que todavia no tienen
 * recargo, y cada recargo nuevo sale como {@code aportes.recargo_generado} por el outbox en la misma transaccion.
 */
final class RecargoDeLasVencidas {

    private static final Logger BITACORA = LoggerFactory.getLogger(RecargoDeLasVencidas.class);

    private final ObligacionRepositorio obligaciones;
    private final Outbox outbox;

    RecargoDeLasVencidas(ObligacionRepositorio obligaciones, Outbox outbox) {
        this.obligaciones = obligaciones;
        this.outbox = outbox;
    }

    /** Los recargos creados hoy; ninguno para la obligacion sin politica, con la politica en otra moneda o con recargo cero. */
    List<UUID> generar(DSLContext dsl, LocalDate hoy, UUID traza) {
        List<UUID> generados = new ArrayList<>();
        for (UUID obligacionId : obligaciones.vencidasSinRecargo(dsl, hoy)) {
            var obligacion = obligaciones.ver(dsl, obligacionId).orElseThrow();
            var politica = obligaciones.politicaDe(dsl, Optional.of(obligacion.grupoId()));
            if (politica.isEmpty()) {
                // Sin politica no se inventa un recargo: cobrar sin regla escrita
                // es exactamente lo que la persona va a reclamar, con razon.
                continue;
            }
            var p = politica.get();
            Moneda moneda = obligacion.saldo().esperado().moneda();
            if (!moneda.name().equals(p.moneda())) {
                // El tope es un importe de la politica: leerlo en la moneda de la cuota lo cambia de valor.
                BITACORA.warn("obligacion {}: sin recargo, la politica {} no esta en {}", obligacionId, p.id(), moneda);
                continue;
            }
            int atraso = (int) ChronoUnit.DAYS.between(obligacion.finDeGracia(), hoy);
            var calculo = RecargoDeMora.calcular(
                    obligacion.saldo().pendiente(),
                    atraso,
                    new RecargoDeMora.Politica(
                            0,
                            RecargoDeMora.Tipo.valueOf(p.tipoRecargo()),
                            p.valorRecargo(),
                            Dinero.de(p.topeRecargo(), moneda),
                            p.diasParaMoraGrave(),
                            p.diasParaIncumplimiento()));

            if (calculo.recargo().esCero()) {
                continue;
            }
            UUID recargoId = obligaciones.crearRecargo(
                    dsl, obligacion, calculo.recargo(), calculo.diasDeMora(), hoy.plusDays(1));
            generados.add(recargoId);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "aportes.recargo_generado",
                            "obligacion_aporte",
                            recargoId,
                            Map.of(
                                    "obligacionOrigenId", obligacion.id().toString(),
                                    "monto", calculo.recargo().toString(),
                                    "severidad", calculo.severidad()),
                            traza));
        }
        return generados;
    }
}
