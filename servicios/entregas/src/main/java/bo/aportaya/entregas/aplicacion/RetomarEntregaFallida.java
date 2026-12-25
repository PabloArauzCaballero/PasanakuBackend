package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.EntregaDetenida;
import bo.aportaya.entregas.infraestructura.RetomaDeEntregaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 181 · una entrega automatica {@code FALLIDA} se vuelve a intentar entre DOS personas: una lo pide y otra lo
 * confirma. Ninguna ordena el pago: la saga vuelve a {@code INICIADA} y el sistema la recorre con las mismas barreras de
 * dinero y las mismas claves, asi que lo que ya se pago no se paga otra vez.
 */
@Service
public class RetomarEntregaFallida {

    private static final Logger BITACORA = LoggerFactory.getLogger(RetomarEntregaFallida.class);
    private static final CodigoError SOLO_OPERADOR = CodigoError.de(22, 22);
    private static final int MOTIVO_MINIMO = 10;
    /** Lo que entra en {@code comun.bitacora_evento.motivo}: el motivo va entero, sin nada adelante. */
    private static final int MOTIVO_MAXIMO = 300;

    private final Datos datos;
    private final RetomaDeEntregaRepositorio retomas;
    private final Reloj reloj;

    public RetomarEntregaFallida(Datos datos, RetomaDeEntregaRepositorio retomas, Reloj reloj) {
        this.datos = datos;
        this.retomas = retomas;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public List<EntregaDetenida> detenidas(UUID despuesDe, int limite, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, SOLO_OPERADOR);
        return datos.conContexto(ctx, dsl -> retomas.detenidas(dsl, despuesDe, limite));
    }

    @Transactional
    public void pedir(UUID periodoId, String motivo, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, SOLO_OPERADOR);
        String limpio = motivo == null ? "" : motivo.strip();
        if (limpio.length() < MOTIVO_MINIMO || limpio.length() > MOTIVO_MAXIMO) {
            throw new ErrorDeNegocio(
                    CodigoError.de(22, 30), "Contá qué se corrigió, en 10 a 300 letras, para volver a intentarlo.");
        }
        datos.conContexto(ctx, dsl -> {
            var saga = retomas.bloquearFallida(dsl, periodoId).orElseThrow(NoFallida::new);
            if (ctx.usuarioId().equals(saga.pedidaPor())) {
                return null; // repetir el pedido no lo cambia
            }
            if (!retomas.pedir(dsl, periodoId, ctx.usuarioId(), limpio, ahora())) {
                throw new EnConflicto("Otra persona ya pidió volver a intentar esta entrega: falta confirmarlo.");
            }
            anotar(dsl, periodoId, "ACTUALIZACION", limpio, ctx);
            BITACORA.info("entrega automatica del periodo {}: retoma pedida por {}", periodoId, ctx.usuarioId());
            return null;
        });
    }

    @Transactional
    public void confirmar(UUID periodoId, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, SOLO_OPERADOR);
        datos.conContexto(ctx, dsl -> {
            var saga = retomas.bloquearFallida(dsl, periodoId).orElseThrow(NoFallida::new);
            if (saga.pedidaPor() == null) {
                throw new EnConflicto("Nadie pidió volver a intentar esta entrega: primero hay que pedirlo.");
            }
            if (ctx.usuarioId().equals(saga.pedidaPor())) {
                throw new MismaPersona();
            }
            if (!retomas.confirmar(dsl, periodoId, ctx.usuarioId(), ahora())) {
                throw new EnConflicto("La entrega cambió mientras la confirmabas: volvé a mirarla.");
            }
            anotar(
                    dsl,
                    periodoId,
                    "APROBACION",
                    "Confirma volver a intentar la entrega que pidio " + saga.pedidaPor(),
                    ctx);
            BITACORA.info(
                    "entrega automatica del periodo {}: retoma pedida por {} y confirmada por {}",
                    periodoId,
                    saga.pedidaPor(),
                    ctx.usuarioId());
            return null;
        });
    }

    private void anotar(DSLContext dsl, UUID periodoId, String accion, String motivo, ContextoSesion ctx) {
        retomas.bitacora(
                dsl,
                periodoId,
                accion,
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()),
                motivo,
                ahora());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    /** AP-CU22-27 · 404. */
    public static class NoFallida extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public NoFallida() {
            super(CodigoError.de(22, 27), "Esa entrega no está fallida: no hay nada que volver a intentar.");
        }
    }

    /** AP-CU22-28 · 409. */
    public static class EnConflicto extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public EnConflicto(String mensaje) {
            super(CodigoError.de(22, 28), mensaje);
        }
    }

    /** AP-CU22-29 · 403. */
    public static class MismaPersona extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public MismaPersona() {
            super(CodigoError.de(22, 29), "La pediste vos: la tiene que confirmar otra persona.");
        }
    }
}
