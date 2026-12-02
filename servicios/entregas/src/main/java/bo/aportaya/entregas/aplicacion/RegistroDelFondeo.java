package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.FondeoDelPozo;
import bo.aportaya.entregas.infraestructura.CesionRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.FondeoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La mitad LOCAL de entregar el pozo completo: una transaccion, un turno, un fondeo.
 *
 * <p>Las preguntas a otros servicios ya se hicieron (fuera de la transaccion, invariante 6);
 * aca solo se escribe, de forma atomica con su evento. El turno se serializa con un candado de
 * asesoria: dos pedidos simultaneos terminan en una entrega, un fondeo y la misma respuesta.
 *
 * <p>Si el respaldo no alcanzo, la entrega nace <b>bloqueada</b> conservando el pozo completo
 * como principal, el faltante como {@code monto_pendiente} (la deuda conservada) y una
 * incidencia critica abierta. Un reintento posterior completa el MISMO fondeo y destraba la
 * MISMA entrega; no crea otra.
 */
@Service
public class RegistroDelFondeo {

    private final Datos datos;
    private final FondeoRepositorio fondeos;
    private final EntregaRepositorio entregas;
    private final CesionRepositorio cesiones;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Duration slaDeLaIncidencia;

    public RegistroDelFondeo(
            Datos datos,
            FondeoRepositorio fondeos,
            EntregaRepositorio entregas,
            CesionRepositorio cesiones,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.incidencia-fondo.sla}") Duration slaDeLaIncidencia) {
        this.datos = datos;
        this.fondeos = fondeos;
        this.entregas = entregas;
        this.cesiones = cesiones;
        this.outbox = outbox;
        this.reloj = reloj;
        this.slaDeLaIncidencia = slaDeLaIncidencia;
    }

    public record Entrada(
            UUID grupoId,
            UUID periodoId,
            UUID turnoId,
            UUID cupoId,
            UUID beneficiarioId,
            String metodoDesembolso,
            LocalDate fechaProgramada,
            String clave) {}

    public record Salida(
            UUID entregaId, UUID fondeoId, String estadoDelFondeo, FondeoDelPozo.Resultado cifras, boolean esNuevo) {}

    /**
     * Crea el fondeo del turno. Si ya existe, lo DEVUELVE tal cual y no escribe nada (R4-17, EJEC10): repetir el pedido
     * no puede reescribir cifras de dinero. Completar un fondeo con faltante es {@link #refondear}, un acto explicito.
     */
    @Transactional
    public Salida registrar(Entrada e, FondeoDelPozo.Resultado cifras, OffsetDateTime corte, ContextoSesion ctx) {
        return escribir(e, cifras, corte, ctx, false, false, null);
    }

    /**
     * El refondeo: vuelve a medir el pozo y, si el fondeo tenia faltante, lo completa con las cifras nuevas (o las
     * actualiza si sigue faltando). Deja el evento {@code entregas.pozo_refondeado} con quien lo pidio y, si destraba,
     * su fila de historial.
     *
     * @param explicito pedido por una persona ({@code POST /entregas/{id}/refondeo}): sobre una entrega ya autorizada
     *     o mas alla se rechaza con AP-CU22-17 en vez de devolver el fondeo. La saga automatica pasa {@code false}.
     */
    @Transactional
    public Salida refondear(
            Entrada e, FondeoDelPozo.Resultado cifras, OffsetDateTime corte, ContextoSesion ctx, boolean explicito) {
        return escribir(e, cifras, corte, ctx, true, explicito, null);
    }

    /**
     * El refondeo que pide una persona, con su {@code Idempotency-Key} (R10-05): el pedido se registra en
     * {@code pedido_refondeo} en esta misma transaccion; con una clave ya usada para ESA entrega se devuelve el fondeo
     * como esta, sin medir, escribir ni anunciar otra vez; para otra entrega, AP-CU22-21.
     */
    @Transactional
    public Salida refondear(
            Entrada e, FondeoDelPozo.Resultado cifras, OffsetDateTime corte, ContextoSesion ctx, String clave) {
        return escribir(e, cifras, corte, ctx, true, true, clave);
    }

    /** Lo que el refondeo de una entrega existente necesita para volver a preguntarle a aportes. Solo lectura. */
    @Transactional(readOnly = true)
    public java.util.Optional<CU22EntregarPozoCompleto.Entrada> entradaDe(UUID entregaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> entregas.ver(dsl, entregaId)
                .map(x -> new CU22EntregarPozoCompleto.Entrada(
                        x.grupoId(), x.periodoId(), x.turnoId(), null, x.beneficiarioId(), null, null, null)));
    }

    private static final List<String> ABIERTAS_AL_REFONDEO =
            List.of("BLOQUEADA_POR_FONDO_INCOMPLETO", "PROGRAMADA", "LISTA_PARA_ENTREGA");

    private Salida escribir(
            Entrada e,
            FondeoDelPozo.Resultado cifras,
            OffsetDateTime corte,
            ContextoSesion ctx,
            boolean completarSiFalta,
            boolean explicito,
            String clave) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            fondeos.serializarTurno(dsl, e.turnoId());
            var previo = fondeos.delTurno(dsl, e.turnoId());

            if (previo.isPresent() && clave != null) {
                var p = previo.get();
                var yaPedido = fondeos.pedidoDeRefondeoPrevio(dsl, clave, p.entregaId(), ctx.usuarioId(), ahora);
                if (yaPedido.isPresent()) {
                    if (!yaPedido.get().equals(p.entregaId())) {
                        throw new ErrorDeNegocio(
                                CodigoError.de(22, 21),
                                "Esa Idempotency-Key ya se uso para refondear otra entrega: cada pedido lleva la suya.");
                    }
                    // R10-05: el reintento del MISMO pedido. Nada se mide, escribe ni anuncia otra vez.
                    return new Salida(p.entregaId(), p.id(), p.estado(), p.cifras(), false);
                }
            }
            if (previo.isPresent() && completarSiFalta) {
                var estado = entregas.ver(dsl, previo.get().entregaId())
                        .orElseThrow()
                        .estado();
                // AP-CU22-17 (R4-17): despues de autorizar, el monto ya esta firmado; un refondeo no lo cambia.
                if (!ABIERTAS_AL_REFONDEO.contains(estado)
                        && (explicito || !"FONDEADO".equals(previo.get().estado()))) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(22, 17),
                            "La entrega esta " + estado
                                    + ": su fondeo ya no se rehace. El monto autorizado no cambia.");
                }
            }
            if (previo.isPresent() && ("FONDEADO".equals(previo.get().estado()) || !completarSiFalta)) {
                var p = previo.get();
                return new Salida(p.entregaId(), p.id(), p.estado(), p.cifras(), false);
            }
            if (previo.isPresent()) {
                var p = previo.get();
                anunciarRefondeo(dsl, p, cifras, ctx);
                if (!fondeos.completar(dsl, p, cifras, corte, ahora, autorDe(ctx))) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(22, 9), "Otro pedido movio el fondeo de ese turno primero: reintenta.");
                }
                if (cifras.completo()) {
                    destrabar(dsl, p.entregaId(), ahora, ctx);
                    anunciarFondeo(dsl, p.entregaId(), e.turnoId(), cifras, ctx);
                }
                return new Salida(
                        p.entregaId(), p.id(), cifras.completo() ? "FONDEADO" : "CON_PENDIENTE", cifras, false);
            }

            if (fondeos.entregaDelTurno(dsl, e.turnoId()).isPresent()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(22, 9), "Ese turno ya tiene una entrega liquidada por el camino anterior.");
            }
            UUID entregaId = entregas.crear(
                    dsl,
                    e.grupoId(),
                    e.periodoId(),
                    e.turnoId(),
                    e.cupoId(),
                    // Si el derecho de cobro se cedio, el pozo es de quien lo compro: el titulo manda.
                    cesiones.destinoDelTitulo(dsl, e.turnoId()).orElse(e.beneficiarioId()),
                    cifras.pozo(),
                    e.metodoDesembolso(),
                    e.fechaProgramada());
            if (!cifras.completo()) {
                entregas.cambiarEstado(
                        dsl,
                        entregaId,
                        "PROGRAMADA",
                        List.of("PROGRAMADA"),
                        "BLOQUEADA_POR_FONDO_INCOMPLETO",
                        0,
                        "Falta de caja: faltan " + cifras.pendiente() + " para el pozo; la deuda se conserva",
                        autorDe(ctx),
                        ahora);
            }
            UUID fondeoId = fondeos.crear(dsl, entregaId, e.turnoId(), cifras, e.clave(), corte, ahora, autorDe(ctx));
            if (cifras.completo()) {
                anunciarFondeo(dsl, entregaId, e.turnoId(), cifras, ctx);
            } else {
                abrirIncidencia(dsl, entregaId, e.turnoId(), cifras.pendiente(), ctx, ahora);
            }
            return new Salida(entregaId, fondeoId, cifras.completo() ? "FONDEADO" : "CON_PENDIENTE", cifras, true);
        });
    }

    private void destrabar(DSLContext dsl, UUID entregaId, OffsetDateTime ahora, ContextoSesion ctx) {
        var entrega = entregas.bloquear(dsl, entregaId).orElseThrow();
        if (!entregas.cambiarEstado(
                dsl,
                entregaId,
                entrega.estado(),
                List.of("BLOQUEADA_POR_FONDO_INCOMPLETO"),
                "PROGRAMADA",
                entrega.version(),
                "El pozo se completo: el faltante quedo cubierto",
                autorDe(ctx),
                ahora)) {
            throw new ErrorDeNegocio(CodigoError.de(22, 9), "La entrega ya no estaba bloqueada por el fondeo.");
        }
        fondeos.incidenciaAbierta(dsl, entregaId)
                .ifPresent(id ->
                        fondeos.resolverIncidencia(dsl, id, "El pozo se completo: el faltante quedo cubierto.", ahora));
    }

    /** Quien actua, para el historial y el fondeo; el sistema (entrega automatica) no es una persona. */
    static UUID autorDe(ContextoSesion ctx) {
        return ContextoSesion.ROL_SISTEMA.equals(ctx.rol()) ? null : ctx.usuarioId();
    }

    private void abrirIncidencia(
            DSLContext dsl, UUID entregaId, UUID turnoId, Dinero pendiente, ContextoSesion ctx, OffsetDateTime ahora) {
        UUID incidencia = fondeos.incidenciaAbierta(dsl, entregaId)
                .orElseGet(() -> fondeos.abrirIncidencia(
                        dsl,
                        entregaId,
                        // La abre el sistema (entrega automatica, F3.L2.M01): no hay persona que la reporte.
                        ContextoSesion.ROL_SISTEMA.equals(ctx.rol()) ? null : ctx.usuarioId(),
                        "Falta de caja: faltan " + pendiente
                                + " para el pozo. La entrega queda bloqueada y la deuda se conserva hasta que la"
                                + " cubra el fondo del grupo.",
                        (int) slaDeLaIncidencia.toHours(),
                        ahora));
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "entregas.pozo_con_faltante",
                        "entrega_fondo",
                        entregaId,
                        Map.of(
                                "turnoId", turnoId.toString(),
                                "pendiente", pendiente.toString(),
                                "moneda", pendiente.moneda().name(),
                                "incidenciaId", incidencia.toString()),
                        UUID.fromString(ctx.traza().id())));
    }

    /** El rastro del refondeo: cifras de antes y de despues, y quien lo pidio. Va al outbox, en la misma transaccion. */
    private void anunciarRefondeo(
            DSLContext dsl, FondeoRepositorio.Fondeo antes, FondeoDelPozo.Resultado despues, ContextoSesion ctx) {
        UUID autor = autorDe(ctx);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "entregas.pozo_refondeado",
                        "entrega_fondo",
                        antes.entregaId(),
                        Map.of(
                                "fondeoId", antes.id().toString(),
                                "confirmadoAntes", antes.cifras().confirmado().toString(),
                                "confirmadoDespues", despues.confirmado().toString(),
                                "pendienteDespues", despues.pendiente().toString(),
                                "moneda", despues.pozo().moneda().name(),
                                "pedidoPor", autor == null ? "SISTEMA" : autor.toString()),
                        UUID.fromString(ctx.traza().id())));
    }

    private void anunciarFondeo(
            DSLContext dsl, UUID entregaId, UUID turnoId, FondeoDelPozo.Resultado c, ContextoSesion ctx) {
        // cubiertoEmpresa y coberturaId siguen en el sobre por compatibilidad del evento (98.1.3): la empresa ya no
        // cubre (F2.L2.M01), asi que van en cero y vacio hasta la contraccion del contrato.
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "entregas.pozo_fondeado",
                        "entrega_fondo",
                        entregaId,
                        Map.of(
                                "turnoId", turnoId.toString(),
                                "pozo", c.pozo().toString(),
                                "confirmado", c.confirmado().toString(),
                                "cubiertoMutual", c.cubiertoMutual().toString(),
                                "cubiertoEmpresa", c.cubiertoEmpresa().toString(),
                                "coberturaId", "",
                                "moneda", c.pozo().moneda().name()),
                        UUID.fromString(ctx.traza().id())));
    }
}
