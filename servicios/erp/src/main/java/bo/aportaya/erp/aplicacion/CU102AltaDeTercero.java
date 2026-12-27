package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.ImporteDeCompra;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos.Accion;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos.Entidad;
import bo.aportaya.erp.infraestructura.OrdenesDeCompraRepositorio;
import bo.aportaya.erp.infraestructura.TercerosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-102 · Dar de alta un tercero comercial y su orden de compra.
 *
 * <p>El alta de un proveedor es la puerta de entrada del dinero que sale. Por eso:
 *
 * <ul>
 *   <li>**Un documento, un tercero.** El mismo NIT cargado dos veces permite pagarle dos
 *       veces a la misma empresa sin que el control de duplicados lo vea.
 *   <li>**La orden nace en BORRADOR y aprobar es un acto separado**
 *       ({@code ck_orden_compra_aprobacion}). Quien crea la orden no la aprueba solo por
 *       haberla escrito.
 *   <li>**Un tercero bloqueado no recibe ordenes.** Bloquearlo y seguir comprandole
 *       convierte el bloqueo en una nota de color.
 * </ul>
 */
@Service
public class CU102AltaDeTercero {

    private final Datos datos;
    private final TercerosRepositorio terceros;
    private final OrdenesDeCompraRepositorio ordenes;
    private final BitacoraDeAccesos bitacora;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU102AltaDeTercero(
            Datos datos,
            TercerosRepositorio terceros,
            OrdenesDeCompraRepositorio ordenes,
            BitacoraDeAccesos bitacora,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.terceros = terceros;
        this.ordenes = ordenes;
        this.bitacora = bitacora;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public AltaDeTercero darDeAlta(EntradaTercero entrada, ContextoSesion ctx) {
        // AP-CU102-09 · R-CTB-04. «---» no identifica a nadie: sin esto recibiria la ficha del primero asi cargado.
        if (entrada.numeroDocumento().chars().noneMatch(c -> Character.isLetterOrDigit(c) && c != '0')) {
            throw new ErrorDeNegocio(
                    CodigoError.de(102, 9), "Ese documento no tiene letras ni numeros que digan de quien es.");
        }
        return datos.conContexto(ctx, dsl -> {
            var existente = terceros.terceroPorDocumento(dsl, entrada.numeroDocumento());
            if (existente.isPresent()) {
                // AP-CU102-02 · el mismo NIT con otro tipo es otro tercero, y devolverlo
                // como si fuera el pedido dejaria comprando a un cliente.
                if (!existente.get().tipo().equals(entrada.tipo())) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(102, 2),
                            "Ese documento ya esta registrado como %s."
                                    .formatted(existente.get().tipo()));
                }
                // El reintento es inocuo: devuelve el que hay en vez de crear un
                // duplicado que despues permitiria pagar dos veces. Y lo dice, con su nombre:
                // quien cargo otra razon social tiene que ver a quien le va a comprar.
                // Con la respuesta se sabe de quien es un documento: queda escrito quien pregunto (regla 90.2.7).
                bitacora.registrar(
                        dsl,
                        Entidad.TERCERO_YA_REGISTRADO,
                        existente.get().id(),
                        Accion.ACCESO_DATOS,
                        ctx,
                        reloj.ahora().atOffset(ZoneOffset.UTC));
                return new AltaDeTercero(existente.get().id(), existente.get().razonSocial(), true);
            }
            UUID id = terceros.altaDeTercero(
                    dsl,
                    entrada.tipo(),
                    entrada.razonSocial(),
                    entrada.numeroDocumento(),
                    entrada.email(),
                    entrada.cuentaContableId(),
                    ctx.usuarioId());

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "erp.tercero_dado_de_alta",
                            "tercero_comercial",
                            id,
                            // El documento no viaja a los consumidores (90.2.1): el que lo necesite lo pide por
                            // contrato con este id.
                            Map.of("tipo", entrada.tipo(), "terceroId", id.toString()),
                            UUID.fromString(ctx.traza().id())));
            return new AltaDeTercero(id, entrada.razonSocial(), false);
        });
    }

    @Transactional
    public SalidaOrden crearOrden(EntradaOrden entrada, ContextoSesion ctx) {
        ImporteDeCompra.motivoDeRechazo(entrada.monto(), entrada.moneda()).ifPresent(motivo -> {
            throw new ErrorDeNegocio(CodigoError.de(102, 6), motivo);
        });
        return datos.conContexto(ctx, dsl -> {
            var tercero = terceros.terceroPorId(dsl, entrada.terceroId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(102, 1), "Ese tercero no existe."));
            if (!"ACTIVO".equals(tercero.estado())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(102, 1),
                        "El tercero esta " + tercero.estado() + ": no se le emiten ordenes de compra.");
            }
            if ("CLIENTE".equals(tercero.tipo())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(102, 1), "Ese tercero es cliente, no proveedor: no se le compra.");
            }

            UUID id;
            try {
                id = ordenes.crearOrden(
                        dsl,
                        entrada.terceroId(),
                        entrada.centroCostoId(),
                        entrada.numero(),
                        entrada.descripcion(),
                        entrada.monto(),
                        entrada.moneda(),
                        ctx.usuarioId());
            } catch (org.jooq.exception.IntegrityConstraintViolationException
                    | org.springframework.dao.DataIntegrityViolationException e) {
                if (e.getMessage() == null || !e.getMessage().contains("uq_orden_compra_numero")) {
                    throw e;
                }
                throw new ErrorDeNegocio(
                        CodigoError.de(102, 8), "Ya hay una orden de compra con el numero " + entrada.numero() + ".");
            }

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "erp.orden_compra_creada",
                            "orden_compra",
                            id,
                            Map.of(
                                    "numero", entrada.numero(),
                                    "monto", entrada.monto().toPlainString(),
                                    "estado", "BORRADOR"),
                            UUID.fromString(ctx.traza().id())));
            return new SalidaOrden(id, "BORRADOR", entrada.monto());
        });
    }

    @Transactional
    public SalidaOrden aprobarOrden(UUID ordenId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var orden = ordenes.ordenBloqueada(dsl, ordenId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(102, 3), "Esa orden no existe."));
            // AP-CU102-05 · R-CTB-14. Se comprueba aca para explicarlo; la base lo frena igual. Si no
            // consta quien la creo no se puede probar que sean dos personas, y no se aprueba.
            if (orden.creadaPor() == null) {
                throw new ErrorDeNegocio(
                        CodigoError.de(102, 5),
                        "La orden no dice quien la creo: antes la tiene que reconfirmar otra persona.");
            }
            if (orden.creadaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(102, 5),
                        "Quien crea una orden no la aprueba: la tiene que aprobar otra persona.");
            }
            if (!ordenes.aprobarOrden(dsl, ordenId, ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(102, 3), "Esa orden ya no esta en borrador.");
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "erp.orden_compra_aprobada",
                            "orden_compra",
                            ordenId,
                            Map.of(
                                    "aprobadaPor", ctx.usuarioId().toString(),
                                    "monto", orden.montoTotal().toPlainString()),
                            UUID.fromString(ctx.traza().id())));
            return new SalidaOrden(ordenId, "APROBADA", orden.montoTotal());
        });
    }

    public record EntradaTercero(
            String tipo, String razonSocial, String numeroDocumento, String email, UUID cuentaContableId) {}

    /** {@code yaExistia}: el documento ya era de ese tercero y no se creo otro; {@code razonSocial} es la registrada. */
    public record AltaDeTercero(UUID id, String razonSocial, boolean yaExistia) {}

    public record EntradaOrden(
            UUID terceroId, UUID centroCostoId, String numero, String descripcion, BigDecimal monto, String moneda) {}

    public record SalidaOrden(UUID ordenId, String estado, BigDecimal monto) {}
}
