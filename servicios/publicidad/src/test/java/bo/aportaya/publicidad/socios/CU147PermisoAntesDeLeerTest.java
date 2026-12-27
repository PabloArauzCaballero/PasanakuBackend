package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.aplicacion.FotosDelProducto;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.FotosDelProductoRepositorio;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 127 · lo que sube un negocio: primero el permiso y el peso, despues el archivo. */
class CU147PermisoAntesDeLeerTest extends BaseDeSocios {

    private static final int MB = 1024 * 1024;

    private final AtomicInteger lecturas = new AtomicInteger();
    private FotosDelProducto fotos;
    private UUID socio;
    private UUID producto;
    private UUID operadora;

    @BeforeEach
    void armar() {
        fotos = new FotosDelProducto(tx, roles, new FotosDelProductoRepositorio(), almacen, Reloj.delSistema());
        socio = socioActivoConProducto();
        operadora = usuario();
        producto = productoSintetico(socio, "BORRADOR", "APROBADA");
    }

    private ArchivoPorLeer contado(long bytes) {
        return new ArchivoPorLeer(bytes, () -> {
            lecturas.incrementAndGet();
            return new byte[(int) bytes];
        });
    }

    private void rechaza(int estado, ThrowingCallable subida) {
        assertThatThrownBy(subida).isInstanceOfSatisfying(ErrorDeSocio.class, x -> assertThat(x.estado())
                .isEqualTo(estado));
        assertThat(lecturas).hasValue(0);
    }

    private static String clave() {
        return UUID.randomUUID().toString();
    }

    @Test
    @DisplayName("rechaza a quien no es de ese negocio (404) sin leer lo que subio")
    void sinPermiso() {
        var ajeno = portal(vinculado(socioNuevo(), "ADMIN"));
        rechaza(404, () -> cu147.imagen(socio, producto, contado(10), ajeno, false));
        rechaza(404, () -> fotos.agregar(socio, producto, contado(10), null, clave(), ajeno, false));
        rechaza(404, () -> cu144.cargar(socio, contado(10), contado(10), clave(), ajeno, false));
        rechaza(404, () -> documentos.subir(UUID.randomUUID(), "NIT", contado(10), clave(), sesionDe(operadora)));
    }

    @Test
    @DisplayName("rechaza lo pasado de peso por un byte (413) sin leerlo; justo en el limite, lo lee")
    void peso() {
        var admin = portal(vinculado(socio, "ADMIN"));
        UUID nuevo = socioNuevo();
        rechaza(413, () -> cu147.imagen(socio, producto, contado(5 * MB + 1), admin, false));
        rechaza(413, () -> fotos.agregar(socio, producto, contado(5 * MB + 1), null, clave(), admin, false));
        rechaza(413, () -> cu144.cargar(socio, contado(2 * MB + 1), null, clave(), admin, false));
        rechaza(413, () -> cu144.cargar(socio, contado(2 * MB), contado(50L * MB + 1), clave(), admin, false));
        rechaza(413, () -> documentos.subir(nuevo, "NIT", contado(10L * MB + 1), clave(), sesionDe(operadora)));

        // En el limite se leen, y los para su contenido: son ceros, no una foto ni un documento.
        assertThatThrownBy(() -> cu147.imagen(socio, producto, contado(5 * MB), admin, false))
                .hasMessageContaining("JPEG");
        assertThatThrownBy(() -> documentos.subir(nuevo, "NIT", contado(10L * MB), clave(), sesionDe(operadora)))
                .hasMessageContaining("PDF");
        assertThat(lecturas).hasValue(2);
    }
}
