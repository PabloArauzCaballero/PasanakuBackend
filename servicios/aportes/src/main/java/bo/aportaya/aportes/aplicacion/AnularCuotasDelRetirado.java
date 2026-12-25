package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CuotasDelRetiradoRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-65 · {@code grupos.participante_retirado}: quien se retira deja de deber las cuotas que vencian desde ese dia. Las que
 * vencieron antes se siguen debiendo. Antes nadie escuchaba el aviso, y esas cuotas pasaban a mora con la persona afuera.
 *
 * <ul>
 *   <li><b>Una sola vez</b>: la marca {@code evento_consumido} y el cambio van en la misma transaccion.
 *   <li><b>El periodo puede completarse</b>: si solo faltaba esa cuota, sale {@code aportes.periodo_recaudado} como si la
 *       ultima se hubiera pagado. Sin eso, el turno esperaba una plata que nadie iba a poner.
 *   <li><b>Desordenado</b>: queda anotado que la persona se retiro; si la apertura de un periodo se procesa despues, la cuota
 *       que nace a su nombre se anula en el momento ({@link #alAbrir}).
 *   <li><b>Con un pago esperando el debito no se toca</b>: anularla ahora dejaria esa plata sin cuota. Queda anotada y la
 *       retoma {@link #retomar} cuando el pago se confirma (sigue pagada) o se rechaza (se anula).
 * </ul>
 */
@Service
public class AnularCuotasDelRetirado {

    public static final String CONSUMIDOR = "aportes.participante-retirado";

    /** Marca por participante, no por aviso: con ella se reconoce a quien ya se fue. */
    static final String MARCA_DE_RETIRO = "aportes.participante-retirado.baja";

    /** Marca por cuota: habia que anularla y tenia un pago en proceso. */
    static final String MARCA_POR_ANULAR = "aportes.participante-retirado.por-anular";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e9");
    private static final String MOTIVO = "CU-65: su titular se retiro del grupo antes del vencimiento";

    public record ParticipanteRetirado(UUID eventoId, UUID correlationId, UUID participanteId, Instant retiradoEn) {}

    /** {@code nuevo} falso: el aviso ya se habia procesado. */
    public record Salida(boolean nuevo, int anuladas) {}

    private final Datos datos;
    private final CuotasDelRetiradoRepositorio cuotas;
    private final ObligacionRepositorio obligaciones;
    private final AuditoriaRepositorio auditoria;
    private final Consumidos consumidos;
    private final Reloj reloj;
    private final AvisoDePeriodoRecaudado recaudado;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public AnularCuotasDelRetirado(
            Datos datos,
            CuotasDelRetiradoRepositorio cuotas,
            ObligacionRepositorio obligaciones,
            RecaudoRepositorio recaudos,
            AuditoriaRepositorio auditoria,
            Outbox outbox,
            Consumidos consumidos,
            Reloj reloj) {
        this.datos = datos;
        this.cuotas = cuotas;
        this.obligaciones = obligaciones;
        this.auditoria = auditoria;
        this.consumidos = consumidos;
        this.reloj = reloj;
        this.recaudado = new AvisoDePeriodoRecaudado(recaudos, outbox);
    }

    @Transactional
    public Salida procesar(ParticipanteRetirado e) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return new Salida(false, 0);
            }
            consumidos.registrar(dsl, e.participanteId(), MARCA_DE_RETIRO);
            var dia = e.retiradoEn().atZone(Reloj.ZONA).toLocalDate();
            return new Salida(true, anular(dsl, cuotas.desde(dsl, e.participanteId(), dia), e.correlationId()));
        });
    }

    /** Dentro de la transaccion de la apertura: anula lo que acaba de nacer a nombre de quien ya se habia ido. */
    int alAbrir(DSLContext dsl, UUID periodoId, Collection<UUID> participantes, UUID correlationId) {
        return anular(dsl, cuotas.nacidasTarde(dsl, periodoId, participantes, MARCA_DE_RETIRO), correlationId);
    }

    /** Las que esperaban un pago que ya se resolvio. Repetirlo no cambia nada. */
    @Transactional
    public int retomar(int limite, Traza traza) {
        return datos.conContexto(
                ContextoSesion.deSistema(PROCESO, traza),
                dsl -> anular(
                        dsl, cuotas.porAnular(dsl, MARCA_POR_ANULAR, limite), UUID.fromString(traza.id())));
    }

    private int anular(DSLContext dsl, List<UUID> ids, UUID correlationId) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        int anuladas = 0;
        for (UUID id : ids) {
            // El mismo orden de candados que un pago (CU-21): primero la cuota, despues el periodo.
            var cuota = obligaciones.bloquear(dsl, id).orElseThrow();
            if (enProceso.hayEn(dsl, id)) {
                consumidos.registrar(dsl, id, MARCA_POR_ANULAR);
                continue;
            }
            boolean estabaCompleto = recaudado.antes(dsl, cuota);
            if (!cuotas.anular(dsl, id)) {
                continue; // se pago entre la lectura y el candado
            }
            // Rastro de un cambio automatico sobre una deuda (regla 90.2.7): sin persona y sin importes.
            auditoria.registrar(
                    dsl,
                    "obligacion_aporte",
                    id,
                    "CAMBIO_ESTADO",
                    null,
                    "SISTEMA",
                    correlationId,
                    "{\"estado\":\"%s\"}".formatted(cuota.estado()),
                    "{\"estado\":\"%s\"}"
                            .formatted(obligaciones.ver(dsl, id).orElseThrow().estado()),
                    MOTIVO,
                    ahora);
            recaudado.siSeCompleto(dsl, estabaCompleto, cuota, correlationId, ahora);
            anuladas++;
        }
        return anuladas;
    }
}
