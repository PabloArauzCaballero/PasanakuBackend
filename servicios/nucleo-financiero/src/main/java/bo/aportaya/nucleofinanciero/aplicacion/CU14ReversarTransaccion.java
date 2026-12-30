package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.Ajenos;
import bo.aportaya.nucleofinanciero.infraestructura.CapitalInvertido;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio.Via;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio.Solicitud;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-14 · Reversar una transaccion.
 *
 * <p>**Reversar es escribir el espejo, no borrar el original.** El libro es
 * append-only (R-AUD-01) y la unica correccion valida es el movimiento inverso. La
 * transaccion original conserva sus movimientos sin un solo cambio: lo que paso, paso,
 * y el extracto tiene que poder contar la historia completa — el cobro y su
 * devolucion, no un cobro que se desvanecio.
 *
 * <p>Cuatro ojos reales (P-13, R-BIL-27): son dos actos de dos personas, cada una con su
 * propio token. {@link #solicitar} guarda a quien lo pide; {@link #autorizar}, en otra
 * peticion, lo ejecuta con quien autoriza. Ningun actor sale del cuerpo de la peticion: un
 * reverso es la operacion con la que se puede sacar plata de cualquier cuenta sin que el
 * titular intervenga (R-SEG-04).
 *
 * <p><b>El mayor se corrige junto con la billetera (B-47, reglas 91.1.3 y 91.1.5).</b> Si la transaccion original
 * tiene asiento en el mayor, el reverso escribe su CONTRA-ASIENTO ({@link ContraAsientoDelReverso}) con CU-24 ({@code reversar}: inverso exacto,
 * {@code REVERSADO}, enlazado por {@code asiento_reversa_id}) en la MISMA transaccion de base que el espejo, y el
 * espejo nace apuntandolo, igual que el original. O se escriben los dos o ninguno. Una transaccion sin asiento (una
 * transferencia entre billeteras de personas) no lo tiene y su reverso tampoco: no se inventa uno. R-AUD-15 en la base
 * impide un segundo contra-asiento del mismo original aunque alguien lo intente por fuera de este caso de uso.
 */
@Service
public class CU14ReversarTransaccion {

    static final int MOTIVO_MINIMO = 20;

    private final Datos datos;
    private final ReversoRepositorio reversos;
    private final SolicitudReversoRepositorio solicitudes;
    private final CuentaBilleteraRepositorio cuentas;
    private final LibroDeBilletera libro;
    private final Outbox outbox;
    private final Reloj reloj;
    private final CargoDelReverso cargo;
    private final ContraAsientoDelReverso contra;
    private final DevolucionRepositorio devoluciones = new DevolucionRepositorio();
    private final LoQueSePuedeReversar reversable;
    private final DevolucionDeCuotaPorQr cuotaPorQr;
    private final FrenoDelReverso freno;

    public CU14ReversarTransaccion(
            Datos datos,
            ReversoRepositorio reversos,
            SolicitudReversoRepositorio solicitudes,
            CuentaBilleteraRepositorio cuentas,
            LibroDeBilletera libro,
            Outbox outbox,
            Reloj reloj,
            CargoDelReverso cargo,
            ContraAsientoDelReverso contra,
            DevolucionDeCuotaPorQr cuotaPorQr,
            FrenoDelReverso freno) {
        this.datos = datos;
        this.reversos = reversos;
        this.solicitudes = solicitudes;
        this.cuentas = cuentas;
        this.libro = libro;
        this.outbox = outbox;
        this.reloj = reloj;
        this.cargo = cargo;
        this.contra = contra;
        this.reversable = new LoQueSePuedeReversar(reversos, devoluciones);
        this.cuotaPorQr = cuotaPorQr;
        this.freno = freno;
    }

    /** Primer acto: registra la solicitud. {@code comprobados}: los que {@link InteresEnLaBilletera} vio que no son de quien pide. */
    @Transactional
    public SalidaSolicitud solicitar(EntradaReverso entrada, Ajenos comprobados, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        if (entrada.motivo() == null || entrada.motivo().trim().length() < MOTIVO_MINIMO) {
            // Un motivo de tres palabras no explica nada seis meses despues, que es
            // justo cuando alguien pregunta por que se le saco plata de la cuenta.
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 2), "El motivo del reverso tiene que explicar que paso, no resumirlo.");
        }
        return datos.conContexto(ctx, dsl -> {
            var previa = solicitudes.porClave(dsl, entrada.claveIdempotencia());
            if (previa.isPresent()) {
                return repetida(previa.get(), entrada, ctx);
            }
            reversable.exigirSinDevolver(dsl, reversable.exigir(dsl, entrada.transaccionOriginalId()));
            SinInteres.EN_EL_REVERSO.exigir(
                    reversos.titulares(dsl, entrada.transaccionOriginalId()), comprobados, Set.of(ctx.usuarioId()));
            var creada = solicitudes.crear(
                    dsl,
                    entrada.transaccionOriginalId(),
                    ctx.usuarioId(),
                    entrada.claveIdempotencia(),
                    entrada.tipo(),
                    entrada.motivo(),
                    ahora);
            if (creada.isEmpty()) {
                // Un reintento concurrente con la misma clave gano la carrera, o ya hay otra solicitud viva.
                return solicitudes
                        .porClave(dsl, entrada.claveIdempotencia())
                        .map(s -> repetida(s, entrada, ctx))
                        .orElseThrow(() -> new ErrorDeNegocio(
                                CodigoError.de(14, 1), "Esa transaccion ya tiene un reverso pendiente de autorizar."));
            }
            return new SalidaSolicitud(creada.get(), "SOLICITADA");
        });
    }

    /** Los negocios y grupos con billetera en la transaccion; se leen aparte porque a sus duenos se les pregunta afuera. */
    @Transactional(readOnly = true)
    public Ajenos porComprobar(UUID transaccionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> Ajenos.de(reversos.titulares(dsl, transaccionId)));
    }

    /** Los negocios de cuya billetera saldria plata al reversar: a esos se les pregunta el freno antes de autorizar. */
    @Transactional(readOnly = true)
    public Set<UUID> negociosQueDevuelven(UUID transaccionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> freno.negociosDebitados(dsl, reversos.original(dsl, transaccionId)));
    }

    /** Lo que la capa web compara antes del segundo acto: quien la pidio (CuatroOjos) y que transaccion reversaria. */
    @Transactional(readOnly = true)
    public PorAutorizar verSolicitud(UUID solicitudId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> solicitudes.ver(dsl, solicitudId))
                .map(s -> new PorAutorizar(s.solicitadaPor(), s.transaccionOriginalId()))
                .orElseThrow(() -> inexistente());
    }

    private static ErrorDeNegocio inexistente() {
        return new ErrorDeNegocio(CodigoError.de(14, 5), "Esa solicitud de reverso no existe.");
    }

    /**
     * Segundo acto: otra persona autoriza y el reverso se ejecuta, una sola vez.
     *
     * <p>Quien autoriza es {@code ctx.usuarioId()}, del token. La capa web ya lo comparo con
     * {@code CuatroOjos}; aca se vuelve a exigir porque el caso de uso no confia en quien lo
     * llama, y la base lo exige una tercera vez ({@code ck_solicitud_reverso_cuatro_ojos}). Ni quien pidio ni quien autoriza
     * puede tener una billetera en la transaccion (R-BIL-46, {@link SinInteres}): {@code comprobados} son los negocios y
     * grupos que {@link InteresEnLaBilletera} comprobo que no son de ninguno de los dos.
     */
    @Transactional
    public SalidaReverso autorizar(UUID solicitudId, Ajenos comprobados, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var solicitud = solicitudes.bloquear(dsl, solicitudId).orElseThrow(() -> inexistente());
            // AP-CU14-02 · R-SEG-04 · R-BIL-27.
            if (solicitud.solicitadaPor().equals(ctx.usuarioId()) || ctx.esSistema()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(14, 2), "Quien autoriza un reverso no puede ser quien lo solicita.");
            }
            if (!solicitud.pendiente()) {
                throw new ErrorDeNegocio(CodigoError.de(14, 5), "Esa solicitud de reverso ya fue resuelta.");
            }
            SinInteres.EN_EL_REVERSO.exigir(
                    reversos.titulares(dsl, solicitud.transaccionOriginalId()),
                    comprobados,
                    Set.of(solicitud.solicitadaPor(), ctx.usuarioId()));
            var salida = ejecutar(dsl, solicitud, ctx.usuarioId(), ctx, ahora);
            if (!solicitudes.marcarEjecutada(dsl, solicitud.id(), ctx.usuarioId(), salida.reversoId(), ahora)) {
                throw new ErrorDeNegocio(CodigoError.de(14, 5), "Otra autorizacion resolvio esa solicitud primero.");
            }
            return salida;
        });
    }

    private SalidaSolicitud repetida(Solicitud previa, EntradaReverso entrada, ContextoSesion ctx) {
        if (!previa.transaccionOriginalId().equals(entrada.transaccionOriginalId())
                || !previa.solicitadaPor().equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(CodigoError.de(14, 1), "La clave de idempotencia ya identifica otra solicitud.");
        }
        return new SalidaSolicitud(previa.id(), previa.estado());
    }

    private SalidaReverso ejecutar(
            DSLContext dsl, Solicitud solicitud, UUID autorizadaPor, ContextoSesion ctx, OffsetDateTime ahora) {
        var original = reversable.exigir(dsl, solicitud.transaccionOriginalId());

        // Las cuentas que el reverso va a tocar, bloqueadas en orden de identificador, como en la transferencia.
        Optional<UUID> persona = cuotaPorQr.quienRecibe(dsl, original);
        Stream.concat(original.patas().stream().map(ReversoRepositorio.Movimiento::cuentaId), persona.stream())
                .distinct()
                .sorted()
                .forEach(cuenta -> cuentas.bloquear(dsl, cuenta));

        // Otra vez: pudo devolverse por otra via entre el pedido y la autorizacion.
        reversable.exigirSinDevolver(dsl, original);
        // AP-CU14-07 · R-BIL-39: esa inversion ya se rescato; devolverla otra vez saldria del capital de otra persona.
        if (CapitalInvertido.sePagariaDosVeces(dsl, original.id())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 7),
                    "Esa inversion ya se rescato, entera o en parte: reversa primero el rescate y despues la inversion.");
        }

        // AP-CU14-03: si el espejo dejaria una cuenta en negativo, no se fuerza.
        // Se registra una obligacion de restitucion y el saldo NO baja de cero —
        // el error fue nuestro y la deuda queda a la vista, no escondida en un
        // saldo negativo que la persona no entiende.
        List<Pata> espejo = new ArrayList<>();
        boolean generaRestitucion = RestitucionDelReverso.haceFalta(dsl, cuentas, original);
        for (var pata : original.patas()) {
            espejo.add(new Pata(pata.cuentaId(), pata.sentidoInverso(), pata.monto(), "Reverso de: " + pata.glosa()));
        }

        if (generaRestitucion) {
            UUID reversoId = reversos.registrar(
                    dsl,
                    original.id(),
                    null,
                    autorizadaPor,
                    solicitud.tipo(),
                    solicitud.motivo(),
                    original.montoTotal(),
                    ahora);
            outbox.emitir(dsl, EventosDelReverso.restitucionRequerida(original, solicitud, reversoId, ctx));
            return new SalidaReverso(reversoId, null, true);
        }

        freno.exigir(dsl, original, solicitud.id(), ahora);

        // B-47 · el contra-asiento PRIMERO (como ConsumoDeAportes): el espejo nace ya enlazado a el, porque el libro es
        // append-only y enlazarlos despues exigiria un UPDATE. Misma transaccion: si algo falla, no queda ninguno.
        // Si ya habia uno exacto (R7-15) se adopta; si no es el inverso exacto, AP-CU14-06 (R7-18).
        Optional<UUID> contraAsiento = contra.resolver(dsl, original, solicitud, ctx);

        // La clave del libro sale de la solicitud: autorizar dos veces no puede asentar dos veces.
        UUID transaccionReverso = libro.registrarVinculada(
                dsl,
                UUID.randomUUID(),
                "REVERSO",
                "AJUSTE",
                original.id(),
                "API",
                original.montoTotal(),
                "reverso:" + solicitud.id(),
                Optional.of(autorizadaPor),
                espejo,
                new Vinculos(Optional.empty(), contraAsiento),
                ahora);

        devoluciones.anotar(dsl, original.id(), Via.REVERSO, original.montoTotal(), transaccionReverso);
        UUID reversoId = reversos.registrar(
                dsl,
                original.id(),
                transaccionReverso,
                autorizadaPor,
                solicitud.tipo(),
                solicitud.motivo(),
                original.montoTotal(),
                ahora);
        cargo.revertir(dsl, original, transaccionReverso, ctx);
        persona.ifPresent(billetera -> cuotaPorQr.aplicar(dsl, original, billetera, ctx, ahora));

        // B-47 / R5-17: la tercera fuente (aportes) converge por este evento; ver EventosDelReverso.
        outbox.emitir(
                dsl,
                EventosDelReverso.transaccionReversada(
                        original, solicitud, transaccionReverso, reversoId, contraAsiento, ctx));

        return new SalidaReverso(reversoId, transaccionReverso, false);
    }

    /** Sin autorizador: quien autoriza es otra peticion, con otro token. */
    public record EntradaReverso(String claveIdempotencia, UUID transaccionOriginalId, String tipo, String motivo) {}

    public record PorAutorizar(UUID solicitadaPor, UUID transaccionOriginalId) {}

    public record SalidaSolicitud(UUID solicitudId, String estado) {}

    public record SalidaReverso(UUID reversoId, UUID transaccionReversoId, boolean generaObligacionDeRestitucion) {}
}
