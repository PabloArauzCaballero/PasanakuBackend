package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.infraestructura.CatalogoRepositorio;
import bo.aportaya.inversiones.infraestructura.CatalogoRepositorio.Producto;
import bo.aportaya.inversiones.infraestructura.ConsultaDeOrdenRepositorio;
import bo.aportaya.inversiones.infraestructura.ConsultaDeOrdenRepositorio.SinRespuesta;
import bo.aportaya.inversiones.infraestructura.OrdenRepositorio;
import bo.aportaya.inversiones.infraestructura.OrdenRepositorio.Orden;
import bo.aportaya.inversiones.infraestructura.ResolucionRepositorio;
import bo.aportaya.inversiones.infraestructura.ResolucionRepositorio.Resolucion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * CU-122 · Tesoreria cierra una orden que el aliado no contesta (R-INV-12).
 *
 * <p>Una persona pide y otra autoriza, con el comprobante del aliado: o se invirtio, y entonces se cobra y se confirma por
 * el mismo camino que si hubiera contestado; o no, y se libera entera. Al autorizar se le pregunta una vez mas: si contesta,
 * manda su respuesta y el pedido queda descartado. Mientras hay un pedido vivo, la orden no se vuelve a mandar.
 */
@Service
public class CU122ResolverSinRespuesta {

    public static final String CONFIRMADA = "CONFIRMADA";
    public static final String NO_INVERTIDA = "NO_INVERTIDA";

    /** Con esto la persona sabe que no la rechazo el aliado; se libera igual. */
    static final String CERRADA_A_MANO = "CERRADA_SIN_RESPUESTA_DEL_ALIADO";

    private static final String JUSTIFICACION = "Revision de ordenes de inversion sin respuesta del aliado (CU-122)";
    private static final List<String> SE_CIERRAN = List.of("RETENIDA", "ENVIADA", "INCIERTA");

    private final Datos datos;
    private final Transaccionar tx;
    private final OrdenRepositorio ordenes;
    private final CatalogoRepositorio catalogo;
    private final ConsultaDeOrdenRepositorio consultas;
    private final ResolucionRepositorio resoluciones;
    private final DesenlaceDeOrden desenlace;
    private final CU122ConfirmarPosicion confirmacion;
    private final Reloj reloj;
    private final Duration desde;
    private final Duration esperaDelPedido;

    public CU122ResolverSinRespuesta(
            Datos datos,
            Transaccionar tx,
            OrdenRepositorio ordenes,
            CatalogoRepositorio catalogo,
            ConsultaDeOrdenRepositorio consultas,
            ResolucionRepositorio resoluciones,
            DesenlaceDeOrden desenlace,
            CU122ConfirmarPosicion confirmacion,
            Reloj reloj,
            @Value("${aportaya.inversiones.ordenes.se-cierran-a-mano-desde:PT24H}") Duration desde,
            @Value("${aportaya.inversiones.ordenes.se-autoriza-desde-el-pedido:PT1M}") Duration esperaDelPedido) {
        this.datos = datos;
        this.tx = tx;
        this.ordenes = ordenes;
        this.catalogo = catalogo;
        this.consultas = consultas;
        this.resoluciones = resoluciones;
        this.desenlace = desenlace;
        this.confirmacion = confirmacion;
        this.reloj = reloj;
        this.desde = desde;
        this.esperaDelPedido = esperaDelPedido;
    }

    public record Pedido(
            UUID ordenId, String desenlace, String comprobante, String motivo, Optional<Suscripcion> confirmacion) {}

    public record Lista(List<VistaSinRespuesta> ordenes, int total) {}

