package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.ImagenesDeLaTienda;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio;
import bo.aportaya.publicidad.infraestructura.ImagenesDeLaTiendaRepositorio;
import bo.aportaya.publicidad.infraestructura.ListadosDePublicidadRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.FotosDelProducto;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.FotoDelProducto;
import bo.aportaya.publicidad.socios.infraestructura.FotosDelProductoRepositorio;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-147 6 · las fotos adicionales y sus bytes, contra PostgreSQL real con el rol del servicio y el almacen doble. */
class CU147FotosDelProductoTest extends BaseDeSocios {

    private FotosDelProducto fotos;
    private ImagenesDeLaTienda imagenes;
    private UUID socio;
    private UUID ventas;
    private UUID producto;

    @BeforeEach
    void armar() {
        fotos = new FotosDelProducto(tx, roles, new FotosDelProductoRepositorio(), almacen, Reloj.delSistema());
        imagenes = new ImagenesDeLaTienda(tx, new ImagenesDeLaTiendaRepositorio(), almacen);
        socio = socioActivoConProducto();
        ventas = vinculado(socio, "VENTAS");
        producto = productoSintetico(socio, "PUBLICADA", "APROBADA");
    }

    private List<FotoDelProducto> agregar(String clave) {
        return fotos.agregar(
                socio,
                producto,
                ArchivoPorLeer.de(FotoConMetadatos.jpeg(true)),
                "De costado",
                clave,
                portal(ventas),
                false);
    }

    private static String clave() {
        return UUID.randomUUID().toString();
    }

    private static UUID piezaDe(UUID foto) {
        return UUID.fromString(uno("SELECT pieza_creativa_id FROM publicidad.publicacion_imagen WHERE id = ?", foto));
    }

    private static void moderar(UUID pieza, String estado) {
        fixtura.execute("UPDATE publicidad.pieza_creativa SET estado_moderacion = ? WHERE id = ?", estado, pieza);
    }

    private List<String> enLaTienda() {
        var cu138 = new CU138ConsultarCatalogoDeAliados(
                datos,
                new CatalogoDeAliadosRepositorio(),
                new GuardadosRepositorio(),
                new ImagenesDeLaTiendaRepositorio(),
                Reloj.delSistema());
        return new TransactionTemplate(transacciones)
                .execute(t -> cu138.una(producto, sesionDe(usuario()))).orElseThrow().fotos().stream()
                        .map(CU138ConsultarCatalogoDeAliados.Foto::url)
                        .toList();
    }

