package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Tipo;
import bo.aportaya.nucleofinanciero.infraestructura.CierreDeGrupoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio.AporteVigente;
import bo.aportaya.nucleofinanciero.infraestructura.RepartoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-215 · {@code grupos.reparto_del_cierre}: el grupo termino. Guarda el aviso, anota que le falta a cada uno y lo paga
 * ({@link PagarReparto}). {@link #revisar} vuelve sobre lo mismo hasta que el grupo queda en cero.
 *
 * <p><b>La invariante</b>: lo que entro a la billetera del grupo es lo que se entrego, mas lo que se devolvio, mas lo que espera
 * pago, mas lo que queda sin dueño, que se ve. Nadie recibe mas de lo que puso, salvo quien cobro su turno.
 *
 * <ul>
 *   <li><b>Las cifras salen del libro</b> (regla 91.1.5): cuanto salio por cada entrega, cuanto aporto quien se fue.
 *   <li><b>Sin adivinar</b>: si falta el asiento de una entrega no se reparte nada y el cierre espera, a la vista. Contarla como
 *       cero pagaria otra bolsa.
 *   <li><b>Una entrega devuelta</b>: su plata se guarda para pagarla otra vez, salvo que {@code grupos} diga que ya no se hace.
 *   <li><b>Lo que llega tarde</b>: una cuota que se debita despues del cierre tambien vuelve a quien se fue.
 *   <li><b>Una sola vez</b>: la marca {@code evento_consumido}, un cierre por grupo, un pago por entrega y por devolucion, y cada
 *       aporte cerrado una vez (R-BIL-50 a 52).
 * </ul>
 */
@Service
public class CU215RepartirAlCierre {

    public static final String CONSUMIDOR = "nucleo-financiero.reparto-del-cierre";
    private static final Logger BITACORA = LoggerFactory.getLogger(CU215RepartirAlCierre.class);

    /** Las devoluciones van despues de todas las bolsas, y las tardias al final. */
    private static final int DESPUES_DE_LAS_BOLSAS = 100_000;

    private static final int TARDIAS = 200_000;

    public record TurnoCobrado(int numero, UUID entregaId, UUID participanteId, UUID usuarioId) {}

    /**
     * {@code deuda}: lo que debia al irse. Si {@code grupos} no la sabe (retiros de antes) rige {@code maximo}, lo que calculo
     * entonces, y lo que sobre queda a la vista de Tesoreria.
     */
    public record Retirado(
            UUID solicitudId, UUID participanteId, UUID usuarioId, Dinero maximo, Optional<Dinero> deuda) {}

    /** {@code sinNuevaEntrega}: las que el banco devolvio y, segun {@code grupos}, no se hacen de nuevo: su plata se reparte. */
    public record GrupoTerminado(
            UUID eventoId,
            UUID correlationId,
            UUID grupoId,
            Dinero bolsa,
            List<TurnoCobrado> turnos,
            List<Retirado> retirados,
            List<UUID> sinNuevaEntrega) {}

    /** {@code nuevo} falso: el aviso ya se habia procesado. */
    public record Salida(boolean nuevo, int anotados, int pagados) {}

    private final Datos datos;
    private final RepartoRepositorio repartos;
    private final PagarReparto pagos;
    private final CierreDeGrupoRepositorio cierres = new CierreDeGrupoRepositorio();
    private final DevolucionRepositorio devoluciones = new DevolucionRepositorio();
    private final Outbox outbox = new Outbox("nucleo_financiero");
    private final Consumidos consumidos = new Consumidos("nucleo_financiero");

    public CU215RepartirAlCierre(Datos datos, RepartoRepositorio repartos, PagarReparto pagos) {
        this.datos = datos;
        this.repartos = repartos;
        this.pagos = pagos;
    }

    @Transactional
    public Salida procesar(GrupoTerminado g) {
        var ctx = sistema(new Traza(g.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, g.eventoId(), CONSUMIDOR)) {
                return new Salida(false, 0, 0);
            }
            if (!cierres.recibir(dsl, g.grupoId(), g.bolsa().moneda(), AvisoDeCierre.escribir(g))) {
                var anterior = AvisoDeCierre.leer(
                        cierres.tomar(dsl, g.grupoId()).orElseThrow().aviso());
                var junto = AvisoDeCierre.juntar(anterior, g);
                if (junto != anterior) {
                    cierres.corregir(dsl, g.grupoId(), AvisoDeCierre.escribir(junto));
                }
            }
            return repartir(dsl, g.grupoId(), ctx);
        });
    }

    /** Otra vuelta sobre un grupo que ya aviso: lo que esperaba, y lo que se movio desde la ultima vez. */
    @Transactional
    public Salida revisar(UUID grupoId, Traza traza) {
        var ctx = sistema(traza);
        return datos.conContexto(ctx, dsl -> repartir(dsl, grupoId, ctx));
    }

    @Transactional(readOnly = true)
    public List<UUID> porMirar(UUID despuesDe, int limite, Traza traza) {
        return datos.conContexto(sistema(traza), dsl -> cierres.porMirar(dsl, despuesDe, limite));
    }

    private Salida repartir(DSLContext dsl, UUID grupoId, ContextoSesion ctx) {
        var cierre = cierres.tomar(dsl, grupoId).orElseThrow();
        GrupoTerminado g = AvisoDeCierre.leer(cierre.aviso());
        // Antes de mirar el libro: un reembolso que llega a la vez espera, y ve lo que aca se decida.
        pagos.tomarBilleteras(
                dsl,
                grupoId,
                g.bolsa().moneda(),
                Stream.concat(
                                g.turnos().stream().map(TurnoCobrado::usuarioId),
                                g.retirados().stream().map(Retirado::usuarioId))
                        .toList());
        int anotados = 0;
        if (CierreDeGrupoRepositorio.ESPERA.equals(cierre.estado())) {
            var faltantes = bolsasPorCompletar(dsl, g);
            if (faltantes.isEmpty() || !repartos.volvieron(dsl, g.sinNuevaEntrega())) {
                cierres.revisado(
                        dsl,
                        grupoId,
                        CierreDeGrupoRepositorio.ESPERA,
                        Dinero.cero(g.bolsa().moneda()));
                return new Salida(true, 0, 0);
            }
            for (var f : faltantes.get().entrySet()) {
                anotados += anotarBolsa(dsl, g, f.getKey(), f.getValue());
            }
            int orden = DESPUES_DE_LAS_BOLSAS;
            repartos.anularBolsasDe(dsl, g.sinNuevaEntrega());
            for (Retirado r : g.retirados()) {
                orden++;
                anotados += devoluciones.yaLiquidado(dsl, r.solicitudId())
                        ? devolverLoTardio(dsl, g, r, ctx)
                        : devolver(dsl, g, r, orden, ctx);
            }
        } else {
            for (Retirado r : g.retirados()) {
                anotados += devolverLoTardio(dsl, g, r, ctx);
            }
        }
        int pagados = pagos.pagar(dsl, grupoId, g.sinNuevaEntrega(), ctx);
        cierres.revisado(
                dsl,
                grupoId,
                CierreDeGrupoRepositorio.REPARTIDO,
                pagos.sinDueno(dsl, grupoId, g.sinNuevaEntrega(), g.bolsa().moneda()));
        return new Salida(true, anotados, pagados);
    }

    /** Lo que le falta a cada bolsa. Vacio si alguna entrega todavia no esta en el libro. */
    private Optional<Map<TurnoCobrado, Dinero>> bolsasPorCompletar(DSLContext dsl, GrupoTerminado g) {
        var faltan = new java.util.LinkedHashMap<TurnoCobrado, Dinero>();
        for (TurnoCobrado t : g.turnos()) {
            var salio = repartos.entregado(dsl, t.entregaId());
            if (salio.isEmpty()) {
                return Optional.empty();
            }
            Dinero falta = g.bolsa().menos(Dinero.de(salio.get(), g.bolsa().moneda()));
            if (!falta.esCero() && !falta.esNegativo()) {
                faltan.put(t, falta);
            }
        }
        return Optional.of(faltan);
    }

    private int anotarBolsa(DSLContext dsl, GrupoTerminado g, TurnoCobrado t, Dinero falta) {
        return repartos.anotar(
                        dsl,
                        g.grupoId(),
                        Tipo.COMPLETA_BOLSA,
                        t.entregaId(),
                        t.participanteId(),
                        t.usuarioId(),
                        t.numero(),
                        falta)
                ? 1
                : 0;
    }

    /**
     * Lo que aporto quien se fue, aporte por aporte, y con eso cada aporte queda cerrado: despues no admite un reembolso ni un
     * reverso (R-BIL-51). Se cierran todos, tambien los que quedaron en cero o cubrieron su deuda.
     */
    private int devolver(DSLContext dsl, GrupoTerminado g, Retirado r, int orden, ContextoSesion ctx) {
        var aportes = abiertos(dsl, g, r);
        Dinero cero = Dinero.cero(g.bolsa().moneda());
        Dinero total = aportes.stream().map(AporteVigente::queda).reduce(cero, Dinero::mas);
        Dinero recibido = Dinero.de(
                repartos.bolsasPagadas(dsl, r.participanteId(), g.sinNuevaEntrega()),
                g.bolsa().moneda());
        Dinero tope = r.deuda().map(total::menos).orElse(r.maximo()).menos(recibido);
        Dinero suyo = cero;
        for (var aporte : aportes) {
            Dinero queda = tope.menos(suyo);
            Dinero parte = aporte.queda().esMayorQue(queda) ? queda : aporte.queda();
            parte = parte.esNegativo() ? cero : parte;
            suyo = suyo.mas(parte);
            cerrar(dsl, g, r, aporte, parte, ctx);
        }
        return suyo.esCero() ? 0 : anotarDevolucion(dsl, g, r, r.solicitudId(), orden, suyo);
    }

    /** Una cuota que quien se fue habia mandado a pagar y se debito con el grupo ya repartido: vuelve entera. */
    private int devolverLoTardio(DSLContext dsl, GrupoTerminado g, Retirado r, ContextoSesion ctx) {
        int anotados = 0;
        for (var aporte : abiertos(dsl, g, r)) {
            cerrar(dsl, g, r, aporte, aporte.queda(), ctx);
            if (!aporte.queda().esCero()) {
                anotados += anotarDevolucion(dsl, g, r, aporte.aporteId(), TARDIAS, aporte.queda());
            }
        }
        return anotados;
    }

    /** Los aportes de ESA participacion: quien se fue y volvio al grupo tiene otra, y con ella pudo cobrar. */
    private List<AporteVigente> abiertos(DSLContext dsl, GrupoTerminado g, Retirado r) {
        long participaciones = Stream.concat(
                        g.turnos().stream()
                                .filter(t -> t.usuarioId().equals(r.usuarioId()))
                                .map(TurnoCobrado::participanteId),
                        g.retirados().stream()
                                .filter(o -> o.usuarioId().equals(r.usuarioId()))
                                .map(Retirado::participanteId))
                .distinct()
                .count();
        return devoluciones.abiertosDe(
                dsl,
                g.grupoId(),
                r.usuarioId(),
                r.participanteId(),
                participaciones == 1,
                g.bolsa().moneda());
    }

    private int anotarDevolucion(
            DSLContext dsl, GrupoTerminado g, Retirado r, UUID referencia, int orden, Dinero monto) {
        return repartos.anotar(
                        dsl, g.grupoId(), Tipo.DEVOLUCION, referencia, r.participanteId(), r.usuarioId(), orden, monto)
                ? 1
                : 0;
    }

    private void cerrar(
            DSLContext dsl, GrupoTerminado g, Retirado r, AporteVigente aporte, Dinero parte, ContextoSesion ctx) {
        if (aporte.conRestitucion()) {
            // El cierre no espera por esto: ese aporte se le debe por CU-245, no sale de la billetera del grupo.
            BITACORA.warn(
                    "CU-215 · aporte con restitucion (CU-245), no se devuelve en el cierre: grupo={} aporte={}",
                    g.grupoId(),
                    aporte.aporteId());
        }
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

    private static ContextoSesion sistema(Traza traza) {
        return ContextoSesion.deSistema(PagarReparto.PROCESO, traza);
    }
}
