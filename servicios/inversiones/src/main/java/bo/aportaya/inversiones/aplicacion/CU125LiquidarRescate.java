package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.dominio.Condiciones;
import bo.aportaya.inversiones.dominio.Descomposicion;
import bo.aportaya.inversiones.dominio.TipoProducto;
import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion;
import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion.AliadoNoDisponible;
import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion.AliadoRechazo;
import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion.OperacionDelAliado;
import bo.aportaya.inversiones.infraestructura.CatalogoRepositorio;
import bo.aportaya.inversiones.infraestructura.ComprobanteRepositorio;
import bo.aportaya.inversiones.infraestructura.InstruccionRepositorio;
import bo.aportaya.inversiones.infraestructura.PosicionRepositorio;
import bo.aportaya.inversiones.infraestructura.PosicionRepositorio.Posicion;
import bo.aportaya.inversiones.infraestructura.RescateRepositorio;
import bo.aportaya.inversiones.infraestructura.RescateRepositorio.Rescate;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-125 · Liquidar un rescate: del «el aliado dijo que si» al dinero acreditado.
 *
 * <p>Nada de lo que informa el aliado se acepta por venir firmado: el interes de un DPF y
 * su retencion se RECALCULAN con la formula propia y se concilian ({@code conciliacion_interes});
 * el importe de un rescate de cuotas se compara contra cuotas x valor. Si no coinciden, el
 * rescate NO se acredita y queda a la vista como discrepancia.
 *
 * <p>La liquidacion y la intencion de acreditar se guardan en UNA transaccion; recien
 * despues se le pide al libro el credito, con clave determinista (repetirlo no acredita dos
 * veces). Si el libro no responde, el rescate queda POR_ACREDITAR: liquidado, descontado de
 * la posicion y visible, pero todavia no disponible.
 *
 * <p>Redondeo: montos a centavos half-even. El costo base de un rescate parcial se prorratea
 * y el residuo de redondeo cae en el ultimo rescate (nunca se pierde).
 */
@Service
public class CU125LiquidarRescate {

    private enum Resultado {
        LIQUIDADO,
        DISCREPANCIA,
        YA_RESUELTO
    }

    private static final List<String> EN_CURSO = List.of("SOLICITADO", "PENDIENTE", "INCIERTO");

