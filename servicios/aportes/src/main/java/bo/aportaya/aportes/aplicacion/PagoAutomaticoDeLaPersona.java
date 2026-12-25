package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.ActoConfirmado;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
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

    /** Lo que firma identidad por este acto: no hay importe ni clave, porque no cobra nada en el momento. */
    private static final Dinero SIN_IMPORTE = Dinero.cero(Moneda.BOB);

    private static final String ENCENDER = "encender";

    private final Datos datos;
    private final PagoAutomaticoRepositorio repositorio;
    private final PertenenciaDelParticipante pertenencia;
    private final DatosAjenosDelPagoAutomatico ajenos;
    private final TransactionTemplate escritura;
    private final ConfirmacionDePago confirmaciones;

    public PagoAutomaticoDeLaPersona(
            Datos datos,
            PagoAutomaticoRepositorio repositorio,
            PertenenciaDelParticipante pertenencia,
            DatosAjenosDelPagoAutomatico ajenos,
            PlatformTransactionManager transacciones,
            ConfirmacionDePago confirmaciones) {
        this.confirmaciones = confirmaciones;
        this.datos = datos;
        this.repositorio = repositorio;
        this.pertenencia = pertenencia;
        this.ajenos = ajenos;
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

    /**
     * Guarda la preferencia (idempotente) y devuelve lo guardado; vacio, sin escribir, si la participacion es ajena.
     *
     * <p>Encenderlo autoriza cobros futuros: se confirma con el segundo factor. Apagarlo, o encender lo que ya estaba encendido,
     * no pide nada. La confirmacion tiene que ser posterior al ultimo cambio: la que se uso antes de apagarlo no lo vuelve a
     * encender.
     */
    public Optional<Boolean> fijar(
            UUID participanteId,
            boolean activo,
            Optional<ConfirmacionDePago.Presentada> confirmacion,
            ContextoSesion ctx) {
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
            exigirConfirmado(participanteId, confirmacion, ctx);
        }
        escritura.executeWithoutResult(t -> datos.conContexto(ctx, dsl -> {
            repositorio.fijar(dsl, participanteId, activo, ctx.usuarioId());
            return null;
        }));
        return Optional.of(activo);
    }

    private void exigirConfirmado(
            UUID participanteId, Optional<ConfirmacionDePago.Presentada> confirmacion, ContextoSesion ctx) {
        boolean yaEncendido = pertenencia.enLectura(
                () -> datos.conContexto(ctx, dsl -> repositorio.encendidoPor(dsl, participanteId, ctx.usuarioId())));
        if (yaEncendido) {
            return;
        }
        Optional<Instant> confirmado = confirmaciones.exigir(
                ActoConfirmado.PAGO_AUTOMATICO, participanteId, SIN_IMPORTE, ENCENDER, confirmacion, ctx);
        Optional<Instant> ultimoCambio =
                pertenencia.enLectura(() -> datos.conContexto(ctx, dsl -> repositorio.cambiadaEn(dsl, participanteId)));
        if (confirmado.isPresent()
                && ultimoCambio.filter(c -> !confirmado.get().isAfter(c)).isPresent()) {
            throw ConfirmacionDePago.noVale();
        }
    }
}
