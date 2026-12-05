package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S2.M2–M4 · CU-144 contra PostgreSQL real: carga con validacion por celda, vista previa, confirmacion (pieza
 * PENDIENTE de moderacion + publicacion BORRADOR por fila, R-PUB-04), descarte, R-PUB-14 en la base y dos confirmaciones
 * simultaneas que crean una sola vez. El almacen es el doble declarado {@link DoblesDeSocios.Almacen}. Datos SINTETICOS.
 */
class CU144CargarCatalogoTest extends BaseDeSocios {

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};

    static byte[] tresImagenes() {
        return zip(Map.of("a.jpg", JPEG, "b.jpg", JPEG, "c.png", png()));
    }

    static byte[] tresFilas() {
        return csv(
                "Taza de prueba,Ceramica,45.00,10,3,HOGAR,a.jpg,",
                "Plato de prueba,,30.50,,5,HOGAR,b.jpg,2030-01-31",
                "Jarra de prueba,\"Vidrio, 1 l\",80.00,2,7,HOGAR,c.png,");
    }

    @Test
    @DisplayName(
            "Dada una planilla de 3 filas válidas con sus imágenes en el ZIP · Cuando el socio la carga y la confirma · "
                    + "Entonces se crean 3 publicaciones BORRADOR con su pieza EN_REVISION y la importación queda CONFIRMADA")
    void cargaYConfirma() {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        var cargada = cu144.cargar(
                socio, tresFilas(), tresImagenes(), UUID.randomUUID().toString(), portal(admin), false);
        assertThat(cargada.cabecera().estado()).isEqualTo("LISTA");
        assertThat(contar("SELECT count(*) FROM publicidad.publicacion_comercial WHERE socio_comercial_id = ?", socio))
                .as("nada se crea antes de confirmar")
                .isZero();
        var confirmada = cu144.confirmar(socio, cargada.cabecera().id(), portal(admin), false);
        assertThat(confirmada.cabecera().estado()).isEqualTo("CONFIRMADA");
        assertThat(confirmada.filas()).allSatisfy(f -> {
            assertThat(f.estado()).isEqualTo("CREADA");
            assertThat(f.publicacionId()).isNotNull();
        });
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.publicacion_comercial p JOIN publicidad.pieza_creativa c
                        ON c.id = p.pieza_creativa_id WHERE p.socio_comercial_id = ? AND p.estado = 'BORRADOR'
                        AND c.estado_moderacion = 'PENDIENTE' AND p.moneda = 'BOB'
                        """,
                        socio))
                .isEqualTo(3);
        assertThat(uno(
                        """
                        SELECT precio::text FROM publicidad.publicacion_comercial p JOIN publicidad.pieza_creativa c
                        ON c.id = p.pieza_creativa_id WHERE p.socio_comercial_id = ? AND c.titulo = 'Plato de prueba'
                        """,
                        socio))
                .isEqualTo("30.50");
    }

    @Test
    @DisplayName("Dada una planilla con el precio \"12,5\" en la fila 2 · Cuando el operador la carga · "
            + "Entonces la fila 2 queda CON_ERROR con el error en la columna precio y la importación CON_ERRORES")
    void precioConComa() {
        UUID socio = socioNuevo();
        var v = cu144.cargar(
                socio,
                csv("Taza de prueba,,45.00,,3,HOGAR,a.jpg,", "Plato de prueba,,\"12,5\",,3,HOGAR,b.jpg,"),
                tresImagenes(),
                UUID.randomUUID().toString(),
                sesionDe(usuario()),
                true);
        assertThat(v.cabecera().estado()).isEqualTo("CON_ERRORES");
        assertThat(v.cabecera().filasConError()).isEqualTo(1);
        var fila2 = v.filas().get(1);
        assertThat(fila2.numero()).isEqualTo(2);
        assertThat(fila2.estado()).isEqualTo("CON_ERROR");
        assertThat(fila2.datos().get("precio")).isEqualTo("12,5");
        assertThat(fila2.errores()).singleElement().satisfies(e -> {
            assertThat(e.columna()).isEqualTo("precio");
            assertThat(e.codigo()).isEqualTo("FORMATO");
        });
        var soloErrores = cu144.ver(socio, v.cabecera().id(), true, 10, null, sesionDe(usuario()), true);
        assertThat(soloErrores.filas()).extracting(f -> f.numero()).containsExactly(2);
    }

    @Test
    @DisplayName("Dada una importación CON_ERRORES · Cuando alguien intenta confirmarla · "
            + "Entonces recibe 409 AP-CU144-02 y no se crea ninguna publicación")
    void confirmarConErrores() {
        UUID socio = socioNuevo();
        UUID ventas = vinculado(socio, "VENTAS");
        var v = cu144.cargar(
                socio,
                csv("Taza de prueba,,45.00,,3,HOGAR,falta.jpg,"),
                null,
                UUID.randomUUID().toString(),
                portal(ventas),
                false);
        assertThat(v.filas().get(0).errores()).extracting(e -> e.codigo()).containsExactly("IMAGEN_FALTANTE");
        assertThatThrownBy(() -> cu144.confirmar(socio, v.cabecera().id(), portal(ventas), false))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(409);
                    assertThat(x.codigo()).isEqualTo("AP-CU144-02");
                });
        assertThat(contar("SELECT count(*) FROM publicidad.publicacion_comercial WHERE socio_comercial_id = ?", socio))
                .isZero();
    }

    @Test
    @DisplayName("concurrencia: dos confirmaciones simultáneas de la misma importación crean una sola vez (R-PUB-14)")
    void dosConfirmaciones() throws Exception {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        UUID importacion = cu144.cargar(
                        socio, tresFilas(), tresImagenes(), UUID.randomUUID().toString(), portal(admin), false)
                .cabecera()
                .id();
        var largada = new CountDownLatch(1);
        Callable<String> confirmar = () -> {
            largada.await();
            try {
                return cu144.confirmar(socio, importacion, portal(admin), false)
                        .cabecera()
                        .estado();
            } catch (ErrorDeSocio e) {
                return e.codigo();
            }
        };
        var hilos = Executors.newFixedThreadPool(2);
        List<Future<String>> r = new ArrayList<>();
        r.add(hilos.submit(confirmar));
        r.add(hilos.submit(confirmar));
        largada.countDown();
        List<String> salidas = new ArrayList<>();
        for (var f : r) {
            salidas.add(f.get());
        }
        hilos.shutdown();
        assertThat(salidas).contains("CONFIRMADA");
        assertThat(salidas).allMatch(s -> s.equals("CONFIRMADA") || s.equals("AP-CU144-03"));
        assertThat(contar("SELECT count(*) FROM publicidad.publicacion_comercial WHERE socio_comercial_id = ?", socio))
                .isEqualTo(3);
        System.out.println("CONCURRENCIA | confirmarImportacionDeCatalogo x2 en paralelo -> " + salidas
                + " publicaciones creadas=3");
    }

    @Test
    @DisplayName("rechaza cambiar una importación CONFIRMADA o DESCARTADA (R-PUB-14 en la base y 409 AP-CU144-03)")
    void terminal() {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        UUID id = cu144.cargar(
                        socio, tresFilas(), tresImagenes(), UUID.randomUUID().toString(), portal(admin), false)
                .cabecera()
                .id();
        assertThat(cu144.descartar(socio, id, portal(admin), false).cabecera().estado())
                .isEqualTo("DESCARTADA");
        assertThat(cu144.descartar(socio, id, portal(admin), false).cabecera().estado())
                .isEqualTo("DESCARTADA");
        assertThatThrownBy(() -> cu144.confirmar(socio, id, portal(admin), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU144-03"));
        assertThatThrownBy(() ->
                        fixtura.execute("UPDATE publicidad.importacion_catalogo SET estado = 'LISTA' WHERE id = ?", id))
                .hasMessageContaining("R-PUB-14");
    }

    @Test
    @DisplayName("rechaza piezas aprobadas sin moderación: lo confirmado queda PENDIENTE para CU-112 (R-PUB-04)")
    void moderacionPrevia() {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        UUID id = cu144.cargar(
                        socio, tresFilas(), tresImagenes(), UUID.randomUUID().toString(), portal(admin), false)
                .cabecera()
                .id();
        cu144.confirmar(socio, id, portal(admin), false);
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.pieza_creativa c JOIN publicidad.publicacion_comercial p
                        ON p.pieza_creativa_id = c.id WHERE p.socio_comercial_id = ? AND c.estado_moderacion = 'APROBADA'
                        """,
                        socio))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza a ATENCION (403 AP-CU147-04), a quien no representa al socio (404) y una planilla ajena (422 AP-CU144-01)")
    void permisosYPlanillaMala() {
        UUID socio = socioNuevo();
        UUID atencion = vinculado(socio, "ATENCION");
        assertThatThrownBy(() ->
                        cu144.cargar(socio, tresFilas(), null, UUID.randomUUID().toString(), portal(atencion), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU147-04"));
        UUID otroSocio = socioNuevo();
        UUID ajeno = vinculado(otroSocio, "ADMIN");
        assertThatThrownBy(() ->
                        cu144.cargar(socio, tresFilas(), null, UUID.randomUUID().toString(), portal(ajeno), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        UUID admin = vinculado(socio, "ADMIN");
        assertThatThrownBy(() -> cu144.cargar(
                        socio,
                        "nombre,precio\nA,1\n".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        null,
                        UUID.randomUUID().toString(),
                        portal(admin),
                        false))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, x -> assertThat(x.getMessage()).contains("encabezados"));
        assertThat(contar("SELECT count(*) FROM publicidad.importacion_catalogo WHERE socio_comercial_id = ?", socio))
                .isZero();
    }

    @Test
    @DisplayName("reintento: la misma clave devuelve la misma importación sin crear otra")
    void mismaClave() {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        String clave = UUID.randomUUID().toString();
        var una = cu144.cargar(socio, tresFilas(), tresImagenes(), clave, portal(admin), false);
        var otra = cu144.cargar(socio, tresFilas(), tresImagenes(), clave, portal(admin), false);
        assertThat(otra.cabecera().id()).isEqualTo(una.cabecera().id());
        assertThat(contar("SELECT count(*) FROM publicidad.importacion_catalogo WHERE socio_comercial_id = ?", socio))
                .isEqualTo(1);
        System.out.println("IDEMPOTENCIA | cargarImportacionDeCatalogo x2 misma clave -> "
                + una.cabecera().id() + " / " + otra.cabecera().id());
    }

    @Test
    @DisplayName("Dada una importación LISTA de un socio que después quedó SUSPENDIDO · Cuando el ADMIN la confirma · "
            + "Entonces recibe 422 AP-CU144-04, la importación sigue LISTA y no se crea nada (R0-641 #3)")
    void socioSuspendidoNoConfirma() {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        UUID id = cu144.cargar(
                        socio, tresFilas(), tresImagenes(), UUID.randomUUID().toString(), portal(admin), false)
                .cabecera()
                .id();
        fixtura.execute("UPDATE publicidad.socio_comercial SET estado = 'SUSPENDIDO' WHERE id = ?", socio);
        assertThatThrownBy(() -> cu144.confirmar(socio, id, portal(admin), false))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(422);
                    assertThat(x.codigo()).isEqualTo("AP-CU144-04");
                });
        assertThat(uno("SELECT estado FROM publicidad.importacion_catalogo WHERE id = ?", id))
                .isEqualTo("LISTA");
        assertThat(contar("SELECT count(*) FROM publicidad.publicacion_comercial WHERE socio_comercial_id = ?", socio))
                .isZero();
    }

    @Test
    @DisplayName("Dada una importación LISTA cuya categoría se desactivó después de cargarla · Cuando el ADMIN la "
            + "confirma · Entonces recibe 409 AP-CU144-02, la importación sigue LISTA y no se crea ningún producto "
            + "sin categoría (R0-641 BAJA-3)")
    void categoriaDesactivadaAlConfirmar() {
        String codigo =
                "TEMPORAL_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        fixtura.execute(
                """
                INSERT INTO publicidad.categoria_comercial (codigo, nombre, orden, icono_clave, activa)
                VALUES (?, 'Temporal sintetica', 99, 'temporal', true)
                """,
                codigo);
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        UUID id = cu144.cargar(
                        socio,
                        csv("Taza temporal,,45.00,,3," + codigo + ",a.jpg,"),
                        tresImagenes(),
                        UUID.randomUUID().toString(),
                        portal(admin),
                        false)
                .cabecera()
                .id();
        fixtura.execute("UPDATE publicidad.categoria_comercial SET activa = false WHERE codigo = ?", codigo);
        assertThatThrownBy(() -> cu144.confirmar(socio, id, portal(admin), false))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(409);
                    assertThat(x.codigo()).isEqualTo("AP-CU144-02");
                });
        assertThat(uno("SELECT estado FROM publicidad.importacion_catalogo WHERE id = ?", id))
                .isEqualTo("LISTA");
        assertThat(contar("SELECT count(*) FROM publicidad.publicacion_comercial WHERE socio_comercial_id = ?", socio))
                .isZero();
    }
}
