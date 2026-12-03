package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.MoraAlAbrirRepositorio;
import bo.aportaya.aportes.infraestructura.MoraAlAbrirRepositorio.PasadaAMora;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * P-16 (decision de Pablo, 2026-12-03; origen REV-8 R8-04) · «se puede abrir el periodo N con cuotas del N-1 impagas; la
 * cuota impaga pasa a EN_MORA y sigue el debido proceso».
 *
 * <p>Corre DENTRO de la transaccion que procesa {@code grupos.periodo_abierto} ({@link CU21AbrirCuotaDelPeriodo}): la
 * apertura de N no se frena; cada cuota de un periodo anterior del grupo con la gracia vencida y todavia impaga pasa a
 * {@code EN_MORA} (precondicion en el {@code UPDATE}, {@link MoraAlAbrirRepositorio#pasarAMoraLasVencidas}), deja una fila
 * append-only en {@code comun.bitacora_evento} y publica por outbox {@code aportes.cuota_en_mora}.
 *
 * <p><b>No sanciona</b> (regla 91.4): no genera recargo, no toca importes ni el mayor, no restringe a nadie. El evento es el
 * insumo del expediente de CU-25 ({@code garantia}), que nace con su plazo de descargo; abrirlo solo o por el organizador
 * es DECISION_REQUIRED (Pablo, A1 de EJEC19). Idempotente: un reintento o una segunda apertura no encuentra filas que
 * cumplan la precondicion y no escribe ni emite nada.
 */
@Component
public class MoraDeCuotasVencidas {

    /** El origen con el que el expediente de CU-25 registraria esta deteccion ({@code ck_..._origen_deteccion}). */
    public static final String ORIGEN = "AUTOMATICO_VENCIMIENTO";

    private final MoraAlAbrirRepositorio obligaciones;
    private final AuditoriaRepositorio auditoria;
    private final Outbox outbox;
    private final Reloj reloj;

    public MoraDeCuotasVencidas(
            MoraAlAbrirRepositorio obligaciones, AuditoriaRepositorio auditoria, Outbox outbox, Reloj reloj) {
        this.obligaciones = obligaciones;
        this.auditoria = auditoria;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** Las cuotas que esta apertura paso a {@code EN_MORA}; vacia si no habia ninguna o ya lo estaban. */
    public List<PasadaAMora> alAbrir(DSLContext dsl, CalendarioDelPeriodo.Periodo abierto, UUID correlationId) {
        LocalDate hoy = reloj.hoy();
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        List<PasadaAMora> pasadas = obligaciones.pasarAMoraLasVencidas(
                dsl, abierto.grupoId(), abierto.periodoId(), abierto.fechaLimitePago(), hoy);
        for (var c : pasadas) {
            int diasDeMora = (int) ChronoUnit.DAYS.between(c.finDeGracia(), hoy);
            // Rastro de un cambio de estado automatico sobre una deuda (regla 90.2.7): sin actor persona, sin importes.
            auditoria.registrar(
                    dsl,
                    "obligacion_aporte",
                    c.obligacionId(),
                    "CAMBIO_ESTADO",
                    null,
                    "SISTEMA",
                    correlationId,
                    null,
                    "{\"estado\":\"EN_MORA\",\"periodoAbiertoId\":\"%s\"}".formatted(abierto.periodoId()),
                    "P-16: se abrio el periodo " + abierto.numero() + " con esta cuota vencida e impaga",
                    ahora);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "aportes.cuota_en_mora",
                            "obligacion_aporte",
                            c.obligacionId(),
                            Map.of(
                                    "obligacionId", c.obligacionId().toString(),
                                    "grupoId", abierto.grupoId().toString(),
                                    "periodoId", c.periodoId().toString(),
                                    "cupoId", c.cupoId().toString(),
                                    "participanteId", c.participanteId().toString(),
                                    "periodoAbiertoId", abierto.periodoId().toString(),
                                    "montoPendiente", c.saldoPendiente().monto().toPlainString(),
                                    "moneda", c.saldoPendiente().moneda().name(),
                                    "diasMora", diasDeMora,
                                    "origenDeteccion", ORIGEN),
                            correlationId));
        }
        return pasadas;
    }

    /** R19-01 · ESQUELETO del rojo (H2.S1.M1): todavia no pasa nada a mora por vencimiento. */
    public List<PasadaAMora> alVencer(DSLContext dsl, UUID correlationId) {
        return List.of();
    }
}
