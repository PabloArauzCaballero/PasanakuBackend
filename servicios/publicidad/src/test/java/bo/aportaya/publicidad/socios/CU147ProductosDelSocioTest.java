package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio.Datos;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S4.M2–M3 · CU-147 contra PostgreSQL real: alta (pieza PENDIENTE + publicacion BORRADOR en BOB), edicion,
 * imagen por tipo real, transiciones con la precondicion en la escritura y la carrera pausar/retirar. El almacen es el
 * doble declarado. Datos SINTETICOS.
 */
class CU147ProductosDelSocioTest extends BaseDeSocios {

    static Datos datos(String titulo) {
        return new Datos(titulo, "Sintetico", new BigDecimal("45.50"), 5, 3, "HOGAR", null);
    }

    @Test
    @DisplayName("Dado un producto BORRADOR con la pieza APROBADA · Cuando el ADMIN lo publica · "
            + "Entonces el producto queda PUBLICADA y aparece en la tienda")
    void publicar() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID producto = productoSintetico(socio, "BORRADOR", "APROBADA");
        var p = cu147.cambiarEstado(socio, producto, "PUBLICAR", portal(admin), false);
        assertThat(p.estado()).isEqualTo("PUBLICADA");
        // Lo que lista la tienda: PUBLICADA, pieza APROBADA y vigente.
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.publicacion_comercial p JOIN publicidad.pieza_creativa c
                        ON c.id = p.pieza_creativa_id WHERE p.id = ? AND p.estado = 'PUBLICADA'
                        AND c.estado_moderacion = 'APROBADA' AND p.vigente_desde <= now()
                        AND (p.vigente_hasta IS NULL OR p.vigente_hasta > now())
                        """,
                        producto))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un producto BORRADOR con la pieza EN_REVISION · Cuando el ADMIN intenta publicarlo · "
            + "Entonces recibe 409 AP-CU147-02 y sigue en BORRADOR")
    void sinAprobar() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        var creado = cu147.crear(socio, datos("Taza nueva"), UUID.randomUUID().toString(), portal(admin), false);
        assertThat(creado.estadoModeracion()).isEqualTo("PENDIENTE");
        assertThatThrownBy(() -> cu147.cambiarEstado(socio, creado.publicacionId(), "PUBLICAR", portal(admin), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU147-02"));
        assertThat(uno("SELECT estado FROM publicidad.publicacion_comercial WHERE id = ?", creado.publicacionId()))
                .isEqualTo("BORRADOR");
    }

    @Test
    @DisplayName("Dado un producto PUBLICADA · Cuando dos usuarios lo pausan y lo retiran al mismo tiempo · "
            + "Entonces una de las dos acciones gana y la otra recibe 409 AP-CU147-01")
    void carrera() throws Exception {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID ventas = vinculado(socio, "VENTAS");
        UUID producto = productoSintetico(socio, "PUBLICADA", "APROBADA");
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        // Simultaneidad REAL: otra conexion retiene la fila; las dos acciones leen PUBLICADA y quedan esperando en su
        // UPDATE. Se suelta recien cuando la base muestra a las dos esperando un bloqueo (condicion, no tiempo).
        var c = bo.aportaya.plataforma.pruebas.BaseDePrueba.contenedor();
        var retiene = java.sql.DriverManager.getConnection(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        retiene.setAutoCommit(false);
        try (var st =
                retiene.prepareStatement("SELECT 1 FROM publicidad.publicacion_comercial WHERE id = ? FOR UPDATE")) {
            st.setObject(1, producto);
            st.executeQuery();
        }
        List<Future<String>> r = new ArrayList<>();
        r.add(hilos.submit(() -> {
            largada.await();
            try {
                return cu147.cambiarEstado(socio, producto, "PAUSAR", portal(admin), false)
                        .estado();
            } catch (ErrorDeSocio e) {
                return e.codigo();
            }
        }));
        r.add(hilos.submit(() -> {
            largada.await();
            try {
                return cu147.cambiarEstado(socio, producto, "RETIRAR", portal(ventas), false)
                        .estado();
            } catch (ErrorDeSocio e) {
                return e.codigo();
            }
        }));
        largada.countDown();
        while (contar(
                        """
SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'
AND query LIKE 'UPDATE publicidad.publicacion_comercial p SET estado%'
""")
                < 2) {
            Thread.onSpinWait();
        }
        retiene.commit();
        retiene.close();
        List<String> salidas = List.of(r.get(0).get(), r.get(1).get());
        hilos.shutdown();
        assertThat(salidas).contains("AP-CU147-01");
        assertThat(salidas).containsAnyOf("PAUSADA", "RETIRADA");
        String fin = uno("SELECT estado FROM publicidad.publicacion_comercial WHERE id = ?", producto);
        assertThat(salidas).contains(fin);
        System.out.println("CONCURRENCIA | cambiarEstadoDeProducto PAUSAR || RETIRAR -> " + salidas + " final=" + fin);
    }

    @Test
    @DisplayName(
            "Dado un usuario ATENCION del socio · Cuando intenta crear un producto · Entonces recibe 403 AP-CU147-04")
    void atencion() {
        UUID socio = socioActivoConProducto();
        UUID atencion = vinculado(socio, "ATENCION");
        assertThatThrownBy(() ->
                        cu147.crear(socio, datos("Taza"), UUID.randomUUID().toString(), portal(atencion), false))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(403);
                    assertThat(x.codigo()).isEqualTo("AP-CU147-04");
                });
    }

    @Test
    @DisplayName(
            "rechaza publicar o reanudar sin la pieza APROBADA y editar el texto la manda a moderación y pausa (R-PUB-04)")
    void moderacion() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID producto = productoSintetico(socio, "PUBLICADA", "APROBADA");
        var editado = cu147.editar(
                socio, producto, new Datos(null, "Texto nuevo", null, null, null, null, null), portal(admin), false);
        assertThat(editado.estadoModeracion()).isEqualTo("PENDIENTE");
        assertThat(editado.estado()).isEqualTo("PAUSADA");
        assertThatThrownBy(() -> cu147.cambiarEstado(socio, producto, "REANUDAR", portal(admin), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU147-02"));
        var precio = cu147.editar(
                socio,
                producto,
                new Datos(null, null, new BigDecimal("50.00"), null, null, null, null),
                portal(admin),
                false);
        assertThat(precio.precio()).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName(
            "rechaza una categoría inexistente (422 AP-CU147-03, R-PUB-09) y una vigencia pasada (400, R-PUB-07); el precio queda en BOB")
    void categoriaYVigencia() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        assertThatThrownBy(() -> cu147.crear(
                        socio,
                        new Datos("Taza", null, new BigDecimal("10.00"), null, 2, "INEXISTENTE", null),
                        UUID.randomUUID().toString(),
                        portal(admin),
                        false))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, x -> assertThat(x.getMessage()).contains("categoria"));
        assertThatThrownBy(() -> cu147.crear(
                        socio,
                        new Datos("Taza", null, new BigDecimal("10.00"), null, 2, "HOGAR", LocalDate.of(2020, 1, 1)),
                        UUID.randomUUID().toString(),
                        portal(admin),
                        false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.detalle()).containsEntry("campo", "vigenteHasta"));
        var p = cu147.crear(socio, datos("Taza BOB"), UUID.randomUUID().toString(), portal(admin), false);
        assertThat(p.moneda()).isEqualTo("BOB");
        assertThat(p.precio()).isEqualByComparingTo("45.50");
    }

    @Test
    @DisplayName("reintento: la misma clave devuelve el mismo producto; la imagen se valida por su tipo real")
    void mismaClaveEImagen() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        String clave = UUID.randomUUID().toString();
        var uno = cu147.crear(socio, datos("Jarra"), clave, portal(admin), false);
        var otro = cu147.crear(socio, datos("Jarra"), clave, portal(admin), false);
        assertThat(otro.publicacionId()).isEqualTo(uno.publicacionId());
        assertThatThrownBy(() -> cu147.imagen(socio, uno.publicacionId(), pdf(), portal(admin), false))
                .isInstanceOf(ErrorDeNegocio.class);
        var conImagen = cu147.imagen(socio, uno.publicacionId(), png(), portal(admin), false);
        assertThat(conImagen.claveImagen()).startsWith("socios/" + socio + "/productos/");
        var pagina = cu147.listar(socio, "BORRADOR", 1, null, portal(admin), false);
        assertThat(pagina.items()).hasSize(1);
        assertThat(pagina.proximoCursor()).isPresent();
        System.out.println("IDEMPOTENCIA | crearProductoDelSocio x2 misma clave -> " + uno.publicacionId() + " / "
                + otro.publicacionId());
    }

    @Test
    @DisplayName("Dado un socio SUSPENDIDO con un producto PAUSADA y otro BORRADOR, ambos con la pieza APROBADA · "
            + "Cuando el ADMIN intenta reanudar o publicar · Entonces recibe 422 AP-CU144-04 y nada cambia; "
            + "retirar sí se admite (R0-641 #3)")
    void socioSuspendidoNoPublica() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID pausada = productoSintetico(socio, "PAUSADA", "APROBADA");
        UUID borrador = productoSintetico(socio, "BORRADOR", "APROBADA");
        fixtura.execute("UPDATE publicidad.socio_comercial SET estado = 'SUSPENDIDO' WHERE id = ?", socio);
        for (var caso :
                java.util.Map.of(pausada, "REANUDAR", borrador, "PUBLICAR").entrySet()) {
            assertThatThrownBy(() -> cu147.cambiarEstado(socio, caso.getKey(), caso.getValue(), portal(admin), false))
                    .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                        assertThat(x.estado()).isEqualTo(422);
                        assertThat(x.codigo()).isEqualTo("AP-CU144-04");
                    });
        }
        assertThat(uno("SELECT estado FROM publicidad.publicacion_comercial WHERE id = ?", pausada))
                .isEqualTo("PAUSADA");
        assertThat(uno("SELECT estado FROM publicidad.publicacion_comercial WHERE id = ?", borrador))
                .isEqualTo("BORRADOR");
        assertThat(cu147.cambiarEstado(socio, pausada, "RETIRAR", portal(admin), false)
                        .estado())
                .isEqualTo("RETIRADA");
    }
}
