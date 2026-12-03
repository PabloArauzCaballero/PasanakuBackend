package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.ReintentoDeDesembolso;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.FondeoRepositorio;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

/**
 * CU-28 · Emitir la orden de desembolso y ejecutar el intento.
 *
 * <p>Aca sale la plata. Tres barreras: **una orden viva por entrega** (R-DES-01), **ninguna a cuenta sin verificar**
 * (R-DES-02), y **los errores definitivos no se reintentan**. Insistir contra una cuenta que no existe no la crea: solo
 * demora el momento en que alguien mira el caso, mientras la plata del beneficiario sigue retenida.
 *
 * <p>El saldo lo mueve {@code nucleo-financiero} (invariante 12): este servicio emite
 * la orden y anota que contesto el proveedor.
 */
@Service
public class CU28EmitirDesembolso {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(CU28EmitirDesembolso.class);
    private final Datos datos;
    private final DesembolsoRepositorio desembolsos;
    private final EntregaRepositorio entregas;
    private final CuentaDestinoRepositorio cuentas;
    private final CondicionesDeEmision condiciones;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int intentosMaximos;
    private final Duration baseDeEspera;
    private final RetencionEnVuelo retencion;
    private final PagoSobreOrdenCerrada cerrada;
    private final AcreditacionDePago acreditacion;
    private final RecaudoDelPozo recaudos;
    private final TransactionOperations transaccion;

