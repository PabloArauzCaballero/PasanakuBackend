package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.dominio.FacturaCorregible;
import bo.aportaya.publicidad.dominio.NotaDeCredito;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
import bo.aportaya.publicidad.infraestructura.NotaDeCreditoRepositorio;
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
 * CU-114 · corregir una factura de publicidad NO cobrada. La factura es append-only: se emite una nota de credito por su
 * total, que una persona pide y otra aprueba. Aprobada, la factura deja de contar como cobrada y el consumo que si
 * correspondia entra en la factura siguiente. La cuenta por cobrar es de {@code erp}: el consumo recien se vuelve a facturar cuando
 * el confirma que la nota entro. Aprobar nace apagado hasta que ese {@code erp} este desplegado.
 */
@Service
public class CU114CorregirFactura {

    private final Datos datos;
    private final NotaDeCreditoRepositorio notas;
    private final AnuncianteRepositorio anunciantes;
    private final Outbox outbox;
    private final Reloj reloj;
    private final boolean aprobacionHabilitada;

    public CU114CorregirFactura(
            Datos datos,
            NotaDeCreditoRepositorio notas,
            AnuncianteRepositorio anunciantes,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.publicidad.correccion-de-facturas.aprobacion-habilitada:false}")
                    boolean aprobacionHabilitada) {
        this.aprobacionHabilitada = aprobacionHabilitada;
        this.datos = datos;
        this.notas = notas;
        this.anunciantes = anunciantes;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    public boolean aprobacionHabilitada() {
        return aprobacionHabilitada;
    }

    @Transactional(readOnly = true)
    public List<FacturaCorregible> facturas(UUID despuesDe, int limite, ContextoSesion ctx) {
        return datos.conContexto(
                CU114LiquidarPublicidad.comoProceso(ctx), dsl -> notas.facturas(dsl, despuesDe, limite));
    }

    /** La primera persona: queda pendiente y no cambia nada de lo facturado. */
    @Transactional
    public NotaDeCredito solicitar(UUID facturaId, String motivo, ContextoSesion ctx) {
        return datos.conContexto(CU114LiquidarPublicidad.comoProceso(ctx), dsl -> {
            var factura = facturaBloqueada(dsl, facturaId);
            exigirSinComprobanteFiscal(factura);
            exigirSinCobros(dsl, facturaId, factura.estado());
            var vigente = notas.vigenteDe(dsl, facturaId);
            if (vigente.isPresent()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(114, 14),
                        "Esa factura ya tiene una correccion.",
                        Map.of("notaId", vigente.get().toString()));
            }
            var nota = new NotaDeCredito(
                    UUID.randomUUID(),
                    facturaId,
                    motivo,
                    factura.monto(),
                    factura.moneda(),
                    "PENDIENTE",
                    ctx.usuarioId());
            notas.solicitar(dsl, nota, ahora());
            return nota;
        });
    }

    /** La segunda persona. Aprobar la hace valer; rechazar la deja como registro y admite pedir otra. */
    @Transactional
    public NotaDeCredito resolver(UUID notaId, boolean aprobar, ContextoSesion ctx) {
        if (aprobar && !aprobacionHabilitada) {
            throw new ErrorDeNegocio(
                    CodigoError.de(114, 18),
                    "Aprobar correcciones esta apagado hasta que Contabilidad pueda confirmar la nota.");
        }
        return datos.conContexto(CU114LiquidarPublicidad.comoProceso(ctx), dsl -> {
            var nota = notas.nota(dsl, notaId).orElseThrow(CU114CorregirFactura::sinPendiente);
            if (nota.solicitadaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(114, 15), "La correccion la resuelve una persona distinta de quien la pidio.");
            }
            var factura = facturaBloqueada(dsl, nota.facturaId());
            if (aprobar) {
                exigirSinComprobanteFiscal(factura);
                exigirSinCobros(dsl, nota.facturaId(), factura.estado());
            }
            String estado = aprobar ? "APROBADA" : "RECHAZADA";
            if (!notas.resolver(dsl, notaId, estado, ctx.usuarioId(), ahora())) {
                throw sinPendiente();
            }
            if (aprobar) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "publicidad.factura_publicidad_corregida",
                                "nota_credito_publicidad",
                                notaId,
                                Map.of(
                                        "ajusteId", notaId.toString(),
                                        "facturaPublicidadId", nota.facturaId().toString(),
                                        "monto", nota.monto().toPlainString(),
                                        "moneda", nota.moneda()),
                                UUID.fromString(ctx.traza().id())));
            }
            return new NotaDeCredito(
                    notaId, nota.facturaId(), nota.motivo(), nota.monto(), nota.moneda(), estado, nota.solicitadaPor());
        });
    }

    /** El cerrojo de la cuenta es el mismo que toma la liquidacion: no se cruzan una factura nueva y una correccion. */
    private NotaDeCreditoRepositorio.Factura facturaBloqueada(DSLContext dsl, UUID facturaId) {
        var factura = notas.factura(dsl, facturaId)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(114, 12), "Esa factura no existe."));
        anunciantes.cuentaBloqueada(dsl, factura.cuentaId());
        return factura;
    }

    /** Sin nota de credito fiscal, corregirla dejaria vigente el comprobante ante Impuestos y se facturaria otra vez. */
    private static void exigirSinComprobanteFiscal(NotaDeCreditoRepositorio.Factura factura) {
        if (factura.conComprobanteFiscal()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(114, 19),
                    "Esa factura tiene comprobante fiscal y todavia no se puede emitir su nota: la resuelve Contabilidad.");
        }
    }

    private void exigirSinCobros(DSLContext dsl, UUID facturaId, String estado) {
        if ("COBRADA".equals(estado) || notas.tieneCobros(dsl, facturaId)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(114, 13),
                    "Esa factura ya tiene cobros: no se corrige con esta nota, lo resuelve Contabilidad.");
        }
        if (!notas.cuentaConocida(dsl, facturaId)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(114, 17),
                    "Todavia no se sabe si esa factura se cobro: falta el aviso de Contabilidad. No se corrige.");
        }
    }

    private static ErrorDeNegocio sinPendiente() {
        return new ErrorDeNegocio(CodigoError.de(114, 16), "No hay una correccion pendiente con ese identificador.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
