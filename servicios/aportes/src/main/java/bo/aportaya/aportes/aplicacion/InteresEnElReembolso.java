package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * R-BIL-57 · quien pago una cuota, o es su titular, no aprueba su reembolso ni rechaza el que pidio otra persona. Es la misma
 * regla de los reversos (R-BIL-46) y las comisiones (R-TAR-24). Pedir el propio y retirarlo sigue permitido.
 */
@Component
public class InteresEnElReembolso {

    private final Datos datos;
    private final TransactionTemplate lectura;
    private final PagoRepositorio pagos;
    private final ObligacionRepositorio obligaciones;
    private final TitularDeLaCuota titular;

    public InteresEnElReembolso(
            Datos datos,
            PlatformTransactionManager transacciones,
            PagoRepositorio pagos,
            ObligacionRepositorio obligaciones,
            TitularDeLaCuota titular) {
        this.datos = datos;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.pagos = pagos;
        this.obligaciones = obligaciones;
        this.titular = titular;
    }

    /**
     * De quien es la cuota, preguntado fuera de la transaccion que decide: lo sabe {@code grupos}, y hace falta porque el pago
     * automatico no guarda quien pago. Si no contesta, no se decide. Vacio solo cuando no hay nada que decidir: no existe, lo pidio
     * quien mira o ya lo ejecuto quien mira (su reintento no depende de {@code grupos}).
     */
    Optional<UUID> titularDeLaCuota(UUID reembolsoId, ContextoSesion ctx) {
        Optional<UUID> participante =
                lectura.execute(t -> datos.conContexto(ctx, dsl -> pagos.verReembolso(dsl, reembolsoId)
                        .filter(r -> !r.solicitadoPor().equals(ctx.usuarioId()))
                        .filter(r -> !CierreDeAportesRepositorio.sigueAprobadoPor(dsl, reembolsoId, ctx.usuarioId()))
                        .flatMap(r -> pagos.ver(dsl, r.pagoId()))
                        .flatMap(p -> obligaciones.ver(dsl, p.obligacionId()))
                        .map(ObligacionRepositorio.Obligacion::participanteId)));
        return participante.map(p -> titular.usuarioDe(p)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(21, 7), "No pudimos verificar de quien es esa cuota: intentalo de nuevo.")));
    }

    /** Dentro de la transaccion que decide: ni el titular ni quien hizo el pago, que pueden ser dos personas (AP-CU19-09). */
    void exigirQueNoTengaParte(DSLContext dsl, UUID pagoId, Optional<UUID> titularDeLaCuota, UUID quien) {
        if (titularDeLaCuota.filter(quien::equals).isPresent()
                || pagos.quienPago(dsl, pagoId).filter(quien::equals).isPresent()) {
            throw tieneParte();
        }
    }

    private static ErrorDeNegocio tieneParte() {
        return new ErrorDeNegocio(
                CodigoError.de(19, 9), "Esa cuota es tuya o la pagaste vos: el reembolso lo decide otra persona.");
    }
}
