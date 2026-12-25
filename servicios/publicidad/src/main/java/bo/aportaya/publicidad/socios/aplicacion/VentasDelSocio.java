package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.Cursor;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.dominio.VentaDelSocio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;

/**
 * CU-148 (lado publicidad) · {@code listarVentasDelSocio}: las compras al socio, una por fila, de la mas nueva a la mas
 * vieja con desempate por id; SIN totales ni sumas (regla 91.1.5: el saldo es del mayor). ADMIN y VENTAS; ATENCION → 403
 * AP-CU150-02; quien no representa al socio → 404. Del comprador, nada que lo identifique (brecha L1-B9).
 */
@Service
public class VentasDelSocio {

    private static final Set<String> ESTADOS =
            Set.of("RETENIDA", "ENTREGA_CONFIRMADA", "PAGADA", "CANCELADA", "VENCIDA", "PAGO_FALLIDO");

    private static final String VENTAS =
            """
            SELECT v.id, v.publicacion_comercial_id, c.titulo, v.monto, v.moneda, v.estado, v.motivo_cierre, v.creada_en,
                   v.expira_en, v.entregada_en, su.nombre AS sucursal
              FROM publicidad.compra_a_aliado v
              JOIN publicidad.publicacion_comercial p ON p.id = v.publicacion_comercial_id
              JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id
              LEFT JOIN publicidad.sucursal_socio su ON su.id = v.sucursal_socio_id
             WHERE v.socio_comercial_id = ?::uuid AND v.estado NOT IN ('PENDIENTE_RETENCION', 'RECHAZADA')
            """;

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;

    public VentasDelSocio(TransaccionDeSocios tx, RolesDelSocio roles) {
        this.tx = tx;
        this.roles = roles;
    }

    public record Pagina(List<VentaDelSocio> items, Optional<String> proximoCursor) {}

    public Pagina listar(UUID socioId, String estado, Integer limite, String cursor, ContextoSesion ctx) {
        if (estado != null && !ESTADOS.contains(estado)) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "Estado desconocido.", Map.of("campo", "estado"));
        }
        int n = Cursor.limite(limite, 20, 50);
        Optional<Cursor> desde = Cursor.leer(cursor);
        return tx.comoSistema(ctx, dsl -> {
            AccesoDelSocio acceso = roles.exigir(dsl, socioId, ctx, false, PermisoDelSocio.VENTAS_VER, "AP-CU150-02");
            List<VentaDelSocio> filas = dsl.fetch(
                            VENTAS
                                    + """
                               AND (?::text IS NULL OR v.sucursal_socio_id::text = ANY (string_to_array(?, ',')))
                               AND (?::text IS NULL
                                    OR (? = 'CANCELADA' AND v.estado = 'LIBERADA' AND v.motivo_cierre = 'CANCELADA')
                                    OR (? = 'VENCIDA' AND v.estado = 'LIBERADA'
                                        AND v.motivo_cierre IS DISTINCT FROM 'CANCELADA')
                                    OR v.estado = ?)
                               AND (?::timestamptz IS NULL OR (v.creada_en, v.id) < (?::timestamptz, ?::uuid))
                             ORDER BY v.creada_en DESC, v.id DESC LIMIT ?
                            """,
                            socioId,
                            soloEn(acceso),
                            soloEn(acceso),
                            estado,
                            estado,
                            estado,
                            estado,
                            desde.map(Cursor::marca).orElse(null),
                            desde.map(Cursor::marca).orElse(null),
                            desde.map(Cursor::id).orElse(null),
                            n + 1)
                    .map(VentasDelSocio::venta);
            Optional<String> proximo = filas.size() > n
                    ? Optional.of(new Cursor(
                                    filas.get(n - 1).creadaEn(),
                                    filas.get(n - 1).compraId())
                            .codificar())
                    : Optional.empty();
            return new Pagina(filas.subList(0, Math.min(n, filas.size())), proximo);
        });
    }

    /** Una venta del negocio, para quien confirma entregas (el rol lo decide {@link RolesDelSocio}, igual que en la lista). */
    public VentaDelSocio una(UUID socioId, UUID compraId, ContextoSesion ctx) {
        return tx.comoSistema(ctx, dsl -> {
            exigirEnSuSucursal(dsl, socioId, compraId, PermisoDelSocio.VENTAS_VER, "AP-CU150-02", ctx);
            return dsl.fetchOptional(VENTAS + " AND v.id = ?::uuid", socioId, compraId)
                    .map(VentasDelSocio::venta)
                    .orElseThrow(ErrorDeSocio::noEncontrado);
        });
    }

    /**
     * El permiso y la sucursal de ESA venta: quien trabaja solo en algunas no ve ni toca las de otra, ni las que se coordinan
     * con el negocio (sin sucursal). 404, igual que si no existiera.
     */
    void exigirEnSuSucursal(
            DSLContext dsl, UUID socioId, UUID compraId, PermisoDelSocio permiso, String codigo, ContextoSesion ctx) {
        AccesoDelSocio acceso = roles.exigir(dsl, socioId, ctx, false, permiso, codigo);
        if (!acceso.todasLasSucursales()) {
            UUID sucursal = dsl.fetchOptional(
                            "SELECT sucursal_socio_id FROM publicidad.compra_a_aliado WHERE id = ?::uuid", compraId)
                    .map(f -> f.get(0, UUID.class))
                    .orElse(null);
            if (sucursal == null || !acceso.alcanza(sucursal)) {
                throw ErrorDeSocio.noEncontrado();
            }
        }
    }

    /** Las sucursales a las que se limita, como lista; {@code null} es todas. */
    private static String soloEn(AccesoDelSocio acceso) {
        return acceso.todasLasSucursales()
                ? null
                : acceso.sucursales().stream().map(UUID::toString).collect(java.util.stream.Collectors.joining(","));
    }

    private static VentaDelSocio venta(Record r) {
        return new VentaDelSocio(
                r.get("id", UUID.class),
                r.get("publicacion_comercial_id", UUID.class),
                r.get("titulo", String.class),
                r.get("monto", BigDecimal.class),
                r.get("moneda", String.class).trim(),
                VentaDelSocio.estadoDelContrato(r.get("estado", String.class), r.get("motivo_cierre", String.class)),
                r.get("creada_en", OffsetDateTime.class),
                r.get("expira_en", OffsetDateTime.class),
                r.get("entregada_en", OffsetDateTime.class),
                r.get("sucursal", String.class));
    }
}
