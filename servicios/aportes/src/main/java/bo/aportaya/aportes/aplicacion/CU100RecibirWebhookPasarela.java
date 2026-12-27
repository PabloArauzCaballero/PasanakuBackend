package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.InterpreteDeWebhook;
import bo.aportaya.aportes.dominio.InterpreteDeWebhook.EventoDePago;
import bo.aportaya.aportes.dominio.InterpreteDeWebhook.PayloadIlegible;
import bo.aportaya.aportes.dominio.MotivoSinAplicar;
import bo.aportaya.aportes.dominio.ProveedorDeSecretoWebhook;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ProveedorPagoRepositorio;
import bo.aportaya.aportes.infraestructura.WebhookRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.dominio.VerificadorDeFirmaWebhook;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-100 · Recibir el webhook de la pasarela (Q-02, DECIDIDA 2026-09-21).
 *
 * <p>Tres pasos, EN ORDEN, y ninguno se salta:
 *
 * <ol>
 *   <li>Firma (HMAC-SHA256 sobre timestamp + cuerpo crudo) y ventana temporal (+-5 minutos):
 *       si cualquiera de las dos falla, se responde igual (firma invalida) y no se
 *       escribe una sola fila — ni para auditar. Un atacante que prueba firmas no
 *       puede aprender nada del sistema mirando la base.
 *   <li>Deduplicación por {@code (proveedor_id, clave_idempotencia)}
 *       ({@code uq_webhook_idem}, invariante 7): el mismo evento entregado dos veces
 *       (la pasarela reintenta) no se reprocesa ni duplica el efecto financiero.
 *   <li>La regla de negocio: el monto y la moneda del evento tienen que coincidir con
 *       la orden o el {@code pago} de su referencia. Si no cuadran no se acredita
 *       "lo que vino" (regla 91.3.2 / `payments-qr-integration` §4.3), pero la plata
 *       entro: queda en {@link PagosSinAplicar}, con su asiento, hasta que se resuelva (CU-173).
 * </ol>
 *
 * <p>El formato del cuerpo es del proveedor: lo traduce {@link InterpreteDeWebhook} (puerto), de modo que este caso
 * de uso no cambia al enchufar la pasarela real.
 *
 * <p><b>Simplificación de alcance, declarada</b>: no existe en este repo la cadena
 * {@code orden_cobro → intento_pago} que describe la skill de pagos QR;
 * {@code CU21CobrarAporte} acredita de forma síncrona. Este caso de uso conecta el
 * webhook con el {@code pago} ya existente por su referencia de proveedor. Construir
 * la cadena asíncrona completa es una feature de producto fuera de este carril de
 * seguridad transversal (ver {@code idempotencia-scope.md} y
 * {@code carriles/PR4-seguridad.md} §H1.S2).
 */
@Service
public class CU100RecibirWebhookPasarela {

    private static final Logger BITACORA = LoggerFactory.getLogger(CU100RecibirWebhookPasarela.class);

    private static final String NO_CONFIRMA = "el aviso no confirma un pago";

    private final Datos datos;
    private final ProveedorPagoRepositorio proveedores;
    private final WebhookRepositorio webhooks;
    private final PagoRepositorio pagos;
    private final ProveedorDeSecretoWebhook secretos;
    private final Reloj reloj;
    private final InterpreteDeWebhook interprete;
    private final AcreditacionDeOrdenDeCobro ordenes;
    private final PagosSinAplicar sinAplicar;

    public CU100RecibirWebhookPasarela(
            Datos datos,
            ProveedorPagoRepositorio proveedores,
            WebhookRepositorio webhooks,
            PagoRepositorio pagos,
            ProveedorDeSecretoWebhook secretos,
            Reloj reloj,
            InterpreteDeWebhook interprete,
            AcreditacionDeOrdenDeCobro ordenes,
            PagosSinAplicar sinAplicar) {
        this.datos = datos;
        this.proveedores = proveedores;
        this.webhooks = webhooks;
        this.pagos = pagos;
        this.secretos = secretos;
        this.reloj = reloj;
        this.interprete = interprete;
        this.ordenes = ordenes;
        this.sinAplicar = sinAplicar;
    }

