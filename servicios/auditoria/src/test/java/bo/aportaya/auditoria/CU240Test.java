package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero.Lector;
import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero.Vista;
import bo.aportaya.auditoria.dominio.Tablero.Armado;
import bo.aportaya.auditoria.dominio.Tablero.Tarjeta;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-240 · armar, cambiar, copiar y borrar un tablero, contra PostgreSQL real y con el rol del servicio. */
class CU240Test extends BaseDeTableros {

    private Vista crear(Lector quien, String... codigos) {
        return en(() -> cu240.crear(UUID.randomUUID(), armado("Mi día", codigos), quien));
    }

    @Test
    @DisplayName(
            "Dada una persona que ve el tablero financiero · Cuando guarda un tablero con dos indicadores de su área"
                    + " · Entonces al reabrirlo vuelve con el mismo nombre, orden y gráficos")
    void criterio1() {
        var tesorera = financiera();
        var pedido = new Armado("Mi día", "DIA", List.of(new Tarjeta(mora, "TABLA"), new Tarjeta(saldo, "CIFRA")));

        Vista creado = en(() -> cu240.crear(UUID.randomUUID(), pedido, tesorera));
        Vista vuelto = en(() -> cu240.ver(creado.tablero().id(), tesorera));

        assertThat(vuelto.tablero().armado()).isEqualTo(pedido);
        assertThat(vuelto.propio()).isTrue();
        assertThat(vuelto.sinPermiso()).isEmpty();
        assertThat(vuelto.tablero().version()).isEqualTo(1);
        assertThat(en(() -> cu240.disponibles(tesorera)))
                .extracting(d -> d.codigo())
                .contains(saldo, mora)
                .doesNotContain(altas);
    }

    @Test
    @DisplayName("Dada una persona que ve el tablero comercial · Cuando intenta guardar un indicador financiero ·"
            + " Entonces se rechaza con AP-CU240-02 y no se guarda nada")
    void criterio2() {
        var vendedora = comercial();
        rechaza("AP-CU240-02", 422, () -> cu240.crear(UUID.randomUUID(), armado("x", altas, saldo), vendedora));
        rechaza("AP-CU240-02", 422, () -> cu240.crear(UUID.randomUUID(), armado("x", "NO_EXISTE"), vendedora));
        rechaza("AP-CU240-02", 422, () -> cu240.crear(UUID.randomUUID(), armado("x", altas, altas), vendedora));
        rechaza("AP-CU240-02", 422, () -> cu240.crear(UUID.randomUUID(), armado("x"), vendedora));

        assertThat(en(() -> cu240.listar(vendedora, 1, 20)).total()).isZero();
    }

    @Test
    @DisplayName(
            "Dado un tablero de otra persona que no se comparte · Cuando alguien intenta verlo, cambiarlo, copiarlo"
                    + " o borrarlo · Entonces se rechaza con AP-CU240-01 y el tablero sigue igual")
    void criterio3() {
        var duena = financiera();
        var otra = financiera();
        UUID id = crear(duena, saldo).tablero().id();

        rechaza("AP-CU240-01", 404, () -> cu240.ver(id, otra));
        rechaza("AP-CU240-01", 404, () -> cu240.cambiar(id, 1, armado("robado", mora), otra));
        rechaza("AP-CU240-01", 404, () -> cu240.copiar(id, UUID.randomUUID(), otra));
        rechaza("AP-CU240-01", 404, () -> {
            cu240.borrar(id, 1, otra);
            return null;
        });
        assertThat(en(() -> cu240.listar(otra, 1, 20)).tableros()).isEmpty();
        assertThat(en(() -> cu240.ver(id, duena)).tablero().armado()).isEqualTo(armado("Mi día", saldo));
    }

    @Test
    @DisplayName("Dado un tablero que cambió después de leerlo · Cuando se guarda con la versión vieja · Entonces se"
            + " rechaza con AP-CU240-03 y queda lo que ya estaba")
    void criterio4() {
        var tesorera = financiera();
        UUID id = crear(tesorera, saldo).tablero().id();
        en(() -> cu240.cambiar(id, 1, armado("Segundo", mora, saldo), tesorera));

        rechaza("AP-CU240-03", 409, () -> cu240.cambiar(id, 1, armado("Tercero", saldo), tesorera));
        rechaza("AP-CU240-03", 409, () -> {
            cu240.borrar(id, 1, tesorera);
            return null;
        });

        var queda = en(() -> cu240.ver(id, tesorera)).tablero();
        assertThat(queda.armado()).isEqualTo(armado("Segundo", mora, saldo));
        assertThat(queda.version()).isEqualTo(2);
    }

    @Test
    @DisplayName("reintento: la misma clave devuelve el mismo tablero y no crea otro")
    void reintento() {
        var tesorera = financiera();
        UUID clave = UUID.randomUUID();
        var primero = en(() -> cu240.crear(clave, armado("Uno", saldo), tesorera));
        var segundo = en(() -> cu240.crear(clave, armado("Uno", saldo), tesorera));

        assertThat(segundo.tablero().id()).isEqualTo(primero.tablero().id());
        assertThat(en(() -> cu240.listar(tesorera, 1, 20)).total()).isEqualTo(1);
        // La clave es de cada persona: la de otra no trae este tablero.
        var ajeno = en(() -> cu240.crear(clave, armado("Otro", saldo), financiera()));
        assertThat(ajeno.tablero().id()).isNotEqualTo(primero.tablero().id());
    }

    @Test
    @DisplayName("concurrencia: con 29 guardados, dos pedidos a la vez dejan 30 y el otro se rechaza con AP-CU240-04")
    void concurrenciaEnElTope() throws Exception {
        var tesorera = financiera();
        for (int i = 1; i < POR_PERSONA; i++) {
            crear(tesorera, saldo);
        }
        Callable<Boolean> otro = () -> {
            try {
                crear(tesorera, saldo);
                return true;
            } catch (bo.aportaya.plataforma.dominio.ErrorDeNegocio lleno) {
                assertThat(lleno.codigo().valor()).isEqualTo("AP-CU240-04");
                return false;
            }
        };
        int guardados = 0;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (var f : hilos.invokeAll(List.of(otro, otro))) {
                guardados += f.get() ? 1 : 0;
            }
        }
        assertThat(guardados).isEqualTo(1);
        assertThat(en(() -> cu240.listar(tesorera, 2, 20)))
                .as("la segunda página trae los que faltan")
                .satisfies(p -> {
                    assertThat(p.total()).isEqualTo(30);
                    assertThat(p.tableros()).hasSize(10);
                });
    }

    @Test
    @DisplayName(
            "reintento de borrar: la primera vez deja de verse con sus tarjetas, y la segunda se rechaza con AP-CU240-01")
    void borrar() {
        var tesorera = financiera();
        UUID id = crear(tesorera, saldo, mora).tablero().id();
        en(() -> {
            cu240.borrar(id, 1, tesorera);
            return null;
        });

        rechaza("AP-CU240-01", 404, () -> {
            cu240.borrar(id, 1, tesorera);
            return null;
        });
        rechaza("AP-CU240-01", 404, () -> cu240.ver(id, tesorera));
        assertThat(dslFixtura.fetchValue("SELECT count(*) FROM auditoria.tarjeta_de_tablero WHERE tablero_id = ?", id))
                .isEqualTo(0L);
    }
}
