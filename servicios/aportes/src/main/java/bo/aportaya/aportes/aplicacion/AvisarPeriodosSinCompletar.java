package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.PeriodosSinCompletarRepositorio;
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
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    static final String TIPO = "aportes.periodo_sin_completar";

    private final Datos datos;
    private final PeriodosSinCompletarRepositorio periodos;
    private final AvisoDePeriodoRecaudado recaudo;
    private final Consumidos marcas;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int tanda;

    public AvisarPeriodosSinCompletar(
            Datos datos,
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
        this.periodos = periodos;
        this.recaudo = new AvisoDePeriodoRecaudado(recaudos, outbox);
        this.marcas = marcas;
        this.outbox = outbox;
        this.reloj = reloj;
        this.tanda = tanda;
    }

    /** Cuantos periodos aviso esta corrida. */
    @Transactional
    public int correr(ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        UUID correlacion = UUID.fromString(ctx.traza().id());
        return datos.conContexto(ctx, dsl -> {
            int avisados = 0;
            for (var p : periodos.porAvisar(dsl, reloj.hoy(), ahora, tanda)) {
                if (recaudo.completoConCandado(dsl, p.periodoId())
                        || !marcas.registrar(dsl, p.periodoId(), PeriodosSinCompletarRepositorio.MARCA)) {
                    continue;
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
                                correlacion));
                avisados++;
            }
            return avisados;
        });
    }
}