    @Transactional
    public Resultado recibir(Entrada entrada) {
        ContextoSesion ctx = ContextoSesion.deSistema(
                UUID.nameUUIDFromBytes("webhook-pasarela".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                new Traza(UUID.randomUUID().toString()));

        return datos.conContexto(ctx, dsl -> {
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

            // Paso 1 — firma y ventana. Sin distinguir "proveedor desconocido" de
            // "firma mala": las dos vuelven FIRMA_INVALIDA para no darle a quien
            // prueba una forma de descubrir que proveedores existen.
            var proveedor = proveedores.activoConWebhook(dsl, entrada.proveedorCodigo());
            if (proveedor.isEmpty()) {
                BITACORA.warn("webhook rechazado: proveedor sin soporte de webhook o inexistente");
                return Resultado.firmaInvalida();
            }
            var secreto = secretos.secretoDe(entrada.proveedorCodigo());
            if (secreto.isEmpty()
                    || !VerificadorDeFirmaWebhook.firmaValida(
                            entrada.timestamp(), entrada.cuerpoCrudo(), entrada.firma(), secreto.get())) {
                BITACORA.warn("webhook rechazado: firma invalida");
                return Resultado.firmaInvalida();
            }
            long timestamp;
            try {
                timestamp = Long.parseLong(entrada.timestamp().trim());
            } catch (NumberFormatException e) {
                BITACORA.warn("webhook rechazado: X-Timestamp no es un entero");
                return Resultado.firmaInvalida();
            }
            if (!VerificadorDeFirmaWebhook.dentroDeVentana(timestamp, ahora.toInstant())) {
                BITACORA.warn("webhook rechazado: fuera de la ventana de +-5 minutos");
                return Resultado.firmaInvalida();
            }

            // A partir de aca la firma esta verificada: recien ahora se lee el cuerpo.
            EventoDePago evento;
            try {
                evento = interprete.interpretar(entrada.cuerpoCrudo());
            } catch (PayloadIlegible e) {
                BITACORA.error("webhook con firma valida pero cuerpo no es JSON");
                return Resultado.descartado(null, "cuerpo no es JSON valido");
            }

            String claveEvento = evento.idEvento();
            String tipoEvento = evento.tipo();
            if (claveEvento == null || claveEvento.isBlank()) {
                BITACORA.error("webhook con firma valida pero sin idEvento");
                return Resultado.descartado(null, "falta idEvento");
            }

            // Paso 2 — deduplicacion por la MISMA identidad que ampara webhook_clave (global entre meses).
            var existente = webhooks.porClaveDeEvento(dsl, proveedor.get().id(), claveEvento);
            if (existente.isPresent()) {
                return Resultado.duplicado(existente.get().id(), existente.get().pagoId());
            }

            var registrado = webhooks.registrar(
                    dsl,
                    proveedor.get().id(),
                    tipoEvento == null ? "desconocido" : tipoEvento,
                    entrada.cuerpoCrudo(),
                    entrada.firma(),
                    claveEvento,
                    ahora);
            if (registrado.isEmpty()) {
                // Dos avisos simultaneos: el otro tomo la clave entre el SELECT y el INSERT. Quien perdio no inserta.
                var ganador = webhooks.porClaveDeEvento(dsl, proveedor.get().id(), claveEvento);
                return ganador.map(g -> Resultado.duplicado(g.id(), g.pagoId()))
                        .orElseGet(() -> Resultado.duplicado(null, null));
            }
            UUID webhookId = registrado.get();
            UUID traza = UUID.fromString(ctx.traza().id());

            // Solo un aviso que CONFIRMA el pago mueve dinero: el de rechazo tambien trae firma, orden e importe.
            if (!evento.confirmaPago()) {
                BITACORA.warn("webhook que no confirma un pago: queda guardado y no acredita nada, id={}", webhookId);
                webhooks.marcarProcesado(dsl, webhookId, "DESCARTADO", NO_CONFIRMA, null, ahora);
                return Resultado.descartado(webhookId, NO_CONFIRMA);
            }

            // Solo un aviso que CONFIRMA el pago mueve dinero: el de rechazo tambien trae firma, orden e importe.
            if (!evento.confirmaPago()) {
                BITACORA.warn("webhook que no confirma un pago: queda guardado y no acredita nada, id={}", webhookId);
                webhooks.marcarProcesado(dsl, webhookId, "DESCARTADO", NO_CONFIRMA, null, ahora);
                return Resultado.descartado(webhookId, NO_CONFIRMA);
            }

            // Paso 3 — la regla de negocio: nunca se acredita "lo que vino".
            String referencia = evento.referenciaProveedor();
            if (referencia != null) {
                var orden = ordenes.orden(dsl, referencia);
                if (orden.isPresent()) {
                    return procesarOrden(dsl, webhookId, orden.get(), evento, ahora, traza);
                }
            }
            var pagoOpt = referencia == null
                    ? java.util.Optional.<PagoRepositorio.PagoParaConciliar>empty()
                    : pagos.porReferenciaProveedor(dsl, referencia);
            // Un aviso de un pago ya registrado: solo lo confirma. Con otro importe, lo que vino no es ese pago.
            if (pagoOpt.isEmpty()
                    || evento.monto().isEmpty()
                    || !evento.monto().get().equals(pagoOpt.get().monto())) {
                return dejarSinAplicar(
                        dsl,
                        webhookId,
                        proveedor.get().id(),
                        java.util.Optional.empty(),
                        evento,
                        pagoOpt.isEmpty() ? MotivoSinAplicar.ORDEN_INEXISTENTE : MotivoSinAplicar.IMPORTE_DISTINTO,
                        ahora,
                        traza);
            }
            var pago = pagoOpt.get();
            webhooks.marcarProcesado(dsl, webhookId, "PROCESADO", null, pago.id(), ahora);
            return Resultado.procesado(webhookId, pago.id());
        });
    }

    /**
     * H3.S1.M2 / M3 · el pago contra una orden de cobro: monto y moneda EXACTOS. Dos eventos distintos sobre la misma orden
     * cobran una sola vez; el segundo queda sin aplicar. El cobro y el aviso por outbox los hace {@link AcreditacionDeOrdenDeCobro}.
     */
    private Resultado procesarOrden(
            org.jooq.DSLContext dsl,
            UUID webhookId,
            Orden orden,
            EventoDePago evento,
            OffsetDateTime ahora,
            UUID traza) {
        var r = ordenes.aplicar(dsl, orden, evento.monto(), ahora);
        if (!r.aplicada()) {
            return dejarSinAplicar(
                    dsl,
                    webhookId,
                    orden.proveedorId(),
                    java.util.Optional.of(orden),
                    evento,
                    r.motivo(),
                    ahora,
                    traza);
        }
        webhooks.marcarProcesado(dsl, webhookId, "PROCESADO", null, r.pagoId(), ahora);
        return Resultado.procesado(webhookId, r.pagoId());
    }

    private Resultado dejarSinAplicar(
            org.jooq.DSLContext dsl,
            UUID webhookId,
            UUID proveedorId,
            java.util.Optional<Orden> orden,
            EventoDePago evento,
            MotivoSinAplicar motivo,
            OffsetDateTime ahora,
            UUID traza) {
        sinAplicar.registrar(
                dsl, webhookId, proveedorId, orden, evento.referenciaProveedor(), evento.monto(), motivo, ahora, traza);
        webhooks.marcarProcesado(dsl, webhookId, "PROCESADO", "sin aplicar: " + motivo.texto(), null, ahora);
        return Resultado.sinAplicar(webhookId, motivo.texto());
    }

    public record Entrada(String proveedorCodigo, String cuerpoCrudo, String firma, String timestamp) {}

    /** {@code estado} nunca es null; {@code webhookId}/{@code pagoId}/{@code motivo} sí, segun el caso. */
    public record Resultado(Estado estado, UUID webhookId, UUID pagoId, String motivo) {

        public enum Estado {
            FIRMA_INVALIDA,
            PROCESADO,
            DUPLICADO,
            DESCARTADO,
            /** La plata entro y quedo registrada, pero no se pudo acreditar a una cuota (CU-173). */
            SIN_APLICAR
        }

        static Resultado firmaInvalida() {
            return new Resultado(Estado.FIRMA_INVALIDA, null, null, null);
        }

        static Resultado procesado(UUID webhookId, UUID pagoId) {
            return new Resultado(Estado.PROCESADO, webhookId, pagoId, null);
        }

        static Resultado duplicado(UUID webhookId, UUID pagoId) {
            return new Resultado(Estado.DUPLICADO, webhookId, pagoId, null);
        }

        static Resultado sinAplicar(UUID webhookId, String motivo) {
            return new Resultado(Estado.SIN_APLICAR, webhookId, null, motivo);
        }

        static Resultado descartado(UUID webhookId, String motivo) {
            return new Resultado(Estado.DESCARTADO, webhookId, null, motivo);
        }
    }
}
