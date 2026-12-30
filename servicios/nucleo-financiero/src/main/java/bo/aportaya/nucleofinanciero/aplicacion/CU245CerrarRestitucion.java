package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Cuota;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Estado;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Tipo;
import bo.aportaya.nucleofinanciero.dominio.Ajenos;
import bo.aportaya.nucleofinanciero.dominio.Restitucion;
import bo.aportaya.nucleofinanciero.infraestructura.RestitucionesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RestitucionesRepositorio.NuevoActo;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-245 · cerrar un reverso que no movio plata porque ya se habia gastado. Todo acto lo pide una persona y lo autoriza otra; ninguna
 * de las dos participo en el reverso ni tiene parte en la operacion (R-BIL-62). No descuenta ni acredita ninguna billetera.
 *
 * <p>Lo que falta lo dice la base y no se recibe de afuera: el importe del pedido solo se compara (R-BIL-63).
 */
@Service
public class CU245CerrarRestitucion {

    static final int MOTIVO_MINIMO = 20;
    static final int CUOTAS_MAXIMAS = 36;

    private final Datos datos;
    private final RestitucionesRepositorio restituciones;
    private final ReversoRepositorio reversos;
    private final AsientoDeRestitucion asiento;
    private final Reloj reloj;
    private final EntregaDeLoRecuperado entrega;
    private final AvisoAlDeudor aviso;

    CU245CerrarRestitucion(
            Datos datos,
            RestitucionesRepositorio restituciones,
            ReversoRepositorio reversos,
            AsientoDeRestitucion asiento,
            Reloj reloj,
            EntregaDeLoRecuperado entrega,
            AvisoAlDeudor aviso) {
        this.aviso = aviso;
        this.entrega = entrega;
        this.datos = datos;
        this.restituciones = restituciones;
        this.reversos = reversos;
        this.asiento = asiento;
        this.reloj = reloj;
    }

