package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.CompraNoEncontrada;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.socios.aplicacion.EntregasDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import bo.aportaya.publicidad.socios.aplicacion.VentasDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-167 por la ruta del portal: quien del negocio puede confirmar. PostgreSQL real, rol del servicio, doble de nucleo. */
class CU167QuienConfirmaTest extends BaseDeCompras {

    private EntregasDelSocio entregas;
    private VentasDelSocio ventas;

    @BeforeEach
    void prepararCaso() {
        var tx = new TransaccionDeSocios(new Datos(dsl), transaccion.getTransactionManager());
        var roles = new RolesDelSocio(new VinculosDelSocioRepositorio());
        ventas = new VentasDelSocio(tx, roles);
        entregas = new EntregasDelSocio(cu139, ventas);
    }

    private UUID miembro(UUID socioId, String rol) {
        UUID u = fixtura.usuario();
        dslFixtura.execute(
                "INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por) VALUES (?, ?, 'ACTIVO', ?, ?)",
                socioId,
                u,
                rol,
                u);
        return u;
    }

    /** Con esos permisos a medida y solo en esa sucursal. */
    private UUID deSucursal(UUID sucursal, String... permisos) {
        UUID u = fixtura.usuario();
        UUID vinculo = dslFixtura
                .fetchOne(
                        "INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, alcance_sucursales, registrado_por) VALUES (?, ?, 'ACTIVO', 'A_MEDIDA', 'ELEGIDAS', ?) RETURNING id",
                        socio,
                        u,
                        u)
                .get(0, UUID.class);
        for (String p : permisos) {
            dslFixtura.execute(
                    "INSERT INTO publicidad.permiso_usuario_socio (representante_socio_comercial_id, permiso, otorgado_por, otorgado_en) VALUES (?, ?, ?, now())",
                    vinculo,
                    p,
                    u);
        }
        dslFixtura.execute(
                "INSERT INTO publicidad.sucursal_usuario_socio (representante_socio_comercial_id, sucursal_id, otorgado_por, otorgado_en) VALUES (?, ?, ?, now())",
                vinculo,
                sucursal,
                u);
        return u;
    }

    @Test
    @DisplayName(
            "rechaza a quien quedó vinculado sin rol: 403 AP-CU145-16 que le dice qué pedir, y el código sigue sin usar")
    void sinRolAsignado() {
        Vista compra = comprar(clave(), oferta, "120.00");
        String codigo = codigoDe(compra);
        UUID antiguo = miembro(socio, null);
        assertThatThrownBy(() -> cu139.confirmarEntrega(compra.compraId(), codigo, clave(), contextoDe(antiguo)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
                    assertThat(e.estado()).isEqualTo(403);
                    assertThat(e.codigo()).isEqualTo("AP-CU145-16");
                    assertThat(e.getMessage()).contains("te asignen un rol");
                });
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
        assertThat(nucleo.pagos).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un usuario limitado a una sucursal · Cuando mira las ventas o confirma una entrega de otra · Entonces no la ve, recibe 404 y el código sigue sin usar")
    void deOtraSucursal() {
        UUID suya = sucursal(socio, "ACTIVA");
        UUID ajena = sucursal(socio, "ACTIVA");
        Vista enLaSuya = comprarEn(oferta, suya);
        Vista enLaAjena = comprarEn(oferta, ajena);
        Vista sinSucursal = comprar(clave(), oferta, "120.00");
        UUID u = deSucursal(suya, "VENTAS_VER", "VENTAS_ENTREGAR");
        assertThat(ventas.listar(socio, null, null, null, contextoDe(u)).items())
                .extracting(v -> v.compraId())
                .containsExactly(enLaSuya.compraId());
        for (Vista otra : new Vista[] {enLaAjena, sinSucursal}) {
            String codigo = codigoDe(otra);
            assertThatThrownBy(() -> ventas.una(socio, otra.compraId(), contextoDe(u)))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
            assertThatThrownBy(() -> entregas.confirmar(socio, otra.compraId(), codigo, clave(), contextoDe(u)))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
            assertThat(estado(otra.compraId())).isEqualTo("RETENIDA");
        }
        assertThat(entregas.confirmar(socio, enLaSuya.compraId(), codigoDe(enLaSuya), clave(), contextoDe(u))
                        .estado())
                .isEqualTo("PAGADA");
    }

    @Test
    @DisplayName(
            "rechaza por la ruta vieja lo mismo que por el portal: ATENCION y quien ve ventas sin poder entregar reciben 403")
    void laRutaViejaPideLoMismo() {
        UUID suya = sucursal(socio, "ACTIVA");
        Vista compra = comprarEn(oferta, suya);
        String codigo = codigoDe(compra);
        for (UUID quien : new UUID[] {miembro(socio, "ATENCION"), deSucursal(suya, "VENTAS_VER")}) {
            assertThatThrownBy(() -> cu139.confirmarEntrega(compra.compraId(), codigo, clave(), contextoDe(quien)))
                    .isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
                        assertThat(e.estado()).isEqualTo(403);
                        assertThat(e.codigo()).isEqualTo("AP-CU167-06");
                    });
        }
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
    }

    private static String clave() {
        return UUID.randomUUID().toString();
    }

    @Test
    @DisplayName(
            "Dado un usuario de otro negocio o con rol ATENCION · Cuando intenta confirmar la entrega con el código correcto · Entonces recibe 404 o 403 y el código sigue sin usar")
    void ajenos() {
        Vista compra = comprar(clave(), oferta, "120.00");
        String codigo = codigoDe(compra);
        UUID otroSocio = fixtura.socio("ACTIVO");
        UUID ajeno = miembro(otroSocio, "ADMIN");
        for (var caso : Map.of(ajeno, 404, miembro(socio, "ATENCION"), 403, comprador, 404)
                .entrySet()) {
            assertThatThrownBy(() ->
                            entregas.confirmar(socio, compra.compraId(), codigo, clave(), contextoDe(caso.getKey())))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(caso.getValue()));
        }
        // Por la ruta de SU negocio tampoco: la compra no es de ahi.
        assertThatThrownBy(() -> entregas.confirmar(otroSocio, compra.compraId(), codigo, clave(), contextoDe(ajeno)))
                .isInstanceOf(CompraNoEncontrada.class);
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.codigo_de_entrega WHERE compra_a_aliado_id = ? AND usado_en IS NULL AND intentos = 0",
                        compra.compraId()))
                .isEqualTo(1);
        assertThat(nucleo.pagos).isEmpty();
        assertThat(entregas.confirmar(socio, compra.compraId(), codigo, clave(), contextoDe(miembro(socio, "VENTAS")))
                        .estado())
                .isEqualTo("PAGADA");
    }
}
