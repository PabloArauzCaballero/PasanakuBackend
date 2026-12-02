package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.AsientoDeEntrega;
import bo.aportaya.entregas.dominio.ReintentoDeDesembolso;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.FondeoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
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

/**
 * CU-28 · Emitir la orden de desembolso y ejecutar el intento.
 *
 * <p>Aca sale la plata. Tres barreras: **una orden viva por entrega** (R-DES-01),
 * **ninguna a cuenta sin verificar** (R-DES-02), y **los errores definitivos no se
 * reintentan**. Insistir contra una cuenta que no existe no la crea: solo demora el
 * momento en que alguien mira el caso, mientras la plata del beneficiario sigue
 * retenida.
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
    private final FondeoRepositorio fondeos;
    private final ExigenciaDeStepUp stepUp;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int intentosMaximos;
    private final Duration baseDeEspera;

    public CU28EmitirDesembolso(
            Datos datos,
            DesembolsoRepositorio desembolsos,
            EntregaRepositorio entregas,
            CuentaDestinoRepositorio cuentas,
            FondeoRepositorio fondeos,
            ExigenciaDeStepUp stepUp,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.desembolso.intentos-maximos}") int intentosMaximos,
            @Value("${aportaya.desembolso.espera-entre-intentos}") Duration baseDeEspera) {
        this.datos = datos;
        this.desembolsos = desembolsos;
        this.entregas = entregas;
        this.cuentas = cuentas;
        this.fondeos = fondeos;
        this.stepUp = stepUp;
        this.outbox = outbox;
        this.reloj = reloj;
        this.intentosMaximos = intentosMaximos;
        this.baseDeEspera = baseDeEspera;
    }

    @Transactional
    public SalidaOrden emitir(EntradaOrden entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            // Invariante 7 · R-DES-01: la clave se valida ANTES de escribir. El reintento con la misma clave devuelve
            // la
            // orden que ya existe sin pedir otra firma: la evidencia step-up ya se gasto en el primer intento.
            var repetida = desembolsos.porClave(dsl, entrada.entregaId(), entrada.claveIdempotencia());
            if (repetida.isPresent()) {
                var previa = repetida.get();
                // Regla 90.2.1: la clave de idempotencia no se loguea; la orden ya la identifica.
                BITACORA.info("CU-28 · Orden de desembolso reintento idempotente: orden={}", previa.id());
                return new SalidaOrden(previa.id(), previa.estado(), previa.claveIdempotencia(), 0, false);
            }

            // Con candado: dos emisiones de la misma entrega se ponen en fila (la segunda ve la orden viva).
            var entrega = entregas.bloquear(dsl, entrada.entregaId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(28, 1), "Esa entrega no existe."));
            // AP-CU28-01: no se desembolsa una entrega sin autorizar. La autorizacion
            // es la firma de que alguien reviso que corresponde pagarle a esa persona.
            if (!"AUTORIZADA".equals(entrega.estado())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(28, 1), "La entrega esta " + entrega.estado() + ": todavia no se desembolsa.");
            }
            // AP-CU22-04 · R-SEG-04 (R1, EJEC10): quien autorizo no emite. La pantalla no es barrera (regla 95.6.1):
            // se decide aca, y la base lo respalda con ck_entrega_segregacion al anotar ejecutada_por.
            if (ctx.usuarioId().equals(entrega.autorizadaPor())) {
                throw segregacionIncumplida();
            }

            stepUp.exigir(
                    dsl,
                    ctx,
                    entrada.entregaId(),
                    entrada.evidenciaMfa(),
                    ExigenciaDeStepUp.Acto.EMITIR_DESEMBOLSO,
                    ahora);

            var cuenta = cuentas.ver(dsl, entrada.cuentaDestinoId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(28, 2), "Esa cuenta de destino no existe."));
            // AP-CU28-02 · R-DES-02: la BASE tambien lo impide
            // (tg_orden_desembolso_cuenta_verificada); se comprueba aca para que sea
            // una regla de negocio con su mensaje y no un error 500.
            if (!cuenta.estaVerificada()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(28, 2), "No se ordena un desembolso a una cuenta sin verificar.");
            }
            // La ventana de enfriamiento sigue corriendo: verificada no es utilizable.
            if (cuenta.bloqueadaHasta() != null && ahora.isBefore(cuenta.bloqueadaHasta())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(28, 2),
                        "Esa cuenta esta en su ventana de enfriamiento hasta " + cuenta.bloqueadaHasta() + ".");
            }
            // AP-CU28-08 · CU-134 (D-11): con medida vigente la entrega sigue AUTORIZADA y retenida hasta que se
            // levante. La consulta a identidad la hizo quien orquesta, fuera de esta transaccion.
            if (entrada.retenidaPorMedida()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(28, 8),
                        "La entrega queda retenida: hay una medida vigente sobre la cuenta del beneficiario,"
                                + " o no se pudo confirmar que no la haya.");
            }
            // AP-CU28-04 (R2, EJEC10): sin el saldo retenido, desembolsar seria pagar con plata que todavia puede
            // gastarse en otra cosa. Lo decide el SERVIDOR desde su fuente (el fondeo del pozo de ESTA entrega,
            // afirmado por aportes), nunca un booleano del pedido (regla 90.1.7, 91.1.5).
            if (!saldoRetenido(dsl, entrega)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(28, 4),
                        "El saldo de la entrega no esta retenido: su pozo no esta fondeado y completo, no se ordena el"
                                + " pago.");
            }
            // AP-CU28-09 · R-DES-01: una orden VIVA por entrega. El indice unico es la barrera; esto da el codigo y el
            // mensaje del contrato antes de chocar contra el.
            var viva = desembolsos.vivaDe(dsl, entrada.entregaId());
            if (viva.isPresent()) {
                throw new OrdenVivaExistente(viva.get().id());
            }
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
                throw traducir(rechazo);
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

            BITACORA.info(
                    "CU-28 · Orden de desembolso emitida: orden={}, entrega={}, monto={}",
                    ordenId,
                    entrada.entregaId(),
                    entrega.neto());
            return new SalidaOrden(ordenId, "ENVIADA_A_PROVEEDOR", entrada.claveIdempotencia(), 1, true);
        });
    }

    /**
     * El pozo de ESTA entrega esta cobrado y reservado para ella: su fondeo esta FONDEADO, sin pendiente, en la moneda
     * de la entrega y cubre su neto (confirmado + fondo mutual + empresa). Una entrega sin fondeo (liquidada por el
     * camino retirado en F1.L2.M09) no tiene nada que lo afirme. La retencion en el mayor de nucleo-financiero no tiene
     * consulta publicada: queda registrada como pendiente de contrato (A1 del plan de EJEC10).
     */
    private boolean saldoRetenido(org.jooq.DSLContext dsl, EntregaRepositorio.Entrega entrega) {
        return fondeos.deLaEntrega(dsl, entrega.id())
                .filter(f -> "FONDEADO".equals(f.estado()))
                .map(FondeoRepositorio.Fondeo::cifras)
                .filter(c -> c.pendiente().esCero())
                .filter(c -> c.pozo().moneda() == entrega.neto().moneda())
                .map(c -> !c.confirmado()
                        .mas(c.cubiertoMutual())
                        .mas(c.cubiertoEmpresa())
                        .esMenorQue(entrega.neto()))
                .orElse(false);
    }

    private static ErrorDeNegocio segregacionIncumplida() {
        return new ErrorDeNegocio(
                CodigoError.de(22, 4),
                "Quien autorizo la entrega no emite su orden de desembolso: la tiene que emitir otra persona.");
    }

    /** Lo que rechaza la base, con el codigo del contrato; lo demas sigue su camino (409 o 500 del manejador comun). */
    private static RuntimeException traducir(org.jooq.exception.DataAccessException rechazo) {
        String mensaje = String.valueOf(rechazo.getMessage());
        if (mensaje.contains("uq_orden_desembolso_entrega_viva")) {
            return new OrdenVivaExistente(null);
        }
        if (mensaje.contains("ck_entrega_segregacion")) {
            return segregacionIncumplida();
        }
        return rechazo;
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

            if ("ACREDITADA".equals(orden.estado()) || "RECHAZADA".equals(orden.estado())) {
                return new SalidaIntento(null, orden.estado(), 0, null, false);
            }

            if (entrada.exitoso()) {
                // Se CIERRA el intento en curso, no se agrega otro: un intento es una
                // fila. Agregar una al contestar convertiria un intento en dos, y el
                // conteo que decide si se reintenta dejaria de significar algo.
                int numero = desembolsos
                        .cerrarIntentoPendiente(
                                dsl, orden.id(), ahora, "EXITOSO", null, entrada.mensajeProveedor(), null)
                        .orElseGet(() -> desembolsos.intentosDe(dsl, orden.id()));
                desembolsos.acreditar(dsl, orden.id(), entrada.referenciaProveedor(), ahora);

                var entrega = entregas.bloquear(dsl, orden.entregaId()).orElseThrow();
                entregas.cambiarEstado(
                        dsl,
                        entrega.id(),
                        entrega.estado(),
                        List.of("AUTORIZADA", "EN_PROCESO_DESEMBOLSO"),
                        "ENTREGADA",
                        entrega.version(),
                        "El proveedor acredito el desembolso: referencia " + entrada.referenciaProveedor(),
                        RegistroDelFondeo.autorDe(ctx),
                        ahora);

                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "entregas.desembolso_acreditado",
                                "orden_desembolso",
                                orden.id(),
                                Map.of(
                                        "entregaId", orden.entregaId().toString(),
                                        "referenciaProveedor", entrada.referenciaProveedor(),
                                        "monto", orden.monto().toString(),
                                        "moneda", orden.monto().moneda().name(),
                                        // El mayor lo escribe nucleo-financiero: aca solo viaja la propuesta que
                                        // cuadra.
                                        "asiento", new AsientoDeEntrega(orden.entregaId(), orden.monto()).comoCarga()),
                                UUID.fromString(ctx.traza().id())));

                return new SalidaIntento(orden.id(), "ACREDITADA", numero, null, true);
            }

            // AP-CU28-06: un error definitivo no se reintenta. La cuenta cerrada no se
            // reabre porque insistamos, y el beneficiario merece enterarse hoy.
            int numero = desembolsos.intentosDe(dsl, orden.id());
            var reintento = ReintentoDeDesembolso.siguiente(
                    entrada.codigoError(), numero, intentosMaximos, baseDeEspera, ahora);
            if (desembolsos
                    .cerrarIntentoPendiente(
                            dsl,
                            orden.id(),
                            ahora,
                            "FALLIDO",
                            entrada.codigoError(),
                            entrada.mensajeProveedor(),
                            reintento.orElse(null))
                    .isEmpty()) {
                // No habia intento abierto: el proveedor contesto algo que no se le
                // pidio. Se registra igual, porque perder esa respuesta seria perder
                // la unica noticia que hay de esa plata.
                desembolsos.registrarIntento(
                        dsl,
                        orden.id(),
                        numero + 1,
                        entrada.iniciado(),
                        ahora,
                        "FALLIDO",
                        entrada.codigoError(),
                        entrada.mensajeProveedor(),
                        reintento.orElse(null));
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

    public record EntradaRespuesta(
            UUID ordenId,
            OffsetDateTime iniciado,
            boolean exitoso,
            String referenciaProveedor,
            String codigoError,
            String mensajeProveedor) {}

    public record SalidaIntento(
            UUID ordenId, String estado, int numeroIntento, OffsetDateTime reintentableEn, boolean esNuevo) {}
}
