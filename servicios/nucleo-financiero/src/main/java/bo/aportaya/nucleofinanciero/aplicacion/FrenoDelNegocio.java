package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.FrenoDeSocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condicion 84 · de un negocio frenado por cumplimiento no sale plata. El libro no se toca: el saldo queda donde esta y no se
 * puede retirar; al liberarlo vuelve a estar disponible.
 *
 * <p>Se entera por aviso y ademas pregunta antes de cada salida. La decision se toma con la billetera bloqueada, la misma fila que
 * escribe el aviso: o el retiro termina antes, o lo ve. Si no se puede saber, no sale.
 *
 * <p>Ningun mensaje ni log dice el motivo (deber de reserva).
 */
@Service
public class FrenoDelNegocio {

    public static final String CONSUMIDOR = "nucleo-financiero.freno-de-socios";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e5");

    public enum Resultado {
        ANOTADO,
        SIN_CAMBIO,
        DUPLICADO
    }

    public record Aviso(UUID eventoId, UUID correlationId, UUID socioId, Freno freno) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final FrenoDeSocioRepositorio sabido;
    private final FrenoDeSocios publicidad;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("nucleo_financiero");

    public FrenoDelNegocio(
            Datos datos,
            PlatformTransactionManager transacciones,
            FrenoDeSocioRepositorio sabido,
            FrenoDeSocios publicidad,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.sabido = sabido;
        this.publicidad = publicidad;
        this.reloj = reloj;
    }

    /**
     * Un aviso, una vez. Si el negocio todavia no tiene billetera no hay nada que frenar: cuando la tenga y quiera retirar, se
     * pregunta.
     */
    public Resultado aplicar(Aviso aviso) {
        var sistema = ContextoSesion.deSistema(
                PROCESO, new Traza(aviso.correlationId().toString()));
        return transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, aviso.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            return sabido.anotar(dsl, aviso.socioId(), aviso.freno(), ahora())
                    ? Resultado.ANOTADO
                    : Resultado.SIN_CAMBIO;
        }));
    }

    /** Fuera de toda transaccion (invariante 6): lo que dice publicidad ahora. Vacio si no se pudo saber. */
    public Optional<Freno> preguntar(UUID socioId) {
        try {
            return publicidad.consultar(socioId);
        } catch (RuntimeException sinRespuesta) {
            return Optional.empty();
        }
    }

    /**
     * Antes de un reverso que puede sacar plata de un negocio: pregunta y anota, fuera de la transaccion que la mueve. Falso si no
     * se pudo saber, y entonces no se mueve.
     */
    public boolean refrescar(UUID socioId, ContextoSesion ctx) {
        var respuesta = preguntar(socioId);
        respuesta.ifPresent(f -> transaccion.executeWithoutResult(t -> datos.conContexto(ctx, dsl -> {
            sabido.anotar(dsl, socioId, f, ahora());
            return null;
        })));
        return respuesta.isPresent();
    }

    /** Dentro de la transaccion que saca la plata, con la billetera ya bloqueada. */
    public void exigirLibre(DSLContext dsl, UUID cuentaId, UUID socioId, Optional<Freno> respuesta) {
        sabido.anotar(dsl, socioId, respuesta.orElseThrow(FrenoDelNegocio::noSeSabe), ahora());
        if (sabido.deLaCuenta(dsl, cuentaId)
                .orElseThrow(FrenoDelNegocio::noSeSabe)
                .frenado()) {
            throw enRevision();
        }
    }

    /**
     * Antes de mandar un retiro ya pedido: el freno pudo llegar despues. No cambia la orden; la que no puede salir espera y sale
     * cuando se libera. El retiro de una persona no pasa por aca.
     */
    public void exigirQuePuedaSalir(UUID ordenId, ContextoSesion ctx) {
        var negocio = transaccion.execute(t -> datos.conContexto(ctx, dsl -> sabido.bloquearDeLaOrden(dsl, ordenId)));
        negocio.ifPresent(n -> {
            var respuesta = preguntar(n.socioId());
            transaccion.executeWithoutResult(t -> datos.conContexto(ctx, dsl -> {
                respuesta.ifPresent(f -> sabido.anotar(dsl, n.socioId(), f, ahora()));
                return null;
            }));
            respuesta.orElseThrow(FrenoDelNegocio::noSeSabe);
        });
    }

    /** Justo antes de cada envio, el primero incluido: el freno pudo llegar despues de poner la orden en camino. La orden sigue en camino. */
    public void exigirQueSigaPudiendo(UUID ordenId, ContextoSesion ctx) {
        exigirQuePuedaSalir(ordenId, ctx);
        transaccion.executeWithoutResult(t -> datos.conContexto(ctx, dsl -> {
            exigirLibre(dsl, ordenId);
            return null;
        }));
    }

    /** Dentro de la transaccion que pone la orden en camino: la ultima palabra, con la billetera bloqueada. */
    public void exigirLibre(DSLContext dsl, UUID ordenId) {
        sabido.bloquearDeLaOrden(dsl, ordenId).ifPresent(n -> {
            if (sabido.deLaCuenta(dsl, n.cuentaId())
                    .orElseThrow(FrenoDelNegocio::noSeSabe)
                    .frenado()) {
                throw enRevision();
            }
        });
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private static ErrorDeNegocio enRevision() {
        return new ErrorDeSocio(
                HttpStatus.CONFLICT, CodigoError.de(149, 6), "Tu cuenta esta en revision. Escribinos y te ayudamos.");
    }

    private static ErrorDeNegocio noSeSabe() {
        return new ErrorDeSocio(
                HttpStatus.SERVICE_UNAVAILABLE,
                CodigoError.de(149, 7),
                "No pudimos procesar el retiro en este momento. No se movio nada: volve a intentar en unos minutos.");
    }
}