    /** La transaccion del reverso, para saber afuera de quien son sus billeteras antes de abrir la de escritura. */
    @Transactional(readOnly = true)
    public UUID transaccionDe(UUID reversoId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> restitucion(dsl, reversoId)).transaccionOriginalId();
    }

    @Transactional(readOnly = true)
    public ActoDeRestitucion ver(UUID actoId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> restituciones.acto(dsl, actoId)).orElseThrow(() -> noPendiente());
    }

    @Transactional
    public ActoDeRestitucion pedir(Pedido p, Ajenos comprobados, ContextoSesion ctx) {
        validar(p);
        var ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            restituciones.bloquear(dsl, p.reversoId());
            var previo = restituciones.porClave(dsl, p.clave());
            if (previo.isPresent()) {
                return repetido(previo.get(), p, ctx);
            }
            var r = restitucion(dsl, p.reversoId());
            exigirQuePueda(dsl, r, ctx.usuarioId(), comprobados);
            asiento.exigirDefinido(p.tipo(), r.monto().moneda());
            var corregido = p.corrigeId().map(id -> corregible(dsl, r, id));
            exigirImporte(p, r, corregido);
            if (p.tipo().esCobro() && restituciones.constanciaUsada(dsl, p.comprobante())) {
                throw new ErrorDeNegocio(CodigoError.de(245, 6), "Esa constancia ya respalda otro pago.");
            }
            var id = restituciones.registrarPedido(
                    dsl,
                    new NuevoActo(
                            r.reversoId(),
                            p.tipo(),
                            p.monto(),
                            p.motivo().strip(),
                            p.comprobante().strip(),
                            p.recibidoEn().orElse(null),
                            p.toleranciaDias().orElse(null),
                            p.corrigeId().orElse(null),
                            p.cuotas(),
                            p.clave(),
                            ctx.usuarioId()),
                    ahora);
            if (p.tipo().cobra()) {
                aviso.avisar(dsl, r, ctx, ahora);
            }
            return id.flatMap(i -> restituciones.acto(dsl, i))
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(245, 2), "Ya hay un pedido esperando autorizacion para esta restitucion."));
        });
    }

    /** Segundo acto: otra persona, y recien aca el asiento. {@code vigentes}: que negocios representa hoy cada avisado. */
    @Transactional
    public ActoDeRestitucion autorizar(
            UUID actoId, Ajenos comprobados, Map<UUID, Set<UUID>> vigentes, ContextoSesion ctx) {
        var ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            var acto = pendiente(dsl, actoId);
            var r = restitucion(dsl, acto.reversoId());
            if (acto.solicitadoPor().equals(ctx.usuarioId())) {
                throw noLoDecide("Quien autoriza no puede ser quien lo pidio.");
            }
            exigirQuePueda(dsl, r, ctx.usuarioId(), comprobados);
            if (acto.tipo().cobra()) {
                aviso.exigirAvisado(dsl, r, vigentes, ahora);
            }
            UUID asientoId =
                    switch (acto.tipo()) {
                        case ACUERDO -> null;
                        case CORRECCION -> {
                            entrega.exigirNoEntregado(dsl, acto.corrigeId().orElseThrow());
                            yield corregido(dsl, acto)
                                    .asientoId()
                                    .map(a -> asiento.corregir(dsl, a, acto.motivo(), ctx))
                                    .orElse(null);
                        }
                        default -> asiento.escribir(dsl, acto, ctx);
                    };
            resolver(dsl, acto, Estado.AUTORIZADO, ctx.usuarioId(), null, asientoId, ahora);
            if (acto.tipo() == Tipo.PAGO || acto.tipo() == Tipo.RECUPERADA) {
                entrega.entregar(dsl, acto, r.transaccionOriginalId(), ctx, ahora);
            }
            return restituciones.acto(dsl, actoId).orElseThrow();
        });
    }

    /** Lo rechaza otra persona sin parte, o lo retira quien lo pidio. */
    @Transactional
    public ActoDeRestitucion rechazar(UUID actoId, String motivo, Ajenos comprobados, ContextoSesion ctx) {
        exigirMotivo(motivo);
        var ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            var acto = pendiente(dsl, actoId);
            if (!acto.solicitadoPor().equals(ctx.usuarioId())) {
                exigirQuePueda(dsl, restitucion(dsl, acto.reversoId()), ctx.usuarioId(), comprobados);
            }
            resolver(dsl, acto, Estado.RECHAZADO, ctx.usuarioId(), motivo.strip(), null, ahora);
            return restituciones.acto(dsl, actoId).orElseThrow();
        });
    }

    private void resolver(
            DSLContext dsl,
            ActoDeRestitucion acto,
            Estado estado,
            UUID quien,
            String motivo,
            UUID asientoId,
            OffsetDateTime ahora) {
        if (!restituciones.resolver(dsl, acto.id(), estado, quien, motivo, asientoId, ahora)) {
            throw noPendiente();
        }
    }
    /** Con el candado del reverso tomado se vuelve a leer: el que llega segundo ya lo ve resuelto. */
    private ActoDeRestitucion pendiente(DSLContext dsl, UUID actoId) {
        var visto = restituciones.acto(dsl, actoId).orElseThrow(() -> noPendiente());
        restituciones.bloquear(dsl, visto.reversoId());
        return restituciones
                .acto(dsl, actoId)
                .filter(ActoDeRestitucion::pendiente)
                .orElseThrow(() -> noPendiente());
    }

    private Restitucion restitucion(DSLContext dsl, UUID reversoId) {
        return restituciones
                .ver(dsl, reversoId, LocalDate.ofInstant(reloj.ahora(), Reloj.ZONA))
                .orElseThrow(() ->
                        new ErrorDeNegocio(CodigoError.de(245, 1), "Ese reverso no existe o no dejo nada pendiente."));
    }

    private void exigirQuePueda(DSLContext dsl, Restitucion r, UUID persona, Ajenos comprobados) {
        if (restituciones.participoEnElReverso(dsl, r.reversoId(), persona)) {
            throw noLoDecide("Pediste o autorizaste ese reverso: lo cierra otra persona.");
        }
        SinInteres.EN_EL_REVERSO.exigir(
                reversos.titulares(dsl, r.transaccionOriginalId()), comprobados, Set.of(persona));
    }

    private ActoDeRestitucion corregible(DSLContext dsl, Restitucion r, UUID actoId) {
        return restituciones
                .acto(dsl, actoId)
                .filter(a -> a.reversoId().equals(r.reversoId())
                        && a.estado() == Estado.AUTORIZADO
                        && a.tipo() != Tipo.CORRECCION
                        && !restituciones.yaCorregido(dsl, actoId))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(245, 7), "Solo se corrige, una vez, un acto autorizado de esta restitucion."));
    }

    private ActoDeRestitucion corregido(DSLContext dsl, ActoDeRestitucion correccion) {
        return restituciones.acto(dsl, correccion.corrigeId().orElseThrow()).orElseThrow();
    }

    private static void exigirImporte(Pedido p, Restitucion r, Optional<ActoDeRestitucion> corregido) {
        Dinero esperado = corregido.map(ActoDeRestitucion::monto).orElse(r.falta());
        boolean bien = p.monto().moneda() == esperado.moneda()
                && (p.tipo() == Tipo.PAGO
                        ? !p.monto().esMayorQue(esperado)
                        : p.monto().equals(esperado));
        if (!bien) {
            throw new ErrorDeNegocio(
                    CodigoError.de(245, 3),
                    "El importe no coincide con lo que falta: " + esperado + " " + esperado.moneda() + ".");
        }
    }

    private void validar(Pedido p) {
        exigirMotivo(p.motivo());
        BigDecimal cuotas = p.cuotas().stream().map(Cuota::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
        var hoy = LocalDate.ofInstant(reloj.ahora(), Reloj.ZONA);
        boolean bien = !p.monto().esCero()
                && !p.monto().esNegativo()
                && p.comprobante() != null
                && !p.comprobante().isBlank()
                && p.tipo().esCobro() == p.recibidoEn().isPresent()
                && p.recibidoEn().stream().noneMatch(d -> d.isAfter(hoy))
                && (p.tipo() == Tipo.ACUERDO) == p.toleranciaDias().isPresent()
                && (p.tipo() == Tipo.ACUERDO) == !p.cuotas().isEmpty()
                && (p.tipo() == Tipo.CORRECCION) == p.corrigeId().isPresent()
                && p.cuotas().size() <= CUOTAS_MAXIMAS
                && p.cuotas().stream()
                        .allMatch(c -> c.monto().signum() > 0 && !c.venceEn().isBefore(hoy));
        if (!bien) {
            throw new ErrorDeNegocio(CodigoError.de(245, 7), "Falta un dato o sobra uno para ese tipo de cierre.");
        }
        if (p.tipo() == Tipo.ACUERDO && cuotas.compareTo(p.monto().monto()) != 0) {
            throw new ErrorDeNegocio(CodigoError.de(245, 3), "Los pagos del acuerdo no suman el importe del acuerdo.");
        }
    }

    private static void exigirMotivo(String motivo) {
        if (motivo == null || motivo.strip().length() < MOTIVO_MINIMO) {
            throw new ErrorDeNegocio(CodigoError.de(245, 7), "El motivo tiene que explicar que paso, no resumirlo.");
        }
    }

    private static ActoDeRestitucion repetido(ActoDeRestitucion previo, Pedido p, ContextoSesion ctx) {
        if (!previo.reversoId().equals(p.reversoId())
                || previo.tipo() != p.tipo()
                || !previo.monto().equals(p.monto())
                || !previo.solicitadoPor().equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(CodigoError.de(245, 7), "La clave de idempotencia ya identifica otro pedido.");
        }
        return previo;
    }

    private static ErrorDeNegocio noLoDecide(String motivo) {
        return new ErrorDeNegocio(CodigoError.de(245, 4), motivo);
    }

    private static ErrorDeNegocio noPendiente() {
        return new ErrorDeNegocio(CodigoError.de(245, 2), "Ese pedido no existe o ya se resolvio.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    public record Pedido(
            UUID reversoId,
            Tipo tipo,
            Dinero monto,
            String motivo,
            String comprobante,
            Optional<LocalDate> recibidoEn,
            Optional<Integer> toleranciaDias,
            Optional<UUID> corrigeId,
            List<Cuota> cuotas,
            String clave) {}
}
