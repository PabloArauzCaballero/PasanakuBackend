package bo.aportaya.publicidad;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.EntradaResena;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenaVista;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio.EntradaSugerencia;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.MisComprasRepositorio;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio;
import bo.aportaya.publicidad.infraestructura.SugerenciaAlSocioRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;

/**
 * Armado comun de las pruebas de CU-141 y CU-142 (MKT Ola 1, lote L2) contra PostgreSQL real (Testcontainers).
 *
 * <p>Las compras se insertan DIRECTAMENTE en el estado que cada prueba necesita: el camino que las lleva a ese estado
 * (retener, confirmar, pagar) ya lo prueban CU139*Test, y repetirlo aca solo agregaria ruido. Datos SINTETICOS.
 */
abstract class FixturaDeResenas extends BaseDeCompras {

    private static final AtomicInteger RELOJ_DE_COMPRAS = new AtomicInteger();

    CU141CalificarCompra cu141;
    CU142SugerirAlSocio cu142;
    ConsultarMisCompras misCompras;

    @BeforeEach
    void prepararResenas() {
        // Responder resenas y leer sugerencias piden su permiso: quien representa en estas pruebas administra el
        // negocio.
        dslFixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET rol = 'ADMIN' WHERE usuario_id = ?",
                representante);
        var datos = new Datos(dsl);
        var transacciones = transaccion.getTransactionManager();
        var resenas = new ResenaDeCompraRepositorio();
        var sugerencias = new SugerenciaAlSocioRepositorio();
        var compras = new CompraAAliadoRepositorio();
        var roles = new bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio(
                new bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio());
        cu141 = new CU141CalificarCompra(
                datos, resenas, sugerencias, compras, transacciones, roles, Reloj.delSistema());
        cu142 = new CU142SugerirAlSocio(datos, sugerencias, resenas, compras, transacciones, roles, Reloj.delSistema());
        misCompras = new ConsultarMisCompras(
                datos,
                new MisComprasRepositorio(),
                new bo.aportaya.publicidad.infraestructura.SucursalesRepositorio(),
                transacciones);
    }

    /** Una compra de {@code comprador} a {@link #socio} en {@code estado}, cada una un segundo despues de la anterior. */
    UUID compra(UUID comprador, String estado) {
        return compraDe(comprador, socio, oferta, estado);
    }

    UUID compraDe(UUID comprador, UUID socioId, UUID publicacion, String estado) {
        UUID id = UUID.randomUUID();
        OffsetDateTime cuando = OffsetDateTime.of(2026, 12, 1, 12, 0, 0, 0, ZoneOffset.UTC)
                .plusSeconds(RELOJ_DE_COMPRAS.incrementAndGet());
        dslFixtura.execute(
                """
                INSERT INTO publicidad.compra_a_aliado
                    (id, publicacion_comercial_id, socio_comercial_id, comprada_por, cuenta_billetera_id, retencion_id,
                     monto, moneda, estado, clave_idempotencia, creada_en, actualizada_en)
                VALUES (?, ?, ?, ?, ?, ?::uuid, 120.00, 'BOB', ?, ?, ?::timestamptz, ?::timestamptz)
                """,
                id,
                publicacion,
                socioId,
                comprador,
                UUID.randomUUID(),
                "PENDIENTE_RETENCION".equals(estado) || "RECHAZADA".equals(estado) ? null : UUID.randomUUID(),
                estado,
                UUID.randomUUID().toString(),
                cuando,
                cuando);
        return id;
    }

    /** Un socio ACTIVO con su oferta a la venta y un representante ACTIVO: {@code [socio, oferta, representante]}. */
    UUID[] otroSocio() {
        UUID s = fixtura.socio("ACTIVO");
        UUID o = publicacion(s, fixtura.piezaAprobada(anuncianteDe(s)), "80.00", 2, null);
        UUID r = fixtura.usuario();
        representar(s, r, "ACTIVO");
        return new UUID[] {s, o, r};
    }

    void representar(UUID socioId, UUID usuario, String estado) {
        dslFixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial (id, socio_comercial_id, usuario_id, estado, registrado_por, creado_en) VALUES (gen_random_uuid(), ?, ?, ?, ?, now())
                """,
                socioId,
                usuario,
                estado,
                usuario);
    }

    ResenaVista calificar(UUID compra, UUID quien, int producto, int socioEstrellas, String texto) {
        return cu141.calificar(compra, clave(), new EntradaResena(producto, socioEstrellas, texto), contextoDe(quien));
    }

    EntradaSugerencia sugerencia(String texto) {
        return new EntradaSugerencia("PRODUCTO", 5, texto);
    }

    static String clave() {
        return UUID.randomUUID().toString();
    }

    int resenasDeLaCompra(UUID compra) {
        return contar("SELECT count(*) FROM publicidad.resena_compra WHERE compra_a_aliado_id = ?", compra);
    }

    int sugerenciasDe(UUID persona) {
        return contar("SELECT count(*) FROM publicidad.sugerencia_socio WHERE sugerida_por = ?", persona);
    }

    String estadoDeResena(UUID resena) {
        return dslFixtura
                .fetchOne("SELECT estado_moderacion FROM publicidad.resena_compra WHERE id = ?", resena)
                .get(0, String.class);
    }

    /** Lo que hara la bandeja de moderacion (Ola 2): sacar una resena de la tienda. La denuncia sola no lo hace (A11). */
    void moderar(UUID resena, String estado) {
        dslFixtura.execute("UPDATE publicidad.resena_compra SET estado_moderacion = ? WHERE id = ?", estado, resena);
    }

    int denunciasDe(UUID resena) {
        return contar("SELECT count(*) FROM publicidad.denuncia_resena WHERE resena_compra_id = ?", resena);
    }

    // ------------------------------------------------------------------ lo que rechaza la base (compartido)

    /** Corre {@code trabajo} en una transaccion que se deshace; si la base rechaza, la prueba falla con esa causa. */
    boolean sinExcepcion(Function<DSLContext, Boolean> trabajo) {
        return transaccion.execute(estado -> {
            boolean r = trabajo.apply(dsl);
            estado.setRollbackOnly();
            return r;
        });
    }

    RuntimeException insertarResenaDirecto(UUID compra, UUID autor, String clave) {
        return capturar(
                """
                INSERT INTO publicidad.resena_compra
                    (id, compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por,
                     estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, creada_en,
                     actualizada_en)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, 5, 5, 'PUBLICADA', ?, now(), now())
                """,
                compra,
                oferta,
                socio,
                autor,
                clave);
    }

    /** La excepcion REAL con que la base rechaza la sentencia (dentro de una transaccion que se deshace). */
    RuntimeException capturar(String sql, Object... parametros) {
        try {
            transaccion.execute(estado -> {
                // Sin caso de uso no hay sesion: como sistema, para que rechace la regla y no la politica de fila.
                dsl.execute("SELECT set_config('app.rol', 'sistema', true)");
                dsl.execute(sql, parametros);
                estado.setRollbackOnly();
                return null;
            });
        } catch (RuntimeException e) {
            return e;
        }
        throw new AssertionError("la base acepto la sentencia");
    }
}