    // ------------------------------------------------------------------ mirar
    /** Cada titular que se muestra deja su rastro de lectura, en la misma transaccion. */
    public Lista listar(int limite, ContextoSesion ctx, String ip) {
        return tx.en(() -> datos.conContexto(ctx.comoSistema(), dsl -> {
            var filas = consultas.sinRespuesta(dsl, limite);
            Map<UUID, Resolucion> vivas =
                    resoluciones
                            .vivas(
                                    dsl,
                                    filas.stream().map(SinRespuesta::ordenId).toList())
                            .stream()
                            .collect(Collectors.toMap(Resolucion::ordenId, Function.identity()));
            Map<UUID, Producto> productos = new HashMap<>();
            filas.stream()
                    .map(SinRespuesta::usuarioId)
                    .distinct()
                    .forEach(titular -> RastroDeLectura.registrar(
                            dsl, ctx.usuarioId(), titular, "HISTORIAL_PAGOS", JUSTIFICACION, ip, ahora()));
            return new Lista(
                    filas.stream()
                            .map(o -> VistaSinRespuesta.de(
                                    o,
                                    productos.computeIfAbsent(o.productoId(), id -> catalogo.porId(dsl, id)
                                            .orElseThrow()),
                                    Duration.between(o.creadaEn().toInstant(), reloj.ahora())
                                            .toHours(),
                                    SE_CIERRAN.contains(o.estado()) && yaEspero(o.creadaEn()),
                                    Optional.ofNullable(vivas.get(o.ordenId())).map(VistaDeCierre::de)))
                            .toList(),
                    consultas.contarSinRespuesta(dsl));
        }));
    }

    // ------------------------------------------------------------------ pedir
    public VistaDeCierre solicitar(Pedido p, String clave, ContextoSesion ctx) {
        return tx.en(() -> datos.conContexto(ctx.comoSistema(), dsl -> {
            var repetida = resoluciones.porClave(dsl, clave);
            if (repetida.isPresent()) {
                return VistaDeCierre.de(mismoPedido(repetida.get(), p, ctx));
            }
            Orden o = ordenes.porIdBloqueando(dsl, p.ordenId())
                    .orElseThrow(() -> Errores.de(122, 1, "Esa orden no existe."));
            exigirQueSeCierre(dsl, o, p);
            UUID id = UUID.randomUUID();
            if (!resoluciones.solicitar(
                    dsl,
                    id,
                    o.id(),
                    p.desenlace(),
                    p.comprobante(),
                    p.motivo(),
                    p.confirmacion().map(Suscripcion::json),
                    clave,
                    ctx.usuarioId(),
                    ahora())) {
                throw Errores.de(122, 7, "Esa orden ya tiene un pedido de cierre esperando a otra persona.");
            }
            return VistaDeCierre.de(resoluciones.porId(dsl, id).orElseThrow());
        }));
    }

    private void exigirQueSeCierre(DSLContext dsl, Orden o, Pedido p) {
        if (!SE_CIERRAN.contains(o.estado())) {
            throw yaSeResolvio();
        }
        if (!yaEspero(consultas.creadaEn(dsl, o.id()))) {
            throw Errores.de(
                    122,
                    6,
                    "Todavia le estamos preguntando al aliado: se cierra a mano recien a las " + desde.toHours()
                            + " horas.");
        }
        if (CONFIRMADA.equals(p.desenlace())) {
            if ("RETENIDA".equals(o.estado())) {
                throw Errores.de(122, 5, "Esa orden nunca se envio al aliado: no pudo confirmarla.");
            }
            desenlace.exigirQueCoincida(
                    dsl,
                    o,
                    p.confirmacion().orElseThrow(() -> Errores.de(122, 2, "Faltan los datos de la inversion.")));
        }
    }

    private static Resolucion mismoPedido(Resolucion previa, Pedido p, ContextoSesion ctx) {
        boolean igual = previa.ordenId().equals(p.ordenId())
                && previa.desenlace().equals(p.desenlace())
                && previa.comprobante().equals(p.comprobante())
                && previa.motivo().equals(p.motivo())
                && previa.solicitadaPor().equals(ctx.usuarioId())
                && previa.confirmacion().map(Suscripcion::leer).equals(p.confirmacion());
        if (!igual) {
            throw Errores.de(122, 3, "Esa clave de idempotencia ya se uso con otro pedido distinto.");
        }
        return previa;
    }