    @Test
    @DisplayName(
            "Dado un producto PUBLICADA · Cuando el negocio le suma una foto · Entonces el producto sigue a la venta y la foto se ve recién cuando moderación la aprueba")
    void sumarNoSacaDeLaVenta() {
        int antes = enLaTienda().size();
        String clave = clave();
        UUID foto = agregar(clave).getLast().id();
        assertThat(agregar(clave)).as("la misma clave no la duplica").hasSize(2);
        assertThat(uno("SELECT estado FROM publicidad.publicacion_comercial WHERE id = ?", producto))
                .isEqualTo("PUBLICADA");
        UUID pieza = piezaDe(foto);
        assertThat(enLaTienda()).hasSize(antes);
        assertThat(imagenes.publica(pieza)).as("sin aprobar no se sirve").isEmpty();
        assertThat(imagenes.deModeracion(pieza, sesionDe(usuario())))
                .as("quien modera si la ve")
                .isPresent();

        moderar(pieza, "APROBADA");
        assertThat(enLaTienda()).hasSize(antes + 1).last().asString().contains(pieza.toString());
        byte[] servida = imagenes.publica(pieza).orElseThrow().datos();
        assertThat(new String(servida, StandardCharsets.ISO_8859_1)).doesNotContain("GPS");

        fotos.quitar(socio, producto, foto, portal(ventas), false);
        assertThat(imagenes.publica(pieza)).as("quitada deja de servirse").isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza sumar una foto con el almacén caído: 503 AP-CU147-09, nada cambia y la misma clave la termina")
    void almacenCaido() {
        String clave = clave();
        almacen.caido = true;
        assertThatThrownBy(() -> agregar(clave)).isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
            assertThat(e.estado()).isEqualTo(503);
            assertThat(e.codigo()).isEqualTo("AP-CU147-09");
        });
        assertThat(fotos.listar(socio, producto, portal(ventas), false)).hasSize(1);
        almacen.caido = false;
        assertThat(agregar(clave)).hasSize(2);
    }

    @Test
    @DisplayName(
            "compensa: la foto que tenía el producto al comprarlo se sigue sirviendo después de corregirlo; sin compras, no")
    void laDeLoComprado() {
        cu147.imagen(socio, producto, ArchivoPorLeer.de(FotoConMetadatos.jpeg(true)), portal(ventas), false);
        UUID vendida = portada();
        moderar(vendida, "APROBADA");
        fixtura.execute("UPDATE publicidad.publicacion_comercial SET estado = 'PUBLICADA' WHERE id = ?", producto);
        VentasDelSocioRepositorioTest.compra(socio, producto, "PAGADA", null, "10.00");

        cu147.imagen(socio, producto, ArchivoPorLeer.de(FotoConMetadatos.jpeg(true)), portal(ventas), false);
        UUID sinVender = portada();
        moderar(sinVender, "APROBADA");
        cu147.imagen(socio, producto, ArchivoPorLeer.de(FotoConMetadatos.jpeg(true)), portal(ventas), false);

        assertThat(portada()).isNotIn(vendida, sinVender);
        assertThat(imagenes.publica(vendida)).as("alguien la compró").isPresent();
        assertThat(imagenes.publica(sinVender)).as("nadie la compró").isEmpty();
    }

    private UUID portada() {
        return UUID.fromString(
                uno("SELECT pieza_creativa_id FROM publicidad.publicacion_comercial WHERE id = ?", producto));
    }

    @Test
    @DisplayName("rechaza la décima adicional (AP-CU147-06, R-PUB-18) y, al quitar una, reusa su lugar")
    void hastaNueve() {
        List<FotoDelProducto> todas = List.of();
        for (int i = 0; i < FotosDelProducto.ADICIONALES; i++) {
            todas = agregar(clave());
        }
        assertThat(todas)
                .hasSize(10)
                .first()
                .extracting(FotoDelProducto::portada)
                .isEqualTo(true);
        assertThatThrownBy(() -> agregar(clave())).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU147-06"));
        UUID tercera = todas.get(3).id();
        fotos.quitar(socio, producto, tercera, portal(ventas), false);
        fotos.quitar(socio, producto, tercera, portal(ventas), false);
        UUID quitada = piezaDe(tercera);
        var cola = new TransactionTemplate(transacciones).execute(t -> new ListadosDePublicidadRepositorio()
                .piezas(dsl, "PENDIENTE", java.util.Optional.empty(), java.util.Optional.empty(), 1000));
        assertThat(cola)
                .as("nadie modera una foto que ya no se va a mostrar")
                .isNotEmpty()
                .noneMatch(p -> p.id().equals(quitada));
        assertThat(agregar(clave()).get(3).id()).isNotEqualTo(tercera);
        assertThatThrownBy(() -> fixtura.execute(
                        "UPDATE publicidad.publicacion_imagen SET orden = 10 WHERE publicacion_comercial_id = ?",
                        producto))
                .hasMessageContaining("ck_publicacion_imagen_orden");
    }

    @Test
    @DisplayName(
            "Dado un producto con varias fotos adicionales · Cuando el negocio las reordena · Entonces quedan en ese orden, y una lista que ya no coincide recibe 409 AP-CU147-07 sin cambiar nada")
    void ordenar() {
        agregar(clave());
        agregar(clave());
        var ids = new ArrayList<>(agregar(clave()).stream()
                .filter(f -> !f.portada())
                .map(FotoDelProducto::id)
                .toList());
        Collections.reverse(ids);
        assertThat(fotos.ordenar(socio, producto, ids, portal(ventas), false))
                .extracting(FotoDelProducto::id)
                .endsWith(ids.toArray(UUID[]::new));
        for (List<UUID> mala : List.of(ids.subList(0, 2), List.of(ids.get(0), ids.get(0), ids.get(1)))) {
            assertThatThrownBy(() -> fotos.ordenar(socio, producto, mala, portal(ventas), false))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.codigo()).isEqualTo("AP-CU147-07"));
        }
    }

    @Test
    @DisplayName("rechaza a otro negocio 404, ATENCION 403, producto retirado 409, y un PDF con nombre de foto 422")
    void rechazos() {
        UUID ajeno = vinculado(socioActivoConProducto(), "ADMIN");
        UUID atencion = vinculado(socio, "ATENCION");
        UUID foto = agregar(clave()).getLast().id();
        for (var caso : java.util.Map.of(ajeno, 404, atencion, 403).entrySet()) {
            assertThatThrownBy(() -> fotos.objeto(socio, producto, foto, portal(caso.getKey()), false))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(caso.getValue()));
            assertThatThrownBy(() -> fotos.quitar(socio, producto, foto, portal(caso.getKey()), false))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(caso.getValue()));
        }
        assertThatThrownBy(() ->
                        fotos.agregar(socio, producto, ArchivoPorLeer.de(pdf()), null, clave(), portal(ventas), false))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU147-05"));
        fixtura.execute("UPDATE publicidad.publicacion_comercial SET estado = 'RETIRADA' WHERE id = ?", producto);
        assertThatThrownBy(() -> agregar(clave()))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo()).isEqualTo("AP-CU147-01"));
    }

    @Test
    @DisplayName("rechaza servir un documento del expediente aunque una pieza aprobada lo nombre")
    void unDocumentoNoSeSirve() {
        String documento = almacen.guardar("socios/" + socio + "/documentos", pdf(), "application/pdf");
        UUID pieza = UUID.fromString(
                uno("SELECT pieza_creativa_id FROM publicidad.publicacion_comercial WHERE id = ?", producto));
        fixtura.execute("UPDATE publicidad.pieza_creativa SET url_recurso = ? WHERE id = ?", documento, pieza);
        assertThat(imagenes.publica(pieza)).isEmpty();
        assertThat(imagenes.deModeracion(pieza, sesionDe(usuario()))).isEmpty();
    }

    @Test
    @DisplayName("concurrencia: doce altas a la vez dejan nueve fotos, cada una en su lugar")
    void altasSimultaneas() throws Exception {
        var listo = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(12);
        List<Future<Boolean>> futuros = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            futuros.add(hilos.submit(() -> {
                listo.await();
                try {
                    agregar(clave());
                    return true;
                } catch (ErrorDeNegocio lleno) {
                    return false;
                }
            }));
        }
        listo.countDown();
        int entraron = 0;
        for (var f : futuros) {
            entraron += f.get() ? 1 : 0;
        }
        hilos.shutdown();
        assertThat(entraron).isEqualTo(9);
        assertThat(contar(
                        "SELECT count(DISTINCT orden) FROM publicidad.publicacion_imagen WHERE publicacion_comercial_id = ?",
                        producto))
                .isEqualTo(9);
    }

    @Test
    @DisplayName("rls: el negocio lista las fotos de su producto y otro negocio recibe 404")
    void listarSoloLasPropias() {
        agregar(clave());
        assertThat(fotos.listar(socio, producto, portal(ventas), false)).hasSize(2);
        UUID ajeno = vinculado(socioActivoConProducto(), "ADMIN");
        CU145PermisosDelUsuarioTest.rechaza(
                404, "AP-VAL-05", () -> fotos.listar(socio, producto, portal(ajeno), false));
    }
}
