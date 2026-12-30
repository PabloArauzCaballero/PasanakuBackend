package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.RecargoDeMora;
import bo.aportaya.aportes.infraestructura.AccesosParaRecargo;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PersonasDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.RecargoPorDescargoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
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

/**
 * CU-21 · El recargo diario de las cuotas vencidas, dentro de la transaccion de {@link CU21CobrarAporte#generarRecargos}.
 *
 * <p>**Uno por obligacion, no uno por corrida**: el repositorio solo devuelve las vencidas que todavia no tienen
 * recargo, y cada recargo nuevo sale como {@code aportes.recargo_generado} por el outbox en la misma transaccion.
 */
final class RecargoDeLasVencidas {

    private final ObligacionRepositorio obligaciones;
    private final Outbox outbox;
    private final RecargoPorDescargoRepositorio desestimados = new RecargoPorDescargoRepositorio();
    private final PersonasDeAportesRepositorio personas = new PersonasDeAportesRepositorio();

    private final AccesosParaRecargo accesos = new AccesosParaRecargo();

    RecargoDeLasVencidas(ObligacionRepositorio obligaciones, Outbox outbox) {
        this.obligaciones = obligaciones;
        this.outbox = outbox;
    }

    /** Los recargos creados hoy; ninguno para la obligacion sin politica o con recargo cero. */
    List<UUID> generar(DSLContext dsl, LocalDate hoy, UUID traza) {
        List<UUID> generados = new ArrayList<>();
        desestimados.turno(dsl);
        for (UUID obligacionId : obligaciones.vencidasSinRecargo(dsl, hoy)) {
            var obligacion = obligaciones.ver(dsl, obligacionId).orElseThrow();
            var politica = obligaciones.politicaDe(dsl, Optional.of(obligacion.grupoId()));
            if (politica.isEmpty()) {
                // Sin politica no se inventa un recargo: cobrar sin regla escrita
                // es exactamente lo que la persona va a reclamar, con razon.
                continue;
            }
            var p = politica.get();
            // R-GRP-26: con la cuenta suspendida no se suma, y al volver esos dias no son atraso.
            var persona = personas.deLaCuota(dsl, obligacionId);
            if (persona.filter(u -> Datos.comoSistema(dsl, () -> accesos.frenado(dsl, u)))
                    .isPresent()) {
                continue;
            }
            int atraso = (int) ChronoUnit.DAYS.between(obligacion.finDeGracia(), hoy)
                    - persona.map(u -> Datos.comoSistema(
                                    dsl, () -> accesos.diasFrenados(dsl, u, obligacion.finDeGracia(), hoy)))
                            .orElse(0);
            var calculo = RecargoDeMora.calcular(
                    obligacion.saldo().pendiente(),
                    atraso,
                    new RecargoDeMora.Politica(
                            0,
                            RecargoDeMora.Tipo.valueOf(p.tipoRecargo()),
                            p.valorRecargo(),
                            Dinero.de(
                                    p.topeRecargo(),
                                    obligacion.saldo().esperado().moneda()),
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
                                    // Vacio si no se pudo identificar: a esa persona no se le avisa.
                                    "usuarioId", persona.map(UUID::toString).orElse(""),
                                    "monto", calculo.recargo().toString(),
                                    "moneda", calculo.recargo().moneda().name(),
                                    "severidad", calculo.severidad()),
                            traza));
        }
        return generados;
    }
}
