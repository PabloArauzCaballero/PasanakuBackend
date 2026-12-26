package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.EntradaCompra;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.dominio.Sucursal;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Oferta;
import bo.aportaya.publicidad.infraestructura.ComprasAMediasRepositorio;
import bo.aportaya.publicidad.infraestructura.SucursalesRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * CU-139, pasos 1 y 2 · la compra nace con su unidad reservada, o se retoma la que ya dejo la misma clave. Parte de {@link
 * CU139ComprarAAliado}, separada por tamano: corre dentro de su transaccion y no habla con nucleo.
 */
final class AltaDeCompra {

    private final CU139ComprarAAliado cu;
    private final CompraAAliadoRepositorio compras;
    private final SucursalesRepositorio sucursales;
    private final ComprasAMediasRepositorio aMedias = new ComprasAMediasRepositorio();
    private final int diasDeRetencion;
    private final Duration consultarTras;

    AltaDeCompra(
            CU139ComprarAAliado cu,
            CompraAAliadoRepositorio compras,
            SucursalesRepositorio sucursales,
            int diasDeRetencion,
            Duration consultarTras) {
        this.cu = cu;
        this.compras = compras;
        this.sucursales = sucursales;
        this.diasDeRetencion = diasDeRetencion;
        this.consultarTras = consultarTras;
    }

    Compra registrarOReanudar(DSLContext dsl, EntradaCompra e, String clave, ContextoSesion ctx) {
        Optional<Compra> previa = compras.porClave(dsl, clave);
        if (previa.isPresent()) {
            Compra p = previa.get();
            if (!p.compradaPor().equals(ctx.usuarioId())
                    || !p.publicacionId().equals(e.publicacionId())
                    || !p.cuentaBilleteraId().equals(e.cuentaBilleteraId())
                    || !p.sucursalId().equals(e.sucursalId())) {
                throw CU139ComprarAAliado.otraOperacion();
            }
            if (faltabaConfirmar(p, e)) {
                return reabrir(dsl, p, e);
            }
            if (!p.moneda().equals(e.moneda()) || p.monto().compareTo(e.montoEsperado()) != 0) {
                throw CU139ComprarAAliado.otraOperacion();
            }
            if ("PENDIENTE_RETENCION".equals(p.estado())) {
                // Este pedido va a estar en vuelo: preguntarle a nucleo ahora podria contestar que no hay nada.
                aMedias.postergar(dsl, p.id(), p.intentosDeCierre(), cu.ahora().plus(consultarTras));
            }
            return p;
        }
        var ahora = cu.ahora();
        var oferta = vendible(dsl, e, ahora);
        reservar(dsl, oferta);
        var compra = new Compra(
                UUID.randomUUID(),
                oferta.id(),
                oferta.socioId(),
                ctx.usuarioId(),
                e.cuentaBilleteraId(),
                Optional.empty(),
                oferta.precio(),
                oferta.moneda(),
                "PENDIENTE_RETENCION",
                clave,
                Optional.empty(),
                Optional.empty(),
                ahora,
                e.sucursalId(),
                Optional.empty(),
                Optional.empty(),
                0);
        compras.registrar(dsl, compra, oferta.piezaId());
        return compra;
    }

    /** Nucleo la rechazo solo porque faltaba el segundo factor (no aparto nada) y ahora viene con el. */
    private static boolean faltabaConfirmar(Compra p, EntradaCompra e) {
        return "RECHAZADA".equals(p.estado())
                && p.motivoCierre()
                        .filter(Resultado.SIN_CONFIRMACION.name()::equals)
                        .isPresent()
                && e.evidenciaMfa().filter(v -> !v.isBlank()).isPresent();
    }

    /** La misma compra con la misma clave, a la que quedo ligada la confirmacion: se revisa todo de nuevo y toma su unidad. */
    private Compra reabrir(DSLContext dsl, Compra p, EntradaCompra e) {
        var ahora = cu.ahora();
        var oferta = vendible(dsl, e, ahora);
        // Si otro envio identico la reabrio primero, este sigue con esa y no toma otra unidad.
        if (aMedias.reabrir(dsl, p.id(), oferta.piezaId(), oferta.precio(), ahora)) {
            reservar(dsl, oferta);
        }
        return compras.ver(dsl, p.id()).orElseThrow();
    }

    private void reservar(DSLContext dsl, Oferta oferta) {
        if (!compras.reservarUna(dsl, oferta.id())) {
            throw new ErrorDeNegocio(CodigoError.de(139, 3), "No queda stock de esta oferta.");
        }
    }

    private Oferta vendible(DSLContext dsl, EntradaCompra e, OffsetDateTime ahora) {
        var oferta = compras.ofertaALaVenta(dsl, e.publicacionId(), ahora)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(139, 2), "Esta oferta ya no esta a la venta."));
        if (oferta.entregaEstimadaDias() >= diasDeRetencion) {
            throw new ErrorDeNegocio(
                    CodigoError.de(139, 5),
                    "Esta oferta tarda mas en entregarse que el plazo en que tu saldo puede quedar apartado.");
        }
        if (!oferta.moneda().equals(e.moneda()) || oferta.precio().compareTo(e.montoEsperado()) != 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(139, 1),
                    "El precio cambio: revisalo antes de comprar.",
                    Map.of("precio", oferta.precio().toPlainString(), "moneda", oferta.moneda()));
        }
        if (e.sucursalId()
                .filter(id -> sucursales
                        .una(dsl, oferta.socioId(), id)
                        .filter(Sucursal::activa)
                        .isEmpty())
                .isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(139, 11),
                    "Esa sucursal ya no entrega compras. Elegi otra.",
                    Map.of("campo", "sucursalId"));
        }
        return oferta;
    }
}
