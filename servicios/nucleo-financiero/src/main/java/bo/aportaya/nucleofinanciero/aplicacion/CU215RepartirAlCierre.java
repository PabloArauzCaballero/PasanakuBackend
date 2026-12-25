package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Tipo;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionDeAporteRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RepartoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-215 · {@code grupos.reparto_del_cierre}: el grupo termino. Anota que le falta a cada uno y lo paga en la misma
 * transaccion ({@link PagarReparto}).
 *
 * <ul>
 *   <li><b>Las cifras salen del libro</b> (regla 91.1.5): cuanto salio por cada entrega, cuanto aporto quien se fue. Del aviso
 *       se toma la bolsa completa, que es el contrato del grupo, y un tope para la devolucion.
 *   <li><b>Sin adivinar</b>: si falta el asiento de una entrega se rechaza SIN marcar. Contarla como cero pagaria otra bolsa.
 *   <li><b>Una sola vez</b>: la marca {@code evento_consumido}, y un solo pago por entrega y por retiro aunque el aviso sea otro.
 * </ul>
 */
@Service
public class CU215RepartirAlCierre {

    public static final String CONSUMIDOR = "nucleo-financiero.reparto-del-cierre";

    /** Las devoluciones van despues de todas las bolsas. */
    private static final int DESPUES_DE_LAS_BOLSAS = 100_000;

    public record TurnoCobrado(int numero, UUID entregaId, UUID participanteId, UUID usuarioId) {}

    public record Retirado(UUID solicitudId, UUID participanteId, UUID usuarioId, Dinero maximo) {}

    public record GrupoTerminado(
            UUID eventoId,
            UUID correlationId,
            UUID grupoId,
            Dinero bolsa,
            List<TurnoCobrado> turnos,
            List<Retirado> retirados) {}

    /** {@code nuevo} falso: el aviso ya se habia procesado. */
    public record Salida(boolean nuevo, int anotados, int pagados) {}

    private final Datos datos;
    private final RepartoRepositorio repartos;
    private final PagarReparto pagos;
    private final DevolucionDeAporteRepositorio devoluciones = new DevolucionDeAporteRepositorio();
    private final Outbox outbox = new Outbox("nucleo_financiero");
    private final Consumidos consumidos = new Consumidos("nucleo_financiero");

    public CU215RepartirAlCierre(Datos datos, RepartoRepositorio repartos, PagarReparto pagos) {
        this.datos = datos;
        this.repartos = repartos;
        this.pagos = pagos;
    }

    @Transactional
    public Salida procesar(GrupoTerminado g) {
        var ctx = ContextoSesion.deSistema(
                PagarReparto.PROCESO, new Traza(g.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, g.eventoId(), CONSUMIDOR)) {
                return new Salida(false, 0, 0);
            }
            // Antes de mirar el libro: un reembolso que llega a la vez espera, y ve lo que aca se decida.
            pagos.tomarBilleteras(
                    dsl,
                    g.grupoId(),
                    g.bolsa().moneda(),
                    java.util.stream.Stream.concat(
                                    g.turnos().stream().map(TurnoCobrado::usuarioId),
                                    g.retirados().stream().map(Retirado::usuarioId))
                            .toList());
            int anotados = 0;
            for (TurnoCobrado t : g.turnos()) {
                Dinero salio = Dinero.de(
                        repartos.entregado(dsl, t.entregaId())
                                .orElseThrow(() -> new ErrorDeNegocio(
                                        CodigoError.de(24, 6),
                                        "La entrega de un turno todavia no esta en el libro: no se reparte nada.",
                                        Map.of("entregaId", t.entregaId().toString()))),
                        g.bolsa().moneda());
                Dinero falta = g.bolsa().menos(salio);
                if (falta.esCero() || falta.esNegativo()) {
                    continue;
                }
                anotados += anotar(
                        dsl,
                        g,
                        Tipo.COMPLETA_BOLSA,
                        t.entregaId(),
                        t.participanteId(),
                        t.usuarioId(),
                        t.numero(),
                        falta);
            }
            int orden = DESPUES_DE_LAS_BOLSAS;
            for (Retirado r : g.retirados()) {
                orden++;
                anotados += devolver(dsl, g, r, orden, ctx);
            }
            return new Salida(true, anotados, pagos.pagar(dsl, g.grupoId(), ctx));
        });
    }

    /**
     * Lo que aporto quien se fue, aporte por aporte, y con eso cada aporte queda cerrado: despues no admite un reembolso ni un
     * reverso (R-BIL-51). Se cierran todos, tambien los que quedaron en cero o por encima del tope.
     */
    private int devolver(DSLContext dsl, GrupoTerminado g, Retirado r, int orden, ContextoSesion ctx) {
        var moneda = g.bolsa().moneda();
        // Otro aviso del mismo cierre no cierra un aporte que llego despues: quedaria cerrado sin que nadie se lo
        // pague.
        if (devoluciones.yaSeCerroEl(dsl, r.solicitudId())) {
            return 0;
        }
        var aportes = devoluciones.abiertosDe(dsl, g.grupoId(), r.usuarioId(), moneda);
        Dinero queda = r.maximo();
        Dinero suyo = Dinero.cero(moneda);
        for (var aporte : aportes) {
            Dinero parte = aporte.queda().esMayorQue(queda) ? queda : aporte.queda();
            parte = parte.esNegativo() ? Dinero.cero(moneda) : parte;
            queda = queda.menos(parte);
            suyo = suyo.mas(parte);
            devoluciones.cerrar(dsl, aporte.aporteId(), parte, r.solicitudId());
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "nucleo_financiero.aporte_cerrado",
                            "transaccion_billetera",
                            aporte.aporteId(),
                            Map.of(
                                    "pagoId", aporte.pagoId().toString(),
                                    "grupoId", g.grupoId().toString()),
                            UUID.fromString(ctx.traza().id())));
        }
        return suyo.esCero()
                ? 0
                : anotar(dsl, g, Tipo.DEVOLUCION, r.solicitudId(), r.participanteId(), r.usuarioId(), orden, suyo);
    }

    private int anotar(
            DSLContext dsl,
            GrupoTerminado g,
            Tipo tipo,
            UUID referenciaId,
            UUID participanteId,
            UUID usuarioId,
            int orden,
            Dinero monto) {
        return repartos.anotar(dsl, g.grupoId(), tipo, referenciaId, participanteId, usuarioId, orden, monto) ? 1 : 0;
    }
}
