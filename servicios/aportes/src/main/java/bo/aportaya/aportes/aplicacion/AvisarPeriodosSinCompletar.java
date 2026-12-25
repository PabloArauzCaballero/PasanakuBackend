package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.PeriodosSinCompletarRepositorio;
import bo.aportaya.aportes.infraestructura.PeriodosSinCompletarRepositorio.PeriodoSinCompletar;
import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Paso el dia de pago y al grupo le falta completar: {@code aportes.periodo_sin_completar}, para que quien espera su entrega
 * sepa por que no le llega. <b>Una vez por periodo en toda su vida</b>: la marca y el evento van en la misma transaccion.
 *
 * <p>No espera el fin de la gracia ({@code aportes.cuota_en_mora}), que llega dias despues y una vez por cuota. No dice quien
 * debe ni cuanto falta: el evento lleva solo identificadores del periodo y del grupo.
 *
 * <p>Antes de emitir toma el candado del periodo, el mismo de {@link AvisoDePeriodoRecaudado}, y vuelve a mirar: si el ultimo
 * pago entro entre la lista y el aviso, no sale nada.
 */
@Service
public class AvisarPeriodosSinCompletar {

    private static final Logger BITACORA = LoggerFactory.getLogger(AvisarPeriodosSinCompletar.class);

    static final String TIPO = "aportes.periodo_sin_completar";

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final PeriodosSinCompletarRepositorio periodos;
    private final AvisoDePeriodoRecaudado recaudo;
    private final Consumidos marcas;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int tanda;

    public AvisarPeriodosSinCompletar(
            Datos datos,
            PlatformTransactionManager transacciones,
            PeriodosSinCompletarRepositorio periodos,
            RecaudoRepositorio recaudos,
            Consumidos marcas,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.aportes.trabajos.periodos-sin-completar.tanda}") int tanda) {
        if (tanda < 1) {
            throw new IllegalStateException("periodos-sin-completar.tanda tiene que ser mayor que cero");
        }
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.periodos = periodos;
        this.recaudo = new AvisoDePeriodoRecaudado(recaudos, outbox);
        this.marcas = marcas;
        this.outbox = outbox;
        this.reloj = reloj;
        this.tanda = tanda;
    }

    /** Cuantos periodos aviso esta corrida. Uno que falla no deja sin aviso a los demas: se reintenta en la siguiente. */
    public int correr(ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        List<PeriodoSinCompletar> pendientes = transaccion.execute(
                t -> datos.conContexto(ctx, dsl -> periodos.porAvisar(dsl, reloj.hoy(), ahora, tanda)));
        int avisados = 0;
        for (var p : pendientes) {
            try {
                boolean aviso = transaccion.execute(t -> datos.conContexto(ctx, dsl -> avisar(dsl, p, ahora, ctx)));
                avisados += aviso ? 1 : 0;
            } catch (RuntimeException fallo) {
                BITACORA.error("periodo {}: no se pudo avisar que le falta completar", p.periodoId(), fallo);
            }
        }
        return avisados;
    }

    private boolean avisar(DSLContext dsl, PeriodoSinCompletar p, OffsetDateTime ahora, ContextoSesion ctx) {
        if (recaudo.completoConCandado(dsl, p.periodoId())
                || !marcas.registrar(dsl, p.periodoId(), PeriodosSinCompletarRepositorio.MARCA)) {
            return false;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        TIPO,
                        AvisoDePeriodoRecaudado.AGREGADO,
                        p.periodoId(),
                        Map.of(
                                "periodoId", p.periodoId().toString(),
                                "grupoId", p.grupoId().toString(),
                                "ocurridoEn", ahora.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
                        UUID.fromString(ctx.traza().id())));
        return true;
    }
}
