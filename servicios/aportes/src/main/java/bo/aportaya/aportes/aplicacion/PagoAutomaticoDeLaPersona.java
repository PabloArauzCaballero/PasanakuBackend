package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio.Preferencia;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H3.S1.M4 (supuesto a confirmar con Pablo) · la persona enciende o apaga el pago automatico de la cuota de SU participacion.
 *
 * <p>Solo la titular (regla 90.1.3, BOLA): la pertenencia participante -> usuario la afirma {@code grupos} con
 * {@link PertenenciaDelParticipante#participanteEsDemostradamenteDelUsuario}, fuera de cualquier transaccion
 * (invariante 6) y fallando cerrado. Lo ajeno, lo inexistente y lo que {@code grupos} no puede afirmar sale vacio, la web lo
 * contesta 404 sin cuerpo y NO se escribe nada. Encender no cobra nada: el cobro lo hace {@link PagoAutomaticoAlVencer}.
 */
@Service
public class PagoAutomaticoDeLaPersona {

    static final String TIPO = "aportes.pago_automatico_cambiado";

    private final Datos datos;
    private final PagoAutomaticoRepositorio repositorio;
    private final PertenenciaDelParticipante pertenencia;
    private final DatosAjenosDelPagoAutomatico ajenos;
    private final Outbox outbox;
    private final AuditoriaRepositorio auditoria;
    private final Reloj reloj;
    private final TransactionTemplate escritura;

    public PagoAutomaticoDeLaPersona(
            Datos datos,
            PagoAutomaticoRepositorio repositorio,
            PertenenciaDelParticipante pertenencia,
            DatosAjenosDelPagoAutomatico ajenos,
            Outbox outbox,
            AuditoriaRepositorio auditoria,
            Reloj reloj,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.pertenencia = pertenencia;
        this.ajenos = ajenos;
        this.outbox = outbox;
        this.auditoria = auditoria;
        this.reloj = reloj;
        this.escritura = new TransactionTemplate(transacciones);
    }

    /** Si encenderlo sirve de algo. Mientras sea {@code false}, la app no lo ofrece. */
    public boolean disponible() {
        return ajenos.conectado();
    }

    /** La preferencia de la participacion propia (apagada si nunca la toco); vacio si no es de la persona de la sesion. */
    public Optional<Boolean> ver(UUID participanteId, ContextoSesion ctx) {
        if (!pertenencia.participanteEsDemostradamenteDelUsuario(participanteId, ctx)) {
            return Optional.empty();
        }
        return Optional.of(pertenencia.enLectura(
                () -> datos.conContexto(ctx, dsl -> repositorio.encendidoPor(dsl, participanteId, ctx.usuarioId()))));
    }

    /** Guarda la preferencia (idempotente) y devuelve lo guardado; vacio, sin escribir, si la participacion es ajena. */
    public Optional<Boolean> fijar(UUID participanteId, boolean activo, ContextoSesion ctx) {
        if (!pertenencia.participanteEsDemostradamenteDelUsuario(participanteId, ctx)) {
            return Optional.empty();
        }
        // Despues de la pertenencia: lo ajeno sigue saliendo igual que lo inexistente. Apagar siempre se puede.
        if (activo && !disponible()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(21, 16),
                    "El pago automatico todavia no esta disponible. Tu cuota no se cobra sola: pagala antes de su fecha.");
        }
        if (activo) {
            exigirQueHayaFirmado(participanteId, ctx);
        }
        escritura.executeWithoutResult(t -> datos.conContexto(ctx, dsl -> {
            var previa = repositorio.tomarOCrear(dsl, participanteId);
            if (repositorio.fijar(dsl, participanteId, activo, ctx.usuarioId())) {
                var nueva = new Preferencia(activo, activo ? ctx.usuarioId() : null);
                if (!nueva.equals(previa)) {
                    anotar(dsl, participanteId, previa, nueva, ctx);
                }
                // Si estaba encendido por OTRA persona, para esta ya figuraba apagado.
                boolean antes = previa.activo() && ctx.usuarioId().equals(previa.encendidoPor());
                if (antes != activo) {
                    avisar(dsl, participanteId, activo, ctx);
                }
            }
            return null;
        }));
        return Optional.of(activo);
    }

    /**
     * Encender es autorizar un debito: solo quien ya firmo. {@code grupos} contesta a quien se le puede cobrar sola una
     * cuota de esa participacion, y a quien no firmo no. Fuera de cualquier transaccion; si no contesta, no se enciende.
     */
    private void exigirQueHayaFirmado(UUID participanteId, ContextoSesion ctx) {
        var titular = pertenencia
                .unPeriodoDe(participanteId, ctx)
                .flatMap(periodo -> ajenos.titular(participanteId, periodo))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(21, 7), "No pudimos verificar ese dato: intentalo de nuevo."));
        if (!ctx.usuarioId().equals(titular.usuarioId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(21, 16),
                    "Para encender el pago automatico primero tenes que firmar el reglamento del grupo.");
        }
    }

    /** Quien, cuando y que, en la misma transaccion: si hay que explicar un cobro, esta es la prueba de que lo pidio. */
    private void anotar(
            DSLContext dsl, UUID participanteId, Preferencia previa, Preferencia nueva, ContextoSesion ctx) {
        auditoria.registrar(
                dsl,
                "preferencia_pago_automatico",
                participanteId,
                "CAMBIO_ESTADO",
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()),
                json(previa),
                json(nueva),
                nueva.activo() ? "La persona encendio el pago automatico" : "La persona apago el pago automatico",
                reloj.ahora().atOffset(ZoneOffset.UTC));
    }

    private static String json(Preferencia p) {
        return p.encendidoPor() == null
                ? "{\"activo\":%s}".formatted(p.activo())
                : "{\"activo\":%s,\"encendidoPor\":\"%s\"}".formatted(p.activo(), p.encendidoPor());
    }

    /** En la misma transaccion (outbox): si no se guardo, no se avisa. Lo lee {@code notificaciones}. */
    private void avisar(DSLContext dsl, UUID participanteId, boolean activo, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        TIPO,
                        "preferencia_pago_automatico",
                        participanteId,
                        Map.of(
                                "participanteId", participanteId.toString(),
                                "usuarioId", ctx.usuarioId().toString(),
                                "activo", activo),
                        UUID.fromString(ctx.traza().id())));
    }
}
