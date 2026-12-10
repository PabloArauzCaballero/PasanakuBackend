package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.MoraAlAbrirRepositorio;
import bo.aportaya.aportes.infraestructura.MoraAlAbrirRepositorio.PasadaAMora;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * P-16 (decision de Pablo, 2026-12-03; origen REV-8 R8-04) · «se puede abrir el periodo N con cuotas del N-1 impagas; la
 * cuota impaga pasa a EN_MORA y sigue el debido proceso».
 *
 * <p>Dos disparadores, una transicion (R19-01): {@link #alVencer}, que corre el trabajo diario
 * ({@code MoraPorVencimientoDiaria}) el dia siguiente al fin de la gracia —el disparador real: con el calendario de
 * {@code grupos} la gracia del N-1 vence DESPUES de abrir N, y la del ultimo periodo no tiene apertura posterior—; y
 * {@link #alAbrir}, dentro de la transaccion de {@code grupos.periodo_abierto}, que se conserva para lo que ya este vencido
 * al abrir. Cada cuota que cambia ({@link MoraAlAbrirRepositorio}, precondicion en el {@code UPDATE}) deja una fila
 * append-only en {@code comun.bitacora_evento} y publica por outbox {@code aportes.cuota_en_mora}, que {@code garantia}
 * consume para abrir el expediente de CU-25 con su plazo de descargo (R19-02).
 *
 * <p><b>Un unico punto de transicion</b> (R19-07): los caminos que mueven el saldo de una cuota (pago parcial CU-21, reversa
 * CU-14, reembolso CU-19, compensacion CU-21) escriben su estado SIN mora y llaman a {@link #alMoverElSaldo}; nadie mas
 * escribe {@code EN_MORA}. El rastro y el aviso salen de un solo lugar ({@code registrar}) y <b>una sola vez por cuota en
 * toda su vida</b>: la marca {@code (claveDelAviso(obligacionId), MARCA_DEL_AVISO)} en {@code aportes.evento_consumido}
 * (clave primaria real, {@code INSERT ... ON CONFLICT DO NOTHING}) decide; dos caminos sobre la misma cuota, o una cuota que
 * sale de la mora y vuelve a entrar, no emiten un segundo aviso. Si el outbox falla, la marca se va con el rollback.
 *
 * <p><b>No sanciona</b> (regla 91.4): no genera recargo, no toca importes ni el mayor, no restringe a nadie. Idempotente:
 * otra corrida o el otro disparador no encuentra filas que cumplan la precondicion y no escribe ni emite nada.
 */
@Component
public class MoraDeCuotasVencidas {

    /** El origen con el que el expediente de CU-25 registra esta deteccion ({@code ck_..._origen_deteccion}). */
    public static final String ORIGEN = "AUTOMATICO_VENCIMIENTO";

    /** Que hecho la paso a mora (campo {@code disparador} del evento). */
    public static final String POR_APERTURA = "APERTURA_DE_PERIODO";

    public static final String POR_VENCIMIENTO = "VENCIMIENTO_DE_GRACIA";

    /** R19-07 · los movimientos de saldo que pueden dejar una cuota vencida impaga. */
    public static final String POR_COBRO_PARCIAL = "COBRO_PARCIAL";

    public static final String POR_REVERSA = "REVERSA_DE_APORTE";

    public static final String POR_REEMBOLSO = "REEMBOLSO";

    public static final String POR_COMPENSACION = "COMPENSACION";

    /** R19-07 · consumidor de la marca de «ya se aviso esta cuota» en {@code aportes.evento_consumido}. */
    static final String MARCA_DEL_AVISO = "aportes.cuota_en_mora.emitido";

    private final MoraAlAbrirRepositorio obligaciones;
    private final AuditoriaRepositorio auditoria;
    private final Outbox outbox;
    private final Consumidos marcas;
    private final Reloj reloj;

    public MoraDeCuotasVencidas(
            MoraAlAbrirRepositorio obligaciones,
            AuditoriaRepositorio auditoria,
            Outbox outbox,
            Consumidos marcas,
            Reloj reloj) {
        this.obligaciones = obligaciones;
        this.auditoria = auditoria;
        this.outbox = outbox;
        this.marcas = marcas;
        this.reloj = reloj;
    }

    /** R19-07 · la clave estable del aviso de una cuota: la misma en cualquier camino, corrida o reintento. */
    public static UUID claveDelAviso(UUID obligacionId) {
        return UUID.nameUUIDFromBytes(("aportes.cuota_en_mora:" + obligacionId).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * R19-07 · despues de que un movimiento escribio el estado sin mora de la cuota ({@code estadoEscrito}): si quedo
     * impaga con la gracia vencida la pasa a {@code EN_MORA} en esta misma transaccion y, si es la primera vez para esa
     * cuota, deja el rastro y publica {@code aportes.cuota_en_mora}. Devuelve el estado con el que quedo la cuota.
     */
    public String alMoverElSaldo(
            DSLContext dsl, UUID obligacionId, String estadoEscrito, String disparador, UUID correlationId) {
        LocalDate hoy = reloj.hoy();
        var pasada = obligaciones.pasarAMoraSiVencio(dsl, obligacionId, hoy);
        if (pasada.isEmpty()) {
            return estadoEscrito;
        }
        if (pasada.get().avisa()) {
            registrar(
                    dsl,
                    List.of(pasada.get().cuota()),
                    hoy,
                    disparador,
                    null,
                    "P-16: la cuota quedo vencida e impaga despues de un movimiento (" + disparador + ")",
                    correlationId);
        }
        return "EN_MORA";
    }

    /** Las cuotas que esta apertura paso a {@code EN_MORA}; vacia si no habia ninguna o ya lo estaban. */
    public List<PasadaAMora> alAbrir(DSLContext dsl, CalendarioDelPeriodo.Periodo abierto, UUID correlationId) {
        LocalDate hoy = reloj.hoy();
        List<PasadaAMora> pasadas = obligaciones.pasarAMoraLasVencidas(
                dsl, abierto.grupoId(), abierto.periodoId(), abierto.fechaLimitePago(), hoy);
        registrar(
                dsl,
                pasadas,
                hoy,
                POR_APERTURA,
                abierto.periodoId(),
                "P-16: se abrio el periodo " + abierto.numero() + " con esta cuota vencida e impaga",
                correlationId);
        return pasadas;
    }

    /** R19-01 · las cuotas que el vencimiento de hoy paso a {@code EN_MORA}, de todos los grupos. */
    public List<PasadaAMora> alVencer(DSLContext dsl, UUID correlationId) {
        LocalDate hoy = reloj.hoy();
        List<PasadaAMora> pasadas = obligaciones.pasarAMoraPorVencimiento(dsl, hoy);
        registrar(
                dsl, pasadas, hoy, POR_VENCIMIENTO, null, "P-16: vencio la gracia con la cuota impaga", correlationId);
        return pasadas;
    }

    private void registrar(
            DSLContext dsl,
            List<PasadaAMora> pasadas,
            LocalDate hoy,
            String disparador,
            UUID periodoAbiertoId,
            String motivo,
            UUID correlationId) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        String valorNuevo = periodoAbiertoId == null
                ? "{\"estado\":\"EN_MORA\",\"disparador\":\"%s\"}".formatted(disparador)
                : "{\"estado\":\"EN_MORA\",\"disparador\":\"%s\",\"periodoAbiertoId\":\"%s\"}"
                        .formatted(disparador, periodoAbiertoId);
        for (var c : pasadas) {
            if (!marcas.registrar(dsl, claveDelAviso(c.obligacionId()), MARCA_DEL_AVISO)) {
                continue; // esta cuota ya tuvo su aviso (y su rastro): uno por cuota, no uno por entrada a la mora
            }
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
                    valorNuevo,
                    motivo,
                    ahora);
            Map<String, Object> carga = new LinkedHashMap<>();
            carga.put("obligacionId", c.obligacionId().toString());
            carga.put("grupoId", c.grupoId().toString());
            carga.put("periodoId", c.periodoId().toString());
            carga.put("cupoId", c.cupoId().toString());
            carga.put("participanteId", c.participanteId().toString());
            carga.put("montoPendiente", c.saldoPendiente().monto().toPlainString());
            carga.put("moneda", c.saldoPendiente().moneda().name());
            carga.put("diasMora", (int) ChronoUnit.DAYS.between(c.finDeGracia(), hoy));
            // H2.S1.M9: aditivo (aportes 2.4.0). `garantia` aplica la cobertura y el recargo automaticos con esta
            // fecha.
            carga.put("finDeGracia", c.finDeGracia().toString());
            carga.put("origenDeteccion", ORIGEN);
            carga.put("disparador", disparador);
            if (periodoAbiertoId != null) {
                carga.put("periodoAbiertoId", periodoAbiertoId.toString());
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "aportes.cuota_en_mora", "obligacion_aporte", c.obligacionId(), carga, correlationId));
        }
    }
}
