package bo.aportaya.publicidad.socios;

import static bo.aportaya.plataforma.dominio.ArchivoPorLeer.de;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.socios.aplicacion.LimitesDelPaquete;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Invitado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio.Capacidad;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio.Tope;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * E7 · CU-175: los paquetes contra PostgreSQL real. R-PUB-31 (uno vigente, solo con el negocio aprobado, y sin paquete no
 * se publica) y R-PUB-32 (los topes, tambien con dos altas a la vez y sin pasar por Java). Datos SINTETICOS.
 */
class CU175PaquetesDeSocioTest extends BaseDeSocios {

    static PaqueteDeSocio pedido(Integer productos, Integer usuarios, boolean importacion, String... categorias) {
        return new PaqueteDeSocio(
                null,
                "PRUEBA_" + SECUENCIA.incrementAndGet(),
                "Paquete de prueba",
                "Sintetico",
                productos,
                2,
                usuarios,
                true,
                false,
                importacion,
                categorias.length == 0,
                Set.of(categorias),
                "ACTIVO",
                0,
                0);
    }

    PaqueteDeSocio crear(PaqueteDeSocio p) {
        return cu175.crear(p, UUID.randomUUID().toString(), sesionDe(usuario()));
    }

    void habilitar(UUID socio, UUID paquete) {
        cu175.habilitar(socio, paquete, null, UUID.randomUUID().toString(), sesionDe(usuario()));
    }

    static void rechaza(int estado, String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        CU145PermisosDelUsuarioTest.rechaza(estado, codigo, accion);
    }

    static PaqueteDeSocio con(PaqueteDeSocio p, String estado, Integer maxProductos) {
        return new PaqueteDeSocio(
                p.id(),
                p.codigo(),
                p.nombre(),
                p.descripcion(),
                maxProductos,
                p.maxSucursales(),
                p.maxUsuarios(),
                p.incluyeChat(),
                p.incluyePublicidad(),
                p.incluyeImportacion(),
                p.todasLasCategorias(),
                p.categorias(),
                estado,
                p.version(),
                0);
    }

    @Test
    @DisplayName(
            "Dado un negocio con su expediente sin aprobar · Cuando el operador intenta habilitarle un paquete · Entonces recibe 409 AP-CU175-04")
    void soloAprobado() {
        UUID socio = socioNuevo();
        rechaza(409, "AP-CU175-04", () -> habilitar(socio, GENERAL));
        assertThatThrownBy(() -> fixtura.execute(
                        """
                        INSERT INTO publicidad.paquete_asignado_socio (socio_comercial_id, paquete_socio_id, clave_idempotencia, vigente_desde)
                        VALUES (?, ?, ?, now())
                        """,
                        socio,
                        GENERAL,
                        UUID.randomUUID().toString()))
                .hasMessageContaining("R-PUB-31");
    }

