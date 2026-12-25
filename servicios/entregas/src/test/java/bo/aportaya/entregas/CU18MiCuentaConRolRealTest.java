package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-18 · «mi cuenta de cobro», que es la que nucleo-financiero consulta en cada retiro, con el rol REAL del servicio. Las
 * demas pruebas corren como duenio de la base, que no pasa por las politicas de fila.
 */
class CU18MiCuentaConRolRealTest extends BaseDeEntregas {

    private final ConsultarMiCuentaDeCobro consulta =
            new ConsultarMiCuentaDeCobro(new Datos(dsl), new LecturaDelBeneficiarioRepositorio(), Reloj.delSistema());

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            assertThat(dsl.fetchValue("SELECT current_user::text")).isEqualTo("svc_entregas");
            return acto.get();
        });
    }

    private static ContextoSesion de(UUID persona) {
        return ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName(
            "rls · con svc_entregas cada persona ve su cuenta de cobro, enmascarada y con moneda, y nunca la de otra")
    void soloLaPropia() {
        UUID duenia = fixtura.usuario();
        UUID otra = fixtura.usuario();
        var registrada = comoServicio(() -> cuentaCU.registrar(
                new EntradaRegistro(
                        "AHORRO", "Banco", "4077788899", "Luis Choque", "5123456", "Luis Choque", "5123456", "BOB"),
                de(duenia)));
        fixtura.verificadaPorElVerificador(registrada.cuentaId());

        var propia = comoServicio(() -> consulta.ver("127.0.0.1", de(duenia)));

        assertThat(propia).hasValueSatisfying(c -> {
            assertThat(c.id()).isEqualTo(registrada.cuentaId());
            assertThat(c.numeroEnmascarado()).isEqualTo("******8899");
            assertThat(c.moneda()).isEqualTo("BOB");
            assertThat(c.estado()).isEqualTo("VERIFICADA");
        });
        assertThat(comoServicio(() -> consulta.ver("127.0.0.1", de(otra)))).isEmpty();
    }
}