    public CU28EmitirDesembolso(
            Datos datos,
            DesembolsoRepositorio desembolsos,
            EntregaRepositorio entregas,
            CuentaDestinoRepositorio cuentas,
            FondeoRepositorio fondeos,
            ExigenciaDeStepUp stepUp,
            RetencionDeOrdenRepositorio retenciones,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.desembolso.intentos-maximos}") int intentosMaximos,
            @Value("${aportaya.desembolso.espera-entre-intentos}") Duration baseDeEspera,
            @Value("${aportaya.incidencia-cuenta-destino.sla}") Duration slaDeLaRetencion,
            RecaudoDelPozo recaudos,
            TransactionOperations transaccion) {
        this.datos = datos;
        this.desembolsos = desembolsos;
        this.entregas = entregas;
        this.cuentas = cuentas;
        this.condiciones = new CondicionesDeEmision(entregas, cuentas, fondeos, desembolsos, stepUp);
        this.outbox = outbox;
        this.reloj = reloj;
        this.intentosMaximos = intentosMaximos;
        this.baseDeEspera = baseDeEspera;
        this.retencion = new RetencionEnVuelo(desembolsos, retenciones, (int) slaDeLaRetencion.toHours());
        this.cerrada = new PagoSobreOrdenCerrada(retenciones, retencion, (int) slaDeLaRetencion.toHours());
        this.acreditacion = new AcreditacionDePago(desembolsos, entregas, outbox);
        this.recaudos = recaudos;
        this.transaccion = transaccion;
    }

    /**
     * Emite la orden. NO es {@code @Transactional} a proposito (EJEC-20b, R20-01): justo antes de que salga la plata se le
     * vuelve a preguntar el recaudo del periodo a su dueño, {@code aportes} (regla 98.4.2), y esa pregunta va FUERA de
     * toda transaccion (invariante 6). Tres pasos: (1) lectura corta del periodo de la entrega; (2) la
     * consulta remota; (3) la escritura, en su propia transaccion, con el recaudo recien leido como precondicion
     * ({@link CondicionesDeEmision}). Llamado dentro de una transaccion ajena, los pasos 1 y 3 se unen a ella.
     */
    public SalidaOrden emitir(EntradaOrden entrada, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, CodigoError.de(28, 14)); // H9: antes de la base
        var periodo = transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            // El reintento idempotente no vuelve a preguntar: devuelve la orden que ya existe (paso 3).
            if (desembolsos.porClave(dsl, entrada.entregaId(), entrada.claveIdempotencia()).isPresent()) {
                return java.util.Optional.<UUID>empty();
            }
            return entregas.ver(dsl, entrada.entregaId()).map(EntregaRepositorio.Entrega::periodoId);
        }));
        java.util.Optional<RecaudoDelPozo.Recaudo> recaudo = periodo.flatMap(recaudos::consultar);
        return transaccion.execute(t -> emitirConRecaudo(entrada, recaudo, ctx));
    }

    private SalidaOrden emitirConRecaudo(
            EntradaOrden entrada, java.util.Optional<RecaudoDelPozo.Recaudo> recaudo, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            // Invariante 7 · R-DES-01: la clave se valida ANTES de escribir. El reintento con la misma clave
            // devuelve la orden que ya existe sin pedir otra firma: la evidencia step-up ya se gasto en el primero.
            var repetida = desembolsos.porClave(dsl, entrada.entregaId(), entrada.claveIdempotencia());
            if (repetida.isPresent()) {
                var previa = repetida.get();
                // Regla 90.2.1: la clave de idempotencia no se loguea; la orden ya la identifica.
                BITACORA.info("CU-28 · Orden de desembolso reintento idempotente: orden={}", previa.id());
                return new SalidaOrden(previa.id(), previa.estado(), previa.claveIdempotencia(), 0, false);
            }

            // Las precondiciones de la emision, en orden: autorizada, R1, step-up, cuenta, medida, R2 y orden viva.
            var listas = condiciones.comprobar(dsl, entrada, recaudo, ctx, ahora);
            var entrega = listas.entrega();
            var cuenta = listas.cuenta();
            if (!entregas.marcarEjecutor(dsl, entrega.id(), ctx.usuarioId(), entrega.version())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(28, 1), "La entrega cambio mientras se emitia la orden: volve a intentarlo.");
            }

            UUID ordenId;
            try {
                ordenId = desembolsos.emitir(
                        dsl,
                        entrada.entregaId(),
                        entrada.proveedorId(),
                        entrada.cuentaDestinoId(),
                        entrega.neto(),
                        entrada.glosa(),
                        entrada.claveIdempotencia());
            } catch (org.jooq.exception.DataAccessException rechazo) {
                throw CondicionesDeEmision.traducir(rechazo);
            }

            UUID intentoId = desembolsos.registrarIntento(dsl, ordenId, 1, ahora, null, "PENDIENTE", null, null, null);
            desembolsos.cambiarEstado(dsl, ordenId, List.of("CREADA"), "ENVIADA_A_PROVEEDOR");

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "entregas.desembolso_ordenado",
                            "orden_desembolso",
                            ordenId,
                            Map.of(
                                    "entregaId", entrada.entregaId().toString(),
                                    "monto", entrega.neto().toString(),
                                    "cuentaEnmascarada", cuenta.enmascarado(),
                                    "intentoId", intentoId.toString()),
                            UUID.fromString(ctx.traza().id())));

            BITACORA.info("CU-28 · Orden de desembolso emitida: orden={}, entrega={}", ordenId, entrada.entregaId());
            return new SalidaOrden(ordenId, "ENVIADA_A_PROVEEDOR", entrada.claveIdempotencia(), 1, true);
        });
    }

    /**
     * Anota lo que contesto el proveedor.
     *
     * <p>La llamada al proveedor la hace quien orquesta, **fuera de esta transaccion**
     * (invariante 6). Aca se registra el resultado y se decide si hay reintento.
     */
    @Transactional
    public SalidaIntento anotarRespuesta(EntradaRespuesta entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var orden = desembolsos
                    .bloquear(dsl, entrada.ordenId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(28, 5), "Esa orden no existe."));

            if ("ACREDITADA".equals(orden.estado())) {
                cerrada.otraReferencia(dsl, orden, entrada, ahora); // R10-37: otro pago sobre una ya acreditada
                return new SalidaIntento(null, orden.estado(), 0, null, false);
            }
            if ("RECHAZADA".equals(orden.estado())) {
                return cerrada.sobreRechazada(dsl, orden, entrada, ahora); // H19: el pago no se pierde en silencio
            }
            // R10-37: el monto que el proveedor dice haber pagado no es el de la orden: no se acredita, se concilia.
            if (retencion.montoDistinto(orden, entrada)) {
                return retencion.pagoDiscrepante(dsl, orden, entrada, ahora);
            }
            // R10-37 / R10-40: la RETENIDA por desenlace desconocido (o con la anulacion pedida) cuyo pago confirma el
            // proveedor sobre una cuenta apta.
            if (retencion.conciliable(dsl, orden, entrada)) {
                return retencion.conciliar(
                        dsl,
                        orden,
                        entrada,
                        ahora,
                        () -> acreditacion.acreditar(dsl, orden, entrada, ctx, ahora, RetencionEnVuelo.CONCILIABLES));
            }
            // R10-18: una orden detenida no se mueve, y la cuenta se vuelve a mirar antes de acreditar o reintentar.
            if (RetencionEnVuelo.detenida(orden.estado())) {
                return retencion.sobreDetenida(dsl, orden, entrada, ahora);
            }
            var noApta = retencion.motivoNoApta(dsl, orden);
            if (entrada.exitoso() && noApta.isPresent()) {
                return retencion.pagoRetenido(dsl, orden, entrada, noApta.get(), ahora);
            }
            if (entrada.exitoso()) {
                return acreditacion.acreditar(dsl, orden, entrada, ctx, ahora, RetencionEnVuelo.VIVAS);
            }

            // AP-CU28-06: un error definitivo no se reintenta. La cuenta cerrada no se
            // reabre porque insistamos, y el beneficiario merece enterarse hoy.
            int numero = desembolsos.intentosDe(dsl, orden.id());
            var reintento = ReintentoDeDesembolso.siguiente(
                    entrada.codigoError(), numero, intentosMaximos, baseDeEspera, ahora);
            if (reintento.isPresent() && noApta.isPresent()) { // R10-18: no se reintenta hacia una cuenta no apta
                return retencion.reintentoRetenido(dsl, orden, entrada, noApta.get(), ahora);
            }
            if (desembolsos
                    .cerrarIntentoPendiente(
                            dsl,
                            orden.id(),
                            ahora,
                            ReintentoDeDesembolso.resultadoDelFallo(entrada.codigoError()),
                            entrada.codigoError(),
                            entrada.mensajeProveedor(),
                            reintento.orElse(null))
                    .isEmpty()) {
                // No habia intento abierto: el proveedor contesto algo que no se le pidio. Se registra igual,
                // porque perder esa respuesta seria perder la unica noticia que hay de esa plata.
                desembolsos.registrarIntento(
                        dsl,
                        orden.id(),
                        numero + 1,
                        entrada.iniciado(),
                        ahora,
                        ReintentoDeDesembolso.resultadoDelFallo(entrada.codigoError()),
                        entrada.codigoError(),
                        entrada.mensajeProveedor(),
                        reintento.orElse(null));
            }

            if (reintento.isEmpty() && retencion.desenlaceDesconocido(dsl, orden)) {
                // R10-33: sin siguiente intento, pero alguno pudo pagarse: «no se si pague» no es «no pague».
                return retencion.agotadaSinDesenlace(dsl, orden, numero, ahora);
            }
            if (reintento.isEmpty()) {
                desembolsos.cambiarEstado(
                        dsl, orden.id(), List.of("CREADA", "ENVIADA_A_PROVEEDOR", "EN_PROCESO"), "RECHAZADA");
                // La entrega vuelve a estar autorizada y el saldo se libera: el
                // beneficiario tiene que poder corregir su cuenta y volver a intentar.
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "entregas.desembolso_rechazado",
                                "orden_desembolso",
                                orden.id(),
                                Map.of(
                                        "entregaId", orden.entregaId().toString(),
                                        "codigoError", String.valueOf(entrada.codigoError()),
                                        "definitivo",
                                                Boolean.toString(
                                                        ReintentoDeDesembolso.esDefinitivo(entrada.codigoError())),
                                        "monto", orden.monto().toString()),
                                UUID.fromString(ctx.traza().id())));
                return new SalidaIntento(orden.id(), "RECHAZADA", numero, null, true);
            }

            desembolsos.cambiarEstado(
                    dsl, orden.id(), List.of("CREADA", "ENVIADA_A_PROVEEDOR", "EN_PROCESO"), "EN_PROCESO");
            return new SalidaIntento(orden.id(), "EN_PROCESO", numero, reintento.get(), true);
        });
    }

    /**
     * Sin {@code saldoRetenido} desde EJEC10 (R2): lo calcula el servidor. {@code evidenciaMfa} es el JWT de step-up
     * de quien emite (B-20), opcional en la convivencia declarada por {@link ExigenciaDeStepUp}.
     */
    public record EntradaOrden(
            UUID entregaId,
            UUID proveedorId,
            UUID cuentaDestinoId,
            String glosa,
            String claveIdempotencia,
            boolean retenidaPorMedida,
            String evidenciaMfa) {}

    /** El titular de la cuenta de destino, para preguntar por su medida fuera de la transaccion de emitir. */
    @Transactional(readOnly = true)
    public java.util.Optional<UUID> titularDeLaCuenta(UUID cuentaDestinoId, ContextoSesion ctx) {
        return datos.conContexto(
                ctx, dsl -> cuentas.ver(dsl, cuentaDestinoId).map(CuentaDestinoRepositorio.Cuenta::usuarioId));
    }

    public record SalidaOrden(UUID ordenId, String estado, String claveIdempotencia, int intentos, boolean esNueva) {}

    /** {@code montoAcreditado}: lo que el proveedor dice haber pagado (2.10.0, opcional; R10-37). */
    public record EntradaRespuesta(
            UUID ordenId,
            OffsetDateTime iniciado,
            boolean exitoso,
            String referenciaProveedor,
            String codigoError,
            String mensajeProveedor,
            Dinero montoAcreditado) {

        public EntradaRespuesta(
                UUID ordenId,
                OffsetDateTime iniciado,
                boolean exitoso,
                String referenciaProveedor,
                String codigoError,
                String mensajeProveedor) {
            this(ordenId, iniciado, exitoso, referenciaProveedor, codigoError, mensajeProveedor, null);
        }
    }

    public record SalidaIntento(
            UUID ordenId, String estado, int numeroIntento, OffsetDateTime reintentableEn, boolean esNuevo) {}
}
