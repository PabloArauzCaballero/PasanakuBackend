package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto;
import bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto.Opcion;
import bo.aportaya.erp.dominio.LibroContable;
import bo.aportaya.erp.infraestructura.CentrosDeCostoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-103 · que centro y que cuenta se ofrecen al cargar una compra. El libro es el doble declarado de {@link BaseDeErp}. */
class CU103OpcionesDeGastoTest extends BaseDeErp {

    private final ContextoSesion quien = contextoDe(fixtura.usuario());

    private CU103OpcionesDeGasto con(LibroContable otro) {
        return new CU103OpcionesDeGasto(
                new Datos(dsl), new CentrosDeCostoRepositorio(), otro, transaccion.getTransactionManager());
    }

    @Test
    @DisplayName("cuadre · ofrece los centros en uso y las cuentas de gasto a las que se puede asentar, y no las demas")
    void ofrece() {
        String clave = UUID.randomUUID().toString().substring(0, 6);
        UUID activo = fixtura.centroDeCosto("CO-" + clave, "AREA");
        UUID apagado = fixtura.centroDeCosto("CX-" + clave, "AREA");
        dslFixtura.execute("UPDATE erp.centro_costo SET activo = false WHERE id = ?", apagado);
        UUID gasto = fixtura.cuenta("5.O." + clave, "EGRESO", "DEUDORA");
        UUID banco = fixtura.cuenta("1.O." + clave, "ACTIVO", "DEUDORA");

        var opciones = con(libro).consultar(quien);

        assertThat(opciones.cuentasDisponibles()).isTrue();
        assertThat(opciones.centros()).extracting(Opcion::id).contains(activo).doesNotContain(apagado);
        assertThat(opciones.cuentas()).extracting(Opcion::id).contains(gasto).doesNotContain(banco);
    }

    @Test
    @DisplayName(
            "compensa · con el libro sin contestar, los centros van igual y las cuentas se declaran no disponibles")
    void sinLibro() {
        var caido = (LibroContable) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {LibroContable.class}, (p, m, a) -> Optional.empty());
        fixtura.centroDeCosto("CS-" + UUID.randomUUID().toString().substring(0, 6), "AREA");

        var opciones = con(caido).consultar(quien);

        assertThat(opciones.cuentasDisponibles()).isFalse();
        assertThat(opciones.cuentas()).isEmpty();
        assertThat(opciones.centros()).isNotEmpty();
    }
}
