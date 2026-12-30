package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CrearFondoDelGrupo;
import bo.aportaya.garantia.infraestructura.FondoDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Modelo A · el alta del fondo de cada grupo, contra PostgreSQL real. Datos sinteticos. */
class CUFondoDelGrupoTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID cuentaContable() {
        UUID grupo = fixtura.escenario(fixtura.usuario()).grupoId();
        UUID fondo = fixtura.fondo(grupo, "0.00");
        return dslFixtura
                .fetchOne("SELECT cuenta_contable_id FROM garantia.fondo_garantia WHERE id = ?", fondo)
                .get(0, UUID.class);
    }

    private CrearFondoDelGrupo servicio(String bob) {
        return new CrearFondoDelGrupo(new Datos(dsl), new FondoDelGrupoRepositorio(), bob, "");
    }

    private int fondosDe(UUID grupo) {
        return contar("SELECT count(*) FROM garantia.fondo_garantia WHERE grupo_id = ?", grupo);
    }

    @Test
    @DisplayName("idempotencia: el grupo que inicia tiene UN fondo, vacio, aunque el aviso se repita")
    void unoSolo() {
        var alta = servicio(cuentaContable().toString());
        UUID grupo = fixtura.escenario(fixtura.usuario()).grupoId();

        Boolean primera = transaccion.execute(t -> alta.alIniciar(grupo, Moneda.BOB, UUID.randomUUID()));
        Boolean segunda = transaccion.execute(t -> alta.alIniciar(grupo, Moneda.BOB, UUID.randomUUID()));

        assertThat(primera).isTrue();
        assertThat(segunda).isFalse();
        assertThat(fondosDe(grupo)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza: sin la cuenta contable no se arma, y una moneda sin cuenta no crea fondo")
    void sinCuenta() {
        assertThatThrownBy(() -> servicio("")).hasMessageContaining("MODELO_A_CUENTA_DEL_FONDO_BOB");
        var alta = servicio(cuentaContable().toString());
        UUID grupo = fixtura.escenario(fixtura.usuario()).grupoId();

        assertThatThrownBy(() -> transaccion.execute(t -> alta.alIniciar(grupo, Moneda.USD, UUID.randomUUID())))
                .hasMessageContaining("USD");
        assertThat(fondosDe(grupo)).isZero();
    }
}
