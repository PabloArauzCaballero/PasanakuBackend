package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.dominio.ConsumoDelPeriodo;
import bo.aportaya.publicidad.dominio.LineasDeFactura;
import bo.aportaya.publicidad.dominio.LineasDeFactura.ConsumoDeCampana;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
import bo.aportaya.publicidad.infraestructura.FacturacionRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-114 · Liquidar y facturar el gasto publicitario.
 *
 * <p>El gasto de un mes se cobra por el mismo camino que cualquier otro ingreso de la
 * empresa: comprobante fiscal de modulo 11 y cuenta por cobrar de modulo 13. Publicidad
 * **no escribe ninguna de las dos** — viven en otros esquemas (invariante 11) — y
 * tampoco puede pedirlas por red dentro de esta transaccion (invariante 6).
 *
 * <p>El comprobante **entra como dato**: {@code factura_publicidad} es append-only, asi que si la fila nace sin el, nunca lo
 * va a tener. La cuenta por cobrar la abre {@code erp} al consumir {@code publicidad.factura_publicidad_generada}, y se
 * encuentra por su origen ({@code FACTURA_PUBLICIDAD}, id de la factura); si quien liquida ya la abrio, el evento lo dice.
 *
 * <p>La factura nace con una linea por campana ({@link LineasDeFactura}): la suma de las lineas es el total.
 *
 * <p>Un mes sin consumo no se factura. No hay obligacion de emitir un comprobante por
 * cero, y {@code ck_factura_publicidad_monto} —{@code monto_total > 0}— tampoco lo
 * admitiria.
 */
@Service
public class CU114LiquidarPublicidad {

    /** El proceso del sistema con que corre este caso de uso. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a1a");

    private final Datos datos;
    private final FacturacionRepositorio facturacion;
    private final AnuncianteRepositorio anunciantes;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU114LiquidarPublicidad(
            Datos datos,
            FacturacionRepositorio facturacion,
            AnuncianteRepositorio anunciantes,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.facturacion = facturacion;
        this.anunciantes = anunciantes;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /**
     * {@code impresion_anuncio} y {@code clic_anuncio} llevan politica de fila por el espectador: con el contexto de quien
     * opera, la base rechaza la impresion ajena y esconde lo ya gastado. La autorizacion la resolvio el controlador (el
     * permiso y {@link PropiedadDeAnunciante}); aca se trabaja como proceso del sistema, con la traza de la peticion.
     */
    private static ContextoSesion comoProceso(ContextoSesion ctx) {
        return ContextoSesion.deSistema(PROCESO, ctx.traza());
    }

    @Transactional
    public Salida liquidar(Entrada entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(comoProceso(ctx), dsl -> {
            var cuenta = anunciantes
                    .cuentaBloqueada(dsl, entrada.cuentaPublicitariaId())
                    .orElseThrow(
                            () -> new ErrorDeNegocio(CodigoError.de(114, 1), "Esa cuenta publicitaria no existe."));

            // AP-CU114-02 · R-PUB-06: un periodo por cuenta. La lectura va despues del
            // FOR UPDATE de la cuenta, que es lo que serializa dos corridas del mismo mes.
            var yaFacturado = facturacion.facturaDe(dsl, cuenta.id(), entrada.periodo());
            if (yaFacturado.isPresent()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(114, 2),
                        "El periodo " + entrada.periodo() + " ya esta liquidado.",
                        Map.of("facturaPublicidadId", yaFacturado.get().toString()));
            }

            var porCampana = facturacion.consumoPorCampana(dsl, cuenta.id(), entrada.periodo());
            var consumo = new ConsumoDelPeriodo(
                    porCampana.stream().map(ConsumoDeCampana::consumo).reduce(BigDecimal.ZERO, BigDecimal::add),
                    BigDecimal.ZERO);
            // AP-CU114-01 · no hay obligacion de facturar cero.
            if (consumo.estaVacio()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(114, 1),
                        "La cuenta no consumio nada en " + entrada.periodo() + ": no se factura cero.");
            }

            BigDecimal total = consumo.aFacturar();
            String estado = entrada.facturaElectronicaId() == null ? "GENERADA" : "FACTURADA";
            UUID facturaId = facturacion.emitir(
                    dsl,
                    cuenta.id(),
                    entrada.periodo(),
                    total,
                    cuenta.moneda(),
                    entrada.facturaElectronicaId(),
                    entrada.cuentaPorCobrarId(),
                    estado,
                    ahora);
            facturacion.detallar(dsl, facturaId, cuenta.moneda(), LineasDeFactura.repartir(total, porCampana));

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "publicidad.factura_publicidad_generada",
                            "factura_publicidad",
                            facturaId,
                            Map.of(
                                    "facturaPublicidadId", facturaId.toString(),
                                    "cuentaPublicitariaId", cuenta.id().toString(),
                                    "periodo", entrada.periodo(),
                                    "montoTotal", total.toPlainString(),
                                    // El importe nunca viaja sin moneda (regla 91.1.2).
                                    "moneda", cuenta.moneda(),
                                    "estado", estado,
                                    // Si quien liquida ya la abrio en erp, erp no abre otra.
                                    "conCuentaPorCobrar", entrada.cuentaPorCobrarId() != null),
                            UUID.fromString(ctx.traza().id())));

            return new Salida(facturaId, total, cuenta.moneda(), estado, entrada.cuentaPorCobrarId());
        });
    }

    /** Lo consumido en el mes, sin emitir nada: es lo que mira Contabilidad antes de correr. */
    @Transactional(readOnly = true)
    public BigDecimal consumoDelPeriodo(UUID cuentaId, String periodo, ContextoSesion ctx) {
        return datos.conContexto(
                comoProceso(ctx),
                dsl -> facturacion.consumo(dsl, cuentaId, periodo).aFacturar());
    }

    public record Entrada(
            UUID cuentaPublicitariaId, String periodo, UUID facturaElectronicaId, UUID cuentaPorCobrarId) {}

    public record Salida(
            UUID facturaPublicidadId, BigDecimal montoTotal, String moneda, String estado, UUID cuentaPorCobrarId) {}
}
