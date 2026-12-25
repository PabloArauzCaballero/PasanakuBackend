package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.aplicacion.VentasDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio.Datos;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S5.M4 · {@code listarVentasDelSocio} contra PostgreSQL real: una fila por compra (sin totales), estados de la base
 * traducidos al contrato, sin PENDIENTE_RETENCION ni RECHAZADA, paginado por cursor estable, ATENCION 403 y BOLA 404.
 * Compras SINTETICAS insertadas por la fixtura.
 */
class VentasDelSocioRepositorioTest extends BaseDeSocios {

    static UUID compra(UUID socio, UUID publicacion, String estado, String motivo, String monto) {
        UUID comprador = usuario();
        UUID id = UUID.randomUUID();
        fixtura.execute(
                """
                INSERT INTO publicidad.compra_a_aliado
                    (id, pieza_creativa_id, publicacion_comercial_id, socio_comercial_id, comprada_por, cuenta_billetera_id, retencion_id, monto,
                     moneda, estado, clave_idempotencia, motivo_cierre, actualizada_en)
                VALUES (?, (SELECT pieza_creativa_id FROM publicidad.publicacion_comercial WHERE id = ?), ?, ?, ?, ?, ?,
                        ?::numeric, 'BOB', ?, ?, ?, now())
                """,
                id,
                publicacion,
                publicacion,
                socio,
                comprador,
                UUID.randomUUID(),
                "PENDIENTE_RETENCION".equals(estado) ? null : UUID.randomUUID(),
                monto,
                estado,
                UUID.randomUUID().toString(),
                motivo);
        return id;
    }

    @Test
    @DisplayName(
            "H2.S5.M5: el socio de la compra se lee de la base para atribuir la retención; una compra inexistente no da socio")
    void socioDeLaCompra() {
        UUID socio = socioActivoConProducto();
        UUID compra = compra(socio, productoSintetico(socio, "PUBLICADA", "APROBADA"), "RETENIDA", null, "10.00");
        var lector = new bo.aportaya.publicidad.socios.infraestructura.SocioDeLaCompraRepositorio(tx);
        assertThat(lector.de(compra)).contains(socio);
        assertThat(lector.de(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("la venta se ve con el titulo que tenia el producto al venderse, aunque despues se corrija")
    void tituloDeLaVenta() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID pub = productoSintetico(socio, "PUBLICADA", "APROBADA");
        compra(socio, pub, "PAGADA", null, "100.00");

        cu147.editar(socio, pub, new Datos("Otro titulo", null, null, null, null, null, null), portal(admin), false);

        assertThat(new VentasDelSocio(tx, roles)
                        .listar(socio, null, 50, null, portal(admin))
                        .items())
                .singleElement()
                .satisfies(v -> assertThat(v.titulo()).isEqualTo("Producto de prueba"));
    }

    @Test
    @DisplayName("una fila por compra, sin las pendientes ni rechazadas, LIBERADA traducida a CANCELADA o VENCIDA")
    void listar() {
        UUID socio = socioActivoConProducto();
        UUID ventasUsr = vinculado(socio, "VENTAS");
        UUID pub = productoSintetico(socio, "PUBLICADA", "APROBADA");
        compra(socio, pub, "RETENIDA", null, "50.00");
        compra(socio, pub, "PAGADA", null, "100.00");
        compra(socio, pub, "LIBERADA", "CANCELADA", "20.00");
        compra(socio, pub, "LIBERADA", "VENCIDA", "30.00");
        compra(socio, pub, "PENDIENTE_RETENCION", null, "10.00");
        var ventas = new VentasDelSocio(tx, roles);
        var todas = ventas.listar(socio, null, 50, null, portal(ventasUsr));
        assertThat(todas.items()).hasSize(4);
        assertThat(todas.items())
                .extracting(v -> v.estado())
                .containsExactlyInAnyOrder("RETENIDA", "PAGADA", "CANCELADA", "VENCIDA");
        assertThat(todas.items()).allSatisfy(v -> assertThat(v.moneda()).isEqualTo("BOB"));
        assertThat(ventas.listar(socio, "CANCELADA", 50, null, portal(ventasUsr))
                        .items())
                .singleElement()
                .satisfies(v -> assertThat(v.monto()).isEqualByComparingTo("20.00"));
        var p1 = ventas.listar(socio, null, 3, null, portal(ventasUsr));
        var p2 = ventas.listar(socio, null, 3, p1.proximoCursor().orElseThrow(), portal(ventasUsr));
        assertThat(p1.items()).hasSize(3);
        assertThat(p2.items()).hasSize(1);
        assertThat(p2.items().get(0).compraId())
                .isNotIn(p1.items().stream().map(v -> v.compraId()).toList());
    }

    @Test
    @DisplayName("ATENCION 403 AP-CU150-02 y quien no representa al socio 404")
    void permisos() {
        UUID socio = socioActivoConProducto();
        UUID atencion = vinculado(socio, "ATENCION");
        var ventas = new VentasDelSocio(tx, roles);
        assertThatThrownBy(() -> ventas.listar(socio, null, 10, null, portal(atencion)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU150-02"));
        UUID ajeno = vinculado(socioNuevo(), "ADMIN");
        assertThatThrownBy(() -> ventas.listar(socio, null, 10, null, portal(ajeno)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
    }
}
