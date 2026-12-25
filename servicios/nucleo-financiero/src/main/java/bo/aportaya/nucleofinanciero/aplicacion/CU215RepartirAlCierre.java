package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Tipo;
import bo.aportaya.nucleofinanciero.infraestructura.RepartoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
                UUID delGrupo =
                        pagos.billeteraDelGrupo(dsl, g.grupoId(), g.bolsa().moneda());
                Dinero aportado = Dinero.de(
                        repartos.aportado(dsl, g.grupoId(), r.usuarioId(), delGrupo),
                        g.bolsa().moneda());
                Dinero suyo = aportado.esMayorQue(r.maximo()) ? r.maximo() : aportado;
                orden++;
                if (suyo.esCero() || suyo.esNegativo()) {
                    continue;
                }
                anotados += anotar(
                        dsl, g, Tipo.DEVOLUCION, r.solicitudId(), r.participanteId(), r.usuarioId(), orden, suyo);
            }
            return new Salida(true, anotados, pagos.pagar(dsl, g.grupoId(), ctx));
        });
    }

    private int anotar(
            org.jooq.DSLContext dsl,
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
