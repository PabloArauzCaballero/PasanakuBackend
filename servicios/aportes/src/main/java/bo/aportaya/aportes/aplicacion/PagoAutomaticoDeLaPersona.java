package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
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
    private final TransactionTemplate escritura;

    public PagoAutomaticoDeLaPersona(
            Datos datos,
            PagoAutomaticoRepositorio repositorio,
            PertenenciaDelParticipante pertenencia,
            DatosAjenosDelPagoAutomatico ajenos,
            Outbox outbox,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.pertenencia = pertenencia;
        this.ajenos = ajenos;
        this.outbox = outbox;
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
        escritura.executeWithoutResult(t -> datos.conContexto(ctx, dsl -> {
            // Con la fila tomada: si estaba encendido por OTRA persona, para esta ya figuraba apagado.
            boolean antes = repositorio.tomarSiSigueEncendidaPor(dsl, participanteId, ctx.usuarioId());
            if (repositorio.fijar(dsl, participanteId, activo, ctx.usuarioId()) && antes != activo) {
                avisar(dsl, participanteId, activo, ctx);
            }
            return null;
        }));
        return Optional.of(activo);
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