    @Test
    @DisplayName(
            "reintento de la habilitación: la misma clave no asigna dos veces, y cambiar de paquete deja la historia")
    void historia() {
        UUID socio = socioActivoConProducto();
        var chico = crear(pedido(5, 5, true));
        String clave = UUID.randomUUID().toString();
        cu175.habilitar(socio, chico.id(), "Cambio de prueba", clave, sesionDe(usuario()));
        var v = cu175.habilitar(socio, chico.id(), "Cambio de prueba", clave, sesionDe(usuario()));
        assertThat(v.paquete().codigo()).isEqualTo(chico.codigo());
        assertThat(v.productos()).isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM publicidad.paquete_asignado_socio WHERE socio_comercial_id = ?", socio))
                .isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.paquete_asignado_socio WHERE socio_comercial_id = ? AND vigente_hasta IS NULL",
                        socio))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza editar sobre una versión vieja (AP-CU175-02), habilitar uno retirado (01) y repetir el código (03)")
    void editar() {
        var p = crear(pedido(5, 5, true));
        var editado = cu175.editar(con(p, "ACTIVO", 7), sesionDe(usuario()));
        assertThat(editado.maxProductos()).isEqualTo(7);
        assertThat(editado.version()).isEqualTo(1);
        rechaza(409, "AP-CU175-02", () -> cu175.editar(con(p, "ACTIVO", 9), sesionDe(usuario())));
        cu175.editar(con(editado, "RETIRADO", 7), sesionDe(usuario()));
        UUID socio = socioActivoConProducto();
        rechaza(409, "AP-CU175-01", () -> habilitar(socio, p.id()));
        rechaza(409, "AP-CU175-03", () -> crear(p));
        assertThatThrownBy(() -> crear(pedido(1, 1, true, "NO_EXISTE"))).isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("rechaza publicar sin paquete a un negocio con expediente (R-PUB-31)")
    void publicarExigePaquete() {
        UUID socio = expedienteCompleto(usuario());
        resolver(socio, "APROBAR", null, sesionDe(usuario()));
        assertThatThrownBy(() -> productoSintetico(socio, "PUBLICADA", "APROBADA"))
                .hasMessageContaining("R-PUB-31");
        habilitarGeneral(socio);
        assertThat(productoSintetico(socio, "PUBLICADA", "APROBADA")).isNotNull();
    }

    @Test
    @DisplayName(
            "Dado un negocio con un solo lugar libre para productos · Cuando dos personas cargan uno cada una al mismo tiempo · Entonces entra uno y el otro es rechazado por R-PUB-32")
    void topeConcurrente() throws Exception {
        UUID socio = socioActivoConProducto(); // ya tiene 1
        habilitar(socio, crear(pedido(2, 5, true)).id());
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        java.util.concurrent.Callable<String> alta = () -> {
            largada.await();
            try {
                productoSintetico(socio, "BORRADOR", "PENDIENTE");
                return "ENTRA";
            } catch (RuntimeException e) {
                return e.getMessage().contains("R-PUB-32") ? "R-PUB-32" : e.toString();
            }
        };
        var una = hilos.submit(alta);
        var otra = hilos.submit(alta);
        largada.countDown();
        List<String> salidas = List.of(una.get(), otra.get());
        hilos.shutdown();
        assertThat(salidas).containsExactlyInAnyOrder("ENTRA", "R-PUB-32");
        System.out.println("CONCURRENCIA | dos altas en el ultimo lugar del paquete -> " + salidas);
        // Retirar libera el lugar.
        fixtura.execute(
                "UPDATE publicidad.publicacion_comercial SET estado = 'RETIRADA' WHERE id = (SELECT id FROM publicidad.publicacion_comercial WHERE socio_comercial_id = ? LIMIT 1)",
                socio);
        assertThat(productoSintetico(socio, "BORRADOR", "PENDIENTE")).isNotNull();
    }

    @Test
    @DisplayName(
            "rechaza al usuario que pasa el tope del paquete (409 AP-CU145-13, R-PUB-32) sin mandarle ningún correo")
    void topeDeUsuarios() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        habilitar(socio, crear(pedido(null, 1, true)).id());
        rechaza(
                409,
                "AP-CU145-13",
                () -> cu145.invitar(
                        socio,
                        new Invitado("sobra@ejemplo.bo", "Persona Prueba", null, null),
                        rol("VENTAS"),
                        UUID.randomUUID().toString(),
                        portal(admin),
                        false));
        assertThat(accesos.correosEnviados).isEmpty();
        assertThatThrownBy(() -> vinculado(socio, "VENTAS")).hasMessageContaining("R-PUB-32");
    }

    @Test
    @DisplayName("rechaza lo que el paquete no incluye: cupo, capacidad y categoría, cada uno con su código")
    void interfazParaOtrosLotes() {
        UUID socio = socioActivoConProducto();
        habilitar(socio, crear(pedido(3, 5, false, "HOGAR")).id());
        var limites = new LimitesDelPaquete(paquetesRepo);
        var ctx = sesionDe(usuario());
        tx.en(ctx, d -> {
            limites.exigirCupo(d, socio, Tope.SUCURSALES, () -> 1);
            limites.exigirCategoria(d, socio, "HOGAR");
            limites.exigirIncluido(d, socio, Capacidad.CHAT);
            return null;
        });
        rechaza(
                409,
                "AP-CU175-05",
                () -> tx.en(ctx, d -> {
                    limites.exigirCupo(d, socio, Tope.SUCURSALES, () -> 2);
                    return null;
                }));
        rechaza(
                409,
                "AP-CU175-06",
                () -> tx.en(ctx, d -> {
                    limites.exigirCategoria(d, socio, "MODA");
                    return null;
                }));
        rechaza(
                409,
                "AP-CU175-06",
                () -> tx.en(ctx, d -> {
                    limites.exigirIncluido(d, socio, Capacidad.PUBLICIDAD);
                    return null;
                }));
        // El producto sintetico no tiene categoria: fuera del paquete, la base lo frena aunque nadie pregunte.
        assertThatThrownBy(() -> productoSintetico(socio, "BORRADOR", "PENDIENTE"))
                .hasMessageContaining("R-PUB-32");
        assertThatThrownBy(() -> cu144.cargar(
                        socio,
                        de(csv("Pan,x,1.00,1,1,HOGAR,,")),
                        null,
                        UUID.randomUUID().toString(),
                        ctx,
                        true))
                .hasStackTraceContaining("R-PUB-32");
    }

    @Test
    @DisplayName(
            "Dado un negocio que ya operaba antes de que existieran los paquetes · Cuando se aplica la migración, una o más veces · Entonces queda con GENERAL, sin topes, y sigue pudiendo lo mismo")
    void migracion() throws Exception {
        UUID viejo = UUID.randomUUID();
        long n = SECUENCIA.incrementAndGet();
        fixtura.execute(
                """
                INSERT INTO publicidad.socio_comercial (id, razon_social, numero_documento, email_contacto, estado, creado_en)
                VALUES (?, 'Comercio anterior', ?, 'viejo@ejemplo.bo', 'ACTIVO', now())
                """,
                viejo,
                "V" + n);
        String sql = java.nio.file.Files.readString(java.nio.file.Path.of("../../sql/40_reglas/restricciones.sql"));
        int desde = sql.indexOf("-- Migracion: los negocios que ya operaban");
        String migracion = sql.substring(desde, sql.indexOf(";", desde) + 1);
        fixtura.execute(migracion);
        int segunda = fixtura.execute(migracion);
        assertThat(segunda).isZero();
        // Uno aprobado con el flujo nuevo no se salta el paso de paquete, aunque el esquema se vuelva a aplicar.
        UUID nuevo = expedienteCompleto(usuario());
        resolver(nuevo, "APROBAR", null, sesionDe(usuario()));
        assertThat(fixtura.execute(migracion)).isZero();
        assertThat(cu175.ver(viejo, sesionDe(usuario()), true).paquete().codigo())
                .isEqualTo("GENERAL");
    }

    @Test
    @DisplayName("rechaza el tope con su máximo en el detalle, para que la pantalla lo explique")
    void detalleDelTope() {
        UUID socio = socioActivoConProducto();
        habilitar(socio, crear(pedido(1, 5, true)).id());
        assertThatThrownBy(() -> tx.en(sesionDe(usuario()), d -> {
                    new LimitesDelPaquete(paquetesRepo).exigirCupo(d, socio, Tope.PRODUCTOS, () -> 1);
                    return null;
                }))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class,
                        x -> assertThat(x.detalle()).containsEntry("maximo", 1).containsEntry("tope", "PRODUCTOS"));
    }

    @Test
    @DisplayName(
            "cuadre: quien mira su paquete desde el portal ve cuántos usuarios tiene el negocio, no solo a sí mismo")
    void cuentaATodos() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        vinculado(socio, "VENTAS");
        vinculado(socio, "ATENCION");
        assertThat(cu175.ver(socio, portal(admin), false).usuarios()).isEqualTo(3);
    }

    @Test
    @DisplayName("rls: el operador ve el catálogo de paquetes con el rol real del servicio")
    void catalogoDePaquetes() {
        assertThat(cu175.listar(sesionDe(usuario())))
                .extracting(PaqueteDeSocio::id)
                .contains(GENERAL);
        assertThat(cu175.categorias(sesionDe(usuario()))).isNotEmpty();
    }
}