    private final Datos datos;
    private final Transaccionar tx;
    private final RescateRepositorio rescates;
    private final PosicionRepositorio posiciones;
    private final CatalogoRepositorio catalogo;
    private final ComprobanteRepositorio comprobantes;
    private final InstruccionRepositorio instrucciones;
    private final AplicadorDeInstrucciones aplicador;
    private final AliadoDeInversion aliado;
    private final CalculoDeLiquidacion calculo;
    private final CU126DistribuirIntereses distribucion;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU125LiquidarRescate(
            Datos datos,
            Transaccionar tx,
            RescateRepositorio rescates,
            PosicionRepositorio posiciones,
            CatalogoRepositorio catalogo,
            ComprobanteRepositorio comprobantes,
            InstruccionRepositorio instrucciones,
            AplicadorDeInstrucciones aplicador,
            AliadoDeInversion aliado,
            CalculoDeLiquidacion calculo,
            CU126DistribuirIntereses distribucion,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.tx = tx;
        this.rescates = rescates;
        this.posiciones = posiciones;
        this.catalogo = catalogo;
        this.comprobantes = comprobantes;
        this.instrucciones = instrucciones;
        this.aplicador = aplicador;
        this.aliado = aliado;
        this.calculo = calculo;
        this.distribucion = distribucion;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** Consulta al aliado por la referencia y avanza: liquida, rechaza o deja pendiente. */
    public VistaRescate sincronizar(UUID rescateId, ContextoSesion ctx) {
        Rescate r = propio(rescateId, ctx);
        // Validada la propiedad, el avance se escribe como sistema (ADR-093).
        ContextoSesion sistema = ctx.comoSistema();
        if (EN_CURSO.contains(r.estado())) {
            try {
                Optional<OperacionDelAliado> op = aliado.consultar(rescateId);
                if (op.isPresent()) {
                    resolver(r, op.get(), sistema);
                } else {
                    reenviar(r, sistema);
                }
            } catch (AliadoNoDisponible noSeSabe) {
                tx.en(() -> datos.conContexto(
                        sistema,
                        dsl -> rescates.pasar(
                                dsl,
                                rescateId,
                                List.of("SOLICITADO", "PENDIENTE"),
                                "INCIERTO",
                                null,
                                null,
                                null,
                                null,
                                ahora())));
            }
        }
        acreditar(rescateId, sistema);
        return ver(rescateId, ctx);
    }

    public VistaRescate ver(UUID rescateId, ContextoSesion ctx) {
        Rescate r = propio(rescateId, ctx);
        return tx.en(() -> datos.conContexto(
                ctx,
                dsl -> VistaRescate.de(
                        r,
                        comprobantes
                                .deOrigen(dsl, rescateId)
                                .map(c -> c.d().neto())
                                .orElse(null),
                        instrucciones.deOrigen(dsl, rescateId, "ACREDITAR").filter(i -> "APLICADA".equals(i.estado())),
                        instrucciones.deOrigen(dsl, rescateId, AplicadorDeInstrucciones.RENDIR))));
    }

    /** Lo usa tambien CU-124 justo despues de pedir el rescate. */
    void resolver(Rescate r, OperacionDelAliado op, ContextoSesion ctx) {
        switch (op.estado()) {
            case CONFIRMADO -> {
                Resultado res = tx.en(() -> datos.conContexto(ctx, dsl -> liquidar(dsl, r.id(), op, ctx)));
                if (res == Resultado.DISCREPANCIA) {
                    throw Errores.de(
                            125,
                            1,
                            "El aliado informo cifras que no coinciden con el calculo propio: el rescate queda en revision y no se acredita.");
                }
            }
            case RECHAZADO -> rechazar(r.id(), "RECHAZADO_POR_EL_ALIADO", ctx);
            case PENDIENTE ->
                tx.en(() -> datos.conContexto(
                        ctx,
                        dsl -> rescates.pasar(
                                dsl,
                                r.id(),
                                List.of("SOLICITADO", "INCIERTO"),
                                "PENDIENTE",
                                op.fechaValor().orElse(null),
                                op.liquidaEn()
                                        .map(i -> i.atOffset(ZoneOffset.UTC))
                                        .orElse(null),
                                null,
                                null,
                                ahora())));
        }
    }

    void rechazar(UUID rescateId, String motivo, ContextoSesion ctx) {
        tx.en(() -> datos.conContexto(ctx, dsl -> {
            if (rescates.pasar(dsl, rescateId, EN_CURSO, "RECHAZADO", null, null, null, motivo, ahora())) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "inversiones.rescate_rechazado",
                                "rescate_inversion",
                                rescateId,
                                Map.of("motivo", motivo),
                                UUID.fromString(ctx.traza().id())));
            }
            return null;
        }));
    }

    void acreditar(UUID rescateId, ContextoSesion ctx) {
        Optional<InstruccionRepositorio.Instruccion> i =
                tx.en(() -> datos.conContexto(ctx, dsl -> instrucciones.deOrigen(dsl, rescateId, "ACREDITAR")));
        i.filter(x -> "PENDIENTE".equals(x.estado())).ifPresent(x -> aplicador.aplicar(x.id(), ctx));
    }

    private void reenviar(Rescate r, ContextoSesion ctx) {
        // El aliado no conoce la referencia: nunca la recibio. Reenviar con la misma clave es seguro.
        Posicion p = tx.en(() -> datos.conContexto(
                ctx, dsl -> posiciones.porId(dsl, r.posicionId()).orElseThrow()));
        try {
            resolver(r, aliado.rescatar(r.id(), p.posicionExterna(), Optional.ofNullable(r.cuotas())), ctx);
        } catch (AliadoRechazo rechazo) {
            rechazar(r.id(), rechazo.codigo(), ctx);
        }
    }

    // ------------------------------------------------------------------ liquidacion
    private Resultado liquidar(DSLContext dsl, UUID rescateId, OperacionDelAliado op, ContextoSesion ctx) {
        Rescate r = rescates.porIdBloqueando(dsl, rescateId).orElseThrow();
        if (!EN_CURSO.contains(r.estado())) {
            return Resultado.YA_RESUELTO;
        }
        Posicion p = posiciones.porIdBloqueando(dsl, r.posicionId()).orElseThrow();
        Condiciones c = catalogo.version(dsl, p.versionId()).orElseThrow();
        OffsetDateTime ahora = ahora();

        Descomposicion d;
        if (p.tipo() == TipoProducto.DPF) {
            d = calculo.dpf(dsl, r, p, c, op, ahora);
            if (d == null) {
                return Resultado.DISCREPANCIA;
            }
            posiciones.cerrar(dsl, p.id(), ahora);
        } else {
            var fondo = calculo.fondo(dsl, r, p, c, op, ahora);
            d = fondo.d();
            posiciones.descontarCuotas(dsl, p.id(), p.cuotas().subtract(r.cuotas()), fondo.marcaNueva(), ahora);
        }

        comprobantes.emitir(dsl, p.id(), p.usuarioId(), "LIQUIDACION", r.id(), d, p.moneda(), c.origen(), ahora);
        if (p.tipo() == TipoProducto.DPF) {
            // R-INV-09: el interes que paga el emisor se reparte al titular, por el periodo y con la retencion del
            // comprobante.
            distribucion.registrar(dsl, r, p, c, d, calculo.diasDelPeriodo(r, c, op), ahora, ctx);
        }
        UUID cuenta = cuentaDeLaOrden(dsl, p);
        // El capital vuelve ya; la ganancia espera a que el aliado la entregue (ADR-094). Con perdida, todo es capital.
        BigDecimal capital = d.neto().min(d.principal());
        BigDecimal rendimiento = d.neto().subtract(capital);
        instrucciones.crear(dsl, "RESCATE", r.id(), "ACREDITAR", p.usuarioId(), cuenta, capital, p.moneda(), ahora);
        if (rendimiento.signum() > 0) {
            UUID pendiente = instrucciones.crear(
                    dsl,
                    "RESCATE",
                    r.id(),
                    AplicadorDeInstrucciones.RENDIR,
                    p.usuarioId(),
                    cuenta,
                    rendimiento,
                    p.moneda(),
                    ahora);
            instrucciones.registrarIntento(dsl, pendiente, AplicadorDeInstrucciones.RENDIMIENTO_NO_RECIBIDO);
        }
        rescates.pasar(
                dsl,
                r.id(),
                EN_CURSO,
                "POR_ACREDITAR",
                op.fechaValor().orElse(null),
                op.liquidaEn().map(i -> i.atOffset(ZoneOffset.UTC)).orElse(null),
                op.transaccion(),
                null,
                ahora);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "inversiones.rescate_confirmado",
                        "rescate_inversion",
                        r.id(),
                        Map.of("posicionId", p.id().toString()),
                        UUID.fromString(ctx.traza().id())));
        return Resultado.LIQUIDADO;
    }
    /** La cuenta donde se acredita es la de la orden que creo la posicion. */
    private UUID cuentaDeLaOrden(DSLContext dsl, Posicion p) {
        return instrucciones.deOrigen(dsl, p.ordenId(), "DEBITAR").orElseThrow().cuentaId();
    }

    private Rescate propio(UUID id, ContextoSesion ctx) {
        return tx.en(() -> datos.conContexto(ctx, dsl -> rescates.porId(dsl, id)))
                .filter(x -> ctx.esSistema() || x.usuarioId().equals(ctx.usuarioId()))
                .orElseThrow(() -> Errores.de(124, 7, "Ese rescate no existe."));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
