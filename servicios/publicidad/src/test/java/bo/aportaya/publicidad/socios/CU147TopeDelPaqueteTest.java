package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Vista;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio.Datos;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-147 con CU-175 · el tope del paquete se explica con su codigo, no con el error de la base (R-PUB-32). PostgreSQL real. */
class CU147TopeDelPaqueteTest extends BaseDeSocios {

    @Test
    @DisplayName(
            "rechaza con su código un producto de más o de otra categoría; retirar uno libera el lugar y repetir el alta no cuenta dos veces")
    void topeAlCargarUnProducto() {
        UUID socio = socioActivoConProducto();
        fixtura.execute(
                "INSERT INTO publicidad.categoria_comercial (codigo, nombre, orden, icono_clave, activa) VALUES ('MODA_CALZADO', 'Moda y calzado', 60, 'moda', TRUE) ON CONFLICT (codigo) DO NOTHING");
        UUID admin = vinculado(socio, "ADMIN");
        fixtura.execute(
                "UPDATE publicidad.publicacion_comercial SET estado = 'RETIRADA' WHERE socio_comercial_id = ?", socio);
        var chico = cu175.crear(
                CU175PaquetesDeSocioTest.pedido(1, 5, false, "HOGAR"),
                UUID.randomUUID().toString(),
                sesionDe(usuario()));
        cu175.habilitar(socio, chico.id(), null, UUID.randomUUID().toString(), sesionDe(usuario()));
        CU175PaquetesDeSocioTest.rechaza(
                409,
                "AP-CU175-06",
                () -> alta(socio, "Remera", "MODA_CALZADO", UUID.randomUUID().toString(), admin));
        String clave = UUID.randomUUID().toString();
        var primero = alta(socio, "Olla", "HOGAR", clave, admin);
        assertThat(alta(socio, "Olla", "HOGAR", clave, admin).publicacionId()).isEqualTo(primero.publicacionId());
        CU175PaquetesDeSocioTest.rechaza(
                409,
                "AP-CU175-05",
                () -> alta(socio, "Sartén", "HOGAR", UUID.randomUUID().toString(), admin));
        CU175PaquetesDeSocioTest.rechaza(
                409,
                "AP-CU175-06",
                () -> cu147.editar(
                        socio,
                        primero.publicacionId(),
                        new Datos(null, null, null, null, null, "MODA_CALZADO", null),
                        portal(admin),
                        false));
        cu147.cambiarEstado(socio, primero.publicacionId(), "RETIRAR", portal(admin), false);
        assertThat(alta(socio, "Sartén", "HOGAR", UUID.randomUUID().toString(), admin)
                        .estado())
                .isEqualTo("BORRADOR");
    }

    @Test
    @DisplayName(
            "rechaza con su código una planilla que el paquete no admite, al cargarla y no al final; si el lugar se ocupa antes de confirmar, no crea nada")
    void planillaQueNoEntra() {
        UUID sinPlanilla = conPaquete(5, false, "HOGAR");
        rechazaPlanilla(sinPlanilla, "AP-CU175-06");
        rechazaPlanilla(conPaquete(2, true, "HOGAR"), "AP-CU175-05");
        fixtura.execute(
                "INSERT INTO publicidad.categoria_comercial (codigo, nombre, orden, icono_clave, activa) VALUES ('MODA_CALZADO', 'Moda y calzado', 60, 'moda', TRUE) ON CONFLICT (codigo) DO NOTHING");
        rechazaPlanilla(conPaquete(5, true, "MODA_CALZADO"), "AP-CU175-06");

        UUID justo = conPaquete(3, true, "HOGAR");
        UUID admin = vinculado(justo, "ADMIN");
        var lista = cargar(justo, admin);
        assertThat(lista.cabecera().estado()).isEqualTo("LISTA");
        var primero = alta(justo, "Olla", "HOGAR", UUID.randomUUID().toString(), admin);
        CU175PaquetesDeSocioTest.rechaza(
                409,
                "AP-CU175-05",
                () -> cu144.confirmar(justo, lista.cabecera().id(), portal(admin), false));
        assertThat(cu147.listar(justo, "BORRADOR", 20, null, portal(admin), false)
                        .items())
                .as("nada a medias")
                .hasSize(1);
        cu147.cambiarEstado(justo, primero.publicacionId(), "RETIRAR", portal(admin), false);
        assertThat(cu144.confirmar(justo, lista.cabecera().id(), portal(admin), false)
                        .cabecera()
                        .estado())
                .isEqualTo("CONFIRMADA");
    }

    private void rechazaPlanilla(UUID socio, String codigo) {
        UUID admin = vinculado(socio, "ADMIN");
        CU175PaquetesDeSocioTest.rechaza(409, codigo, () -> cargar(socio, admin));
        assertThat(contar("SELECT count(*) FROM publicidad.importacion_catalogo WHERE socio_comercial_id = ?", socio))
                .isZero();
    }

    private Vista cargar(UUID socio, UUID quien) {
        return cu144.cargar(
                socio,
                ArchivoPorLeer.de(CU144CargarCatalogoTest.tresFilas()),
                ArchivoPorLeer.de(CU144CargarCatalogoTest.tresImagenes()),
                UUID.randomUUID().toString(),
                portal(quien),
                false);
    }

    private UUID conPaquete(int productos, boolean importacion, String categoria) {
        UUID socio = socioActivoConProducto();
        fixtura.execute(
                "UPDATE publicidad.publicacion_comercial SET estado = 'RETIRADA' WHERE socio_comercial_id = ?", socio);
        var paquete = cu175.crear(
                CU175PaquetesDeSocioTest.pedido(productos, 5, importacion, categoria),
                UUID.randomUUID().toString(),
                sesionDe(usuario()));
        cu175.habilitar(socio, paquete.id(), null, UUID.randomUUID().toString(), sesionDe(usuario()));
        return socio;
    }

    private ProductoDelSocio alta(UUID socio, String titulo, String categoria, String clave, UUID quien) {
        var datos = new Datos(titulo, null, new BigDecimal("10.00"), 1, 1, categoria, null);
        return cu147.crear(socio, datos, clave, portal(quien), false);
    }
}
