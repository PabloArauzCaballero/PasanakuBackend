package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.erp.infraestructura.CobranzasRepositorio;
import bo.aportaya.erp.infraestructura.NotasDeCreditoRepositorio;
import bo.aportaya.erp.infraestructura.NotasDeCreditoRepositorio.Nota;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-114 → CU-104 · la correccion de una factura de publicidad baja su cuenta por cobrar con una nota de credito (R-CTB-59), y el
 * libro recibe el hecho para su asiento inverso. La cuenta no se toca.
 *
 * <p><b>Las dos personas son las de publicidad</b>: el evento solo sale cuando otra aprobo lo que la primera pidio (R-PUB-53).
 * Aca no hay ruta para emitir una a mano.
 *
 * <p><b>Una vez</b>: la nota lleva el identificador de la correccion. Repetida, no hace nada; con otros datos, se rechaza.
 *
 * <p><b>Si dejaria un saldo a favor, no entra</b>: el mensaje va a la cola muerta, la cuenta no se cobra y Contabilidad decide. Cuando la cuenta lo
 * admite (se anulo el cobro, CU-210), el mismo mensaje se reprocesa.
 */
@Service
@ConditionalOnProperty(name = CuentaPorFacturaDePublicidad.INTERRUPTOR, havingValue = "true")
public class NotaDeCreditoDePublicidad {

    private final Datos datos;
    private final CobranzasRepositorio cobranzas;
    private final NotasDeCreditoRepositorio notas;
    private final Outbox outbox;
    private final Reloj reloj;

    public NotaDeCreditoDePublicidad(
            Datos datos, CobranzasRepositorio cobranzas, NotasDeCreditoRepositorio notas, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.cobranzas = cobranzas;
        this.notas = notas;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /**
     * Deja dicho que la factura se corrigio, en su propia transaccion: queda aunque la nota no entre. Publicidad ya puede
     * volver a facturar ese consumo, asi que la cuenta vieja no se cobra mientras tanto.
     */
    @Transactional
    public void anotar(Correccion correccion, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            notas.anotarCorreccion(
                    dsl,
                    correccion.ajusteId(),
                    correccion.facturaId(),
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            return null;
        });
    }

    @Transactional
    public Resultado emitir(Correccion correccion, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            // La correccion viaja por otro tema que la factura: puede llegar antes que su cuenta. Se reintenta.
            var cuenta = cobranzas
                    .importeDelOrigen(dsl, CuentaPorFacturaDePublicidad.ORIGEN, correccion.facturaId())
                    .flatMap(c -> cobranzas.bloqueada(dsl, c.cuentaId()))
                    .orElseThrow(() -> new IllegalStateException(
                            "La factura %s todavia no tiene su cuenta".formatted(correccion.facturaId())));
            var nota = new Nota(
                    correccion.ajusteId(),
                    cuenta.id(),
                    correccion.monto(),
                    correccion.moneda().name());
            var previa = notas.nota(dsl, correccion.ajusteId());
            if (previa.isPresent()) {
                if (!mismos(previa.get(), nota)) {
                    throw new NotaQueNoEntra("ya se emitio con otros datos", correccion);
                }
                return Resultado.YA_EMITIDA;
            }
            if (!cuenta.moneda().equals(nota.moneda())) {
                throw new NotaQueNoEntra("su cuenta es en otra moneda", correccion);
            }
            if (cuenta.conAnulacion()) {
                throw new NotaQueNoEntra("su cuenta esta anulada o por anularse", correccion);
            }
            if (cuenta.saldoCon(cuenta.montoCobrado()).compareTo(nota.monto()) < 0) {
                throw new NotaQueNoEntra("dejaria un saldo a favor, lo decide Contabilidad", correccion);
            }
            notas.emitir(dsl, nota, reloj.ahora().atOffset(ZoneOffset.UTC));
            InformarAlLibro.informar(
                    outbox,
                    dsl,
                    HechoContable.notaDeCredito(
                            nota.id(), reloj.hoy(), nota.moneda(), nota.monto(), cuenta.procedencia()),
                    ctx);
            // Publicidad recien vuelve a facturar ese consumo cuando la nota entro: si no entra, no se cobra dos veces.
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "erp.nota_de_publicidad_emitida",
                            "cuenta_por_cobrar",
                            cuenta.id(),
                            Map.of(
                                    "cuentaPorCobrarId", cuenta.id().toString(),
                                    "facturaPublicidadId",
                                            correccion.facturaId().toString()),
                            UUID.fromString(ctx.traza().id())));
            return Resultado.EMITIDA;
        });
    }

    private static boolean mismos(Nota una, Nota otra) {
        return una.cuentaId().equals(otra.cuentaId())
                && una.monto().compareTo(otra.monto()) == 0
                && una.moneda().equals(otra.moneda());
    }

    /** No es reintentable: va derecho a la cola muerta. Lleva identificadores, nunca importes. */
    public static final class NotaQueNoEntra extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        NotaQueNoEntra(String motivo, Correccion c) {
            super("La nota de credito %s de la factura de publicidad %s no entra: %s"
                    .formatted(c.ajusteId(), c.facturaId(), motivo));
        }
    }

    public enum Resultado {
        EMITIDA,
        YA_EMITIDA
    }

    public record Correccion(UUID ajusteId, UUID facturaId, BigDecimal monto, Moneda moneda) {}
}
