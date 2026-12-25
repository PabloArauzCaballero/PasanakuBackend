package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.aplicacion.CU40EvaluarLimites.EntradaLimites;
import bo.aportaya.nucleofinanciero.dominio.CondicionesDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.CondicionesDeRetiro.Veredicto;
import bo.aportaya.nucleofinanciero.dominio.CostoDeOperacion;
import bo.aportaya.nucleofinanciero.dominio.EstadoDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.MonitoreoDeRetiros;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetiroIgualRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import io.micrometer.core.instrument.Counter;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * La solicitud del retiro: valida, retiene y deja la orden. Vive aparte de {@link CU11RetirarSaldo}
 * (que la invoca dentro de su transaccion) para que ninguna de las dos piezas pase el limite de tamano.
 *
 * <p>Retencion primero, orden despues: al reves, entre una y otra la persona podria gastar el mismo saldo.
 */
public final class SolicitudDeRetiro {

    private static final String CONCEPTO = "RETIRO";
    private static final String MOTIVO_RETENCION = "COMISION_PENDIENTE";

    /** La misma ventana con que la app avisa de un pago igual. */
    private static final java.time.Duration VENTANA_DEL_IGUAL = java.time.Duration.ofMinutes(10);

    private final RetiroIgualRepositorio iguales = new RetiroIgualRepositorio();
    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final OrdenRetiroRepositorio ordenes;
    private final CU13RetenerSaldo retenciones;
    private final CU40EvaluarLimites limites;
    private final MonitoreoDeRetiros monitoreo;
    private final Outbox outbox;
    private final Reloj reloj;
    private final CupoDeRetiro cupo = new CupoDeRetiro();
    private final Counter retirosSolicitados;
    private final Counter retirosAutorizados;
    private final Counter retirosRechazados;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public SolicitudDeRetiro(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            OrdenRetiroRepositorio ordenes,
            CU13RetenerSaldo retenciones,
            CU40EvaluarLimites limites,
            MonitoreoDeRetiros monitoreo,
            Outbox outbox,
            Reloj reloj,
            Counter retirosSolicitados,
            Counter retirosAutorizados,
            Counter retirosRechazados) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.ordenes = ordenes;
        this.retenciones = retenciones;
        this.limites = limites;
        this.monitoreo = monitoreo;
        this.outbox = outbox;
        this.reloj = reloj;
        this.retirosSolicitados = retirosSolicitados;
        this.retirosAutorizados = retirosAutorizados;
        this.retirosRechazados = retirosRechazados;
    }

    /**
     * MKT Ola 2 (CU-149, D15): el retiro del saldo del SOCIO, con la misma secuencia que el de la persona —idempotencia
     * por (cuenta, clave), condiciones duras, limites, retencion primero y orden despues— sobre la cuenta
     * {@code SOCIO_COMERCIAL} y la cuenta del negocio. Quien llama ya autorizo al ADMIN por publicidad (la cuenta no es
     * de ninguna persona, por eso corre con el rol de sistema) y paso la bandera.
     *
     * <p>Diferencias con el de la persona, y nada mas: el titular se compara por socio (la cuenta del negocio es del
     * mismo socio y su titular coincide con la razon social y el NIT), y una cuenta del negocio que no esta VERIFICADO se
     * rechaza con AP-CU149-03 antes de las condiciones duras (la persona recibe AP-CU11-03 en ese caso).
     *
     * @param puedeSacar se llama con la billetera bloqueada y solo si el retiro es nuevo; lanza si no puede salir plata.
     */
    public CU11RetirarSaldo.SalidaRetiro solicitarDeSocio(
            CU11RetirarSaldo.EntradaRetiro entrada,
            UUID socioId,
            DestinoDelSocio destino,
            java.util.function.Consumer<org.jooq.DSLContext> puedeSacar,
            ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    var cuenta = cuentas.bloquear(dsl, entrada.cuentaBilleteraId())
                            .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(11, 1), "Esa billetera no existe."));
                    ordenes.bloquearIdempotencia(dsl, cuenta.id(), entrada.claveIdempotencia());
                    var yaExiste = ordenes.porClaveIdempotencia(dsl, cuenta.id(), entrada.claveIdempotencia());
                    if (yaExiste.isPresent()) {
                        var orden = ordenes.ver(dsl, yaExiste.get()).orElseThrow();
                        ReglasDeRetiro.exigirMismaSolicitud(orden, entrada);
                        return new CU11RetirarSaldo.SalidaRetiro(
                                orden.id(),
                                orden.estado(),
                                orden.costo(),
                                orden.neto(),
                                orden.retencionId().orElse(null));
                    }
                    puedeSacar.accept(dsl);
                    if (!entrada.esOtro()) {
                        exigirQueNoHayaUnoIgual(dsl, cuenta.id(), entrada, ahora);
                    }
                    if (!destino.verificada()) {
                        throw new ErrorDeNegocio(
                                CodigoError.de(149, 3),
                                "La cuenta del negocio todavia no esta verificada por un operador.");
                    }
                    Veredicto veredicto = CondicionesDeRetiro.evaluar(
                            new CondicionesDeRetiro.Situacion(
                                    entrada.mfaVerificado(),
                                    entrada.evidenciaMfaProvista(),
                                    cuenta.disponible(),
                                    entrada.monto(),
                                    socioId.equals(destino.socioId()) && destino.titularCoincide(),
                                    destino.verificada(),
                                    destino.bloqueadoHasta(),
                                    ordenes.hayBloqueoDeAutoridad(dsl, cuenta.id()),
                                    ordenes.encajeCumplido(dsl, cuenta.moneda().name())),
                            ahora);
                    if (!veredicto.permitido()) {
                        retirosRechazados.increment();
                        throw new ErrorDeNegocio(CodigosDeRetiro.de(veredicto.codigo()), veredicto.motivo());
                    }
                    return retenerYOrdenar(dsl, cuenta, entrada, destino.bloqueadoHasta(), ctx);
                }));
    }

    /** Lo que el retiro del socio sabe de su cuenta del negocio (de {@code instrumento_fondeo}). */
    public record DestinoDelSocio(
            UUID socioId, boolean verificada, boolean titularCoincide, Optional<OffsetDateTime> bloqueadoHasta) {}

    CU11RetirarSaldo.SalidaRetiro solicitar(
            CU11RetirarSaldo.EntradaRetiro entrada, ContextoSesion ctx, ResolucionDeRetiro resolucion) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var cuenta = cuentas.bloquear(dsl, entrada.cuentaBilleteraId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(11, 1), "Esa billetera no existe."));
            // BOLA: el rol correcto sobre la billetera ajena sigue siendo acceso indebido. Se comprueba
            // ANTES de tomar el lock de idempotencia, para que un tercero no ocupe el de otra persona.
            if (!ctx.usuarioId().equals(cuenta.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(11, 4), "Solo el titular puede retirar de esta billetera.");
            }
            ordenes.bloquearIdempotencia(dsl, cuenta.id(), entrada.claveIdempotencia());
            var yaExiste = ordenes.porClaveIdempotencia(dsl, cuenta.id(), entrada.claveIdempotencia());
            if (yaExiste.isPresent()) {
                // El replay devuelve el costo ALMACENADO en la orden, no el que trae la
                // entrada repetida: si el cotizador cambio entretanto, recotizar en el
                // replay le mostraria a la persona un costo distinto del que se le cobro.
                var orden = ordenes.ver(dsl, yaExiste.get()).orElseThrow();
                ReglasDeRetiro.exigirMismaSolicitud(orden, entrada);
                return new CU11RetirarSaldo.SalidaRetiro(
                        orden.id(),
                        orden.estado(),
                        orden.costo(),
                        orden.neto(),
                        orden.retencionId().orElse(null));
            }
            if (!entrada.esOtro()) {
                exigirQueNoHayaUnoIgual(dsl, cuenta.id(), entrada, ahora);
            }
            var instrumento = ordenes.instrumento(dsl, entrada.instrumentoDestinoId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(11, 4), "Esa cuenta de destino no existe."));

            // Las condiciones duras, todas juntas y en orden: primero lo que la
            // persona puede resolver, despues lo del sistema.
            Veredicto veredicto = ReglasDeRetiro.evaluarCondiciones(
                    cuenta,
                    instrumento,
                    entrada,
                    ordenes.hayBloqueoDeAutoridad(dsl, cuenta.id()),
                    ordenes.encajeCumplido(dsl, cuenta.moneda().name()),
                    ahora);
            if (!veredicto.permitido()) {
                retirosRechazados.increment();
                throw new ErrorDeNegocio(CodigosDeRetiro.de(veredicto.codigo()), veredicto.motivo());
            }

            resolucion.exigirAsentable(dsl, cuenta.id(), entrada.costo());

            return retenerYOrdenar(dsl, cuenta, entrada, instrumento.bloqueadoHasta(), ctx);
        });
    }

    /**
     * Condicion 181 · una app que perdio la respuesta y su clave vuelve a pedir lo mismo con otra. No se prohibe: se avisa, y si es
     * otro la persona lo dice. Con la billetera ya bloqueada, dos pedidos a la vez tambien se ven.
     */
    private void exigirQueNoHayaUnoIgual(
            org.jooq.DSLContext dsl, UUID cuenta, CU11RetirarSaldo.EntradaRetiro entrada, OffsetDateTime ahora) {
        iguales.buscar(dsl, cuenta, entrada.instrumentoDestinoId(), entrada.monto(), ahora.minus(VENTANA_DEL_IGUAL))
                .ifPresent(igual -> {
                    throw new ErrorDeNegocio(
                            CodigoError.de(11, 25),
                            "Ya pediste un retiro igual hace poco. No se pidio otro: si este es distinto, confirmalo.",
                            Map.of(
                                    "ordenRetiroId", igual.ordenId().toString(),
                                    "estado", igual.estado(),
                                    "pedidoEn", igual.pedidoEn().toInstant().toString()));
                });
    }

    /** Limites, retencion primero, orden despues, evento y metricas: igual para la persona y para el socio. */
    private CU11RetirarSaldo.SalidaRetiro retenerYOrdenar(
            org.jooq.DSLContext dsl,
            CuentaBilleteraRepositorio.Cuenta cuenta,
            CU11RetirarSaldo.EntradaRetiro entrada,
            Optional<OffsetDateTime> enfriamientoHasta,
            ContextoSesion ctx) {
        // Con la cuenta ya bloqueada, y el mismo instante para comparar y para anotar: quien espero el bloqueo no se
        // compara
        // contra el dia en que empezo a esperar.
        OffsetDateTime momento = reloj.ahora().atOffset(ZoneOffset.UTC);
        cupo.anotar(dsl, cuenta, momento, momento);
        limites.exigirDentroDe(
                dsl, new EntradaLimites(cuenta.id(), CONCEPTO, entrada.monto()), ctx, momento.toInstant());

        Dinero neto = CostoDeOperacion.netoDeRetiro(entrada.monto(), entrada.costo());

        // F2.L4.M01 (ADR-055/P-09, D5): sin doble aprobacion humana. Pasadas las condiciones duras, los limites
        // por ventana (CU-40) y el step-up, la orden nace AUTORIZADA en la MISMA transaccion de creacion — nunca
        // PENDIENTE→PAGADA directo. H3.S5.M2 (monitoreo): una alerta NO frena el retiro (no hay quien lo libere):
        // deja su motivo en la orden para Cumplimiento; si el monitoreo cae, el retiro falla cerrado (no sale).
        var alerta = monitoreo.evaluar(
                new MonitoreoDeRetiros.Retiro(cuenta.id(), entrada.instrumentoDestinoId(), entrada.monto()));
        EstadoDeRetiro estadoInicial = EstadoDeRetiro.AUTORIZADA;

        // El orden importa: la retencion ANTES de la orden. Al reves, entre una y
        // otra la persona podria gastar el mismo saldo en otra operacion.
        var retencion = retenciones.retenerDentroDe(
                dsl,
                new EntradaRetencion(
                        cuenta.id(),
                        entrada.monto(),
                        MOTIVO_RETENCION,
                        Optional.empty(),
                        Optional.of(
                                bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio.REFERENCIA_DE_RETIRO),
                        Optional.empty(),
                        Optional.empty()),
                ctx);

        UUID ordenId = ordenes.crear(
                dsl,
                cuenta.id(),
                entrada.instrumentoDestinoId(),
                retencion.retencionId(),
                ctx.usuarioId(),
                entrada.monto(),
                entrada.costo(),
                neto,
                entrada.mfaVerificado(),
                enfriamientoHasta,
                alerta.map(MonitoreoDeRetiros.Alerta::motivo),
                entrada.claveIdempotencia(),
                estadoInicial.name(),
                entrada.cotizacionId(),
                momento);
        cupo.anotar(dsl, cuenta, momento, momento);

        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.retiro_solicitado",
                        "orden_retiro",
                        ordenId,
                        Map.of(
                                "cuentaBilleteraId", cuenta.id().toString(),
                                "usuarioId", ctx.usuarioId().toString(),
                                "titularTipo", cuenta.titularTipo(),
                                "monto", entrada.monto().toString(),
                                "neto", neto.toString(),
                                "moneda", entrada.monto().moneda().name()),
                        UUID.fromString(ctx.traza().id())));

        retirosSolicitados.increment();
        retirosAutorizados.increment();

        return new CU11RetirarSaldo.SalidaRetiro(
                ordenId, estadoInicial.name(), entrada.costo(), neto, retencion.retencionId());
    }
}
