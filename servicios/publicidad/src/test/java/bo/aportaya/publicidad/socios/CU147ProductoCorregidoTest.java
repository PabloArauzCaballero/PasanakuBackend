package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza.EntradaRevision;
import bo.aportaya.publicidad.dominio.VersionDePieza;
import bo.aportaya.publicidad.infraestructura.CreativaRepositorio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio.Datos;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-147 con CU-112 · un producto aprobado que se corrige se revisa otra vez, las veces que haga falta, y vuelve a venderse. */
class CU147ProductoCorregidoTest extends BaseDeSocios {

    private CU112ModerarPieza cu112;
    private UUID socio;
    private UUID admin;
    private UUID producto;

    @BeforeEach
    void aLaVenta() {
        cu112 = new CU112ModerarPieza(
                datos, new CreativaRepositorio(), new Outbox("publicidad"), Reloj.delSistema(), transacciones);
        socio = socioActivoConProducto();
        admin = vinculado(socio, "ADMIN");
        producto = productoSintetico(socio, "PAUSADA", "PENDIENTE");
        moderar("APROBADA", null);
        assertThat(reanudar().estado()).isEqualTo("PUBLICADA");
    }

    private UUID pieza() {
        return UUID.fromString(
                uno("SELECT pieza_creativa_id::text FROM publicidad.publicacion_comercial WHERE id = ?", producto));
    }

    private static String moderacionDe(UUID pieza) {
        return uno("SELECT estado_moderacion FROM publicidad.pieza_creativa WHERE id = ?", pieza);
    }

    static String huella(UUID pieza) {
        var p = fixtura.fetchOne(
                "SELECT titulo, texto, url_recurso, tipo_recurso FROM publicidad.pieza_creativa WHERE id = ?", pieza);
        return VersionDePieza.de(
                p.get(0, String.class), p.get(1, String.class), p.get(2, String.class), p.get(3, String.class));
    }

    private void moderar(String decision, String motivo) {
        cu112.moderar(new EntradaRevision(pieza(), huella(pieza()), decision, motivo), sesionDe(usuario()));
    }

    private ProductoDelSocio reanudar() {
        return cu147.cambiarEstado(socio, producto, "REANUDAR", portal(admin), false);
    }

    private ProductoDelSocio corregir(String que, String valor) {
        return switch (que) {
            case "imagen" -> cu147.imagen(socio, producto, ArchivoPorLeer.de(png()), portal(admin), false);
            case "titulo" -> editar(new Datos(valor, null, null, null, null, null, null));
            default -> editar(new Datos(null, valor, null, null, null, null, null));
        };
    }

    private ProductoDelSocio editar(Datos cambios) {
        return cu147.editar(socio, producto, cambios, portal(admin), false);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"imagen", "titulo", "texto"})
    @DisplayName("compensa: un producto aprobado que se corrige se revisa otra vez y vuelve a la venta")
    void vuelveALaVenta(String que) {
        UUID aprobada = pieza();

        var corregido = corregir(que, "Corregido");

        assertThat(corregido.estado()).isEqualTo("PAUSADA");
        assertThat(corregido.estadoModeracion()).isEqualTo("PENDIENTE");
        assertThat(pieza()).isNotEqualTo(aprobada);
        assertThat(moderacionDe(aprobada)).as("la revisada queda como estaba").isEqualTo("APROBADA");
        assertThatThrownBy(this::reanudar).isInstanceOfSatisfying(ErrorDeSocio.class, x -> assertThat(x.codigo())
                .isEqualTo("AP-CU147-02"));

        moderar("APROBADA", null);
        assertThat(reanudar().estado()).isEqualTo("PUBLICADA");
    }

    @Test
    @DisplayName(
            "rechaza y vuelve a pedir: el negocio ve el motivo, corrige dos veces seguidas y se revisa una sola pieza")
    void rechazadoYCorregido() {
        corregir("titulo", "Primera");
        moderar("RECHAZADA", "La foto no es del producto");
        UUID rechazada = pieza();
        var visto = cu147.editar(
                socio,
                producto,
                new Datos(null, null, new BigDecimal("50.00"), null, null, null, null),
                portal(admin),
                false);
        assertThat(visto.motivoRechazo()).isEqualTo("La foto no es del producto");
        assertThat(pieza()).as("el precio no pasa por moderacion").isEqualTo(rechazada);

        corregir("texto", "Segunda");
        UUID enRevision = pieza();
        var tercera = corregir("titulo", "Tercera");

        assertThat(enRevision).isNotEqualTo(rechazada);
        assertThat(pieza()).as("nadie la reviso todavia: es la misma").isEqualTo(enRevision);
        assertThat(tercera.titulo()).isEqualTo("Tercera");
        assertThat(tercera.texto()).isEqualTo("Segunda");
        moderar("APROBADA", null);
        assertThat(reanudar().estado()).isEqualTo("PUBLICADA");
    }

    @Test
    @DisplayName("compensa lo ya trabado: una pieza PENDIENTE con revisión se destraba con la próxima corrección")
    void productoYaTrabado() {
        fixtura.execute("UPDATE publicidad.pieza_creativa SET estado_moderacion = 'PENDIENTE' WHERE id = ?", pieza());
        assertThatThrownBy(() -> moderar("APROBADA", null))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        x -> assertThat(x.codigo().valor()).isEqualTo("AP-CU112-01"));

        corregir("texto", "Lo corrijo otra vez");
        moderar("APROBADA", null);

        assertThat(contar("SELECT count(*) FROM publicidad.revision_creativa WHERE pieza_creativa_id = ?", pieza()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: dos moderadores a la vez sobre el corregido, uno decide y el otro recibe AP-CU112-01")
    void dosModeradores() throws Exception {
        corregir("titulo", "Corregido");
        var uno = sesionDe(usuario());
        var otro = sesionDe(usuario());
        UUID pieza = pieza();
        var largada = new CyclicBarrier(2);
        List<String> salidas;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var turnos = hilos.invokeAll(List.<Callable<String>>of(
                    () -> decidir(largada, uno, new EntradaRevision(pieza, huella(pieza), "APROBADA", null)),
                    () -> decidir(largada, otro, new EntradaRevision(pieza, huella(pieza), "RECHAZADA", "No se lee"))));
            salidas = List.of(turnos.get(0).get(), turnos.get(1).get());
        }

        assertThat(salidas).contains("AP-CU112-01");
        assertThat(salidas).containsAnyOf("APROBADA", "RECHAZADA");
        assertThat(salidas).contains(moderacionDe(pieza()));
        assertThat(contar("SELECT count(*) FROM publicidad.revision_creativa WHERE pieza_creativa_id = ?", pieza()))
                .isEqualTo(1);
    }

    /** Lo que puede fallar se prepara antes: un hilo que no llega a la largada no deja al otro esperando para siempre. */
    private String decidir(CyclicBarrier largada, ContextoSesion moderador, EntradaRevision entrada) throws Exception {
        largada.await(30, TimeUnit.SECONDS);
        try {
            return cu112.moderar(entrada, moderador).estadoModeracion();
        } catch (ErrorDeNegocio ganoElOtro) {
            return ganoElOtro.codigo().valor();
        }
    }
}