    // ------------------------------------------------------------------ autorizar o descartar
    /** @return como quedo: APLICADA, o DESCARTADA si el aliado contesto justo antes. */
    public VistaDeCierre autorizar(UUID resolucionId, ContextoSesion ctx) {
        ContextoSesion sistema = ctx.comoSistema();
        Resolucion r = leer(resolucionId, sistema);
        if (r.solicitadaPor().equals(ctx.usuarioId()) || ctx.esSistema()) {
            throw Errores.de(122, 10, "Quien autoriza el cierre no puede ser quien lo pidio.");
        }
        if (!r.pendiente()) {
            return VistaDeCierre.de(yaTerminada(r, ctx));
        }
        // Un envio al aliado que empezo justo antes del pedido todavia puede estar en camino: se lo deja terminar.
        if (r.solicitadaEn().plus(esperaDelPedido).isAfter(ahora())) {
            throw Errores.de(
                    122, 6, "Se pidio recien: espera un minuto para que termine la ultima consulta al aliado.");
        }
        preguntarUnaVezMas(r, sistema);
        boolean aplicada = tx.en(() -> datos.conContexto(sistema, dsl -> {
            Orden o = ordenes.porIdBloqueando(dsl, r.ordenId()).orElseThrow();
            if (!resoluciones.aplicar(dsl, r.id(), ctx.usuarioId(), ahora())) {
                return false; // el aliado contesto, u otra persona la resolvio
            }
            boolean cerrada = CONFIRMADA.equals(r.desenlace())
                    ? desenlace.porCobrar(
                            dsl, o, Suscripcion.leer(r.confirmacion().orElseThrow()), ahora())
                    : desenlace.rechazar(dsl, o, CERRADA_A_MANO, sistema, ahora());
            if (!cerrada) {
                throw yaSeResolvio();
            }
            if (NO_INVERTIDA.equals(r.desenlace())) {
                // Se sigue preguntando: si el aliado confirma despues, tiene que quedar a la vista.
                consultas.proxima(dsl, o.id(), ahora());
            }
            return true;
        }));
        if (aplicada) {
            confirmacion.avanzar(
                    r.ordenId(), sistema); // cobra o libera en el libro; si no responde, lo reintenta el reloj
        }
        Resolucion despues = leer(resolucionId, sistema);
        return VistaDeCierre.de(aplicada ? despues : yaTerminada(despues, ctx));
    }

    public VistaDeCierre descartar(UUID resolucionId, String motivo, ContextoSesion ctx) {
        ContextoSesion sistema = ctx.comoSistema();
        leer(resolucionId, sistema);
        boolean descartada = tx.en(() -> datos.conContexto(
                sistema, dsl -> resoluciones.descartar(dsl, resolucionId, ctx.usuarioId(), motivo, ahora())));
        Resolucion r = leer(resolucionId, sistema);
        boolean repetida = "DESCARTADA".equals(r.estado())
                && r.resueltaPor().equals(Optional.of(ctx.usuarioId()))
                && r.motivoDescarte().equals(Optional.of(motivo));
        if (!descartada && !repetida) {
            throw terminada();
        }
        return VistaDeCierre.de(r);
    }

    /** Un aliado que confirma otro importe contradice «no se invirtio»: eso no se libera. Con sus datos corregidos, si se cobra. */
    private void preguntarUnaVezMas(Resolucion r, ContextoSesion sistema) {
        try {
            confirmacion.avanzar(r.ordenId(), sistema);
        } catch (ErrorDeNegocio noCoincide) {
            if (NO_INVERTIDA.equals(r.desenlace())) {
                throw noCoincide;
            }
        }
    }

    /** Repetir la autorizacion propia devuelve lo mismo; si el aliado se adelanto, tambien se cuenta como quedo. */
    private static Resolucion yaTerminada(Resolucion r, ContextoSesion ctx) {
        boolean mia = r.resueltaPor().equals(Optional.of(ctx.usuarioId())) && "APLICADA".equals(r.estado());
        boolean seAdelantoElAliado =
                "DESCARTADA".equals(r.estado()) && r.resueltaPor().isEmpty();
        if (!mia && !seAdelantoElAliado) {
            throw terminada();
        }
        return r;
    }

    private Resolucion leer(UUID id, ContextoSesion sistema) {
        return tx.en(() -> datos.conContexto(sistema, dsl -> resoluciones.porId(dsl, id)))
                .orElseThrow(() -> Errores.de(122, 8, "Ese pedido de cierre no existe."));
    }

    private static ErrorDeNegocio terminada() {
        return Errores.de(122, 9, "Ese pedido de cierre ya termino.");
    }

    private static ErrorDeNegocio yaSeResolvio() {
        return Errores.de(122, 5, "Esa orden ya tiene su desenlace: no se cierra a mano.");
    }

    private boolean yaEspero(OffsetDateTime creadaEn) {
        return !creadaEn.plus(desde).isAfter(ahora());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
