package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-18 · la cuenta que se ve y se confirma es la que queda. Con el rol real {@code svc_entregas}. El segundo factor va apagado aca: lo
 * que se comprueba no depende de el (ver {@link CU18CuentaConfirmadaTest}).
 */
class CU18MismoNumeroOtrosDatosTest extends BaseDeEntregas {

    private final CuentaDestinoConfirmada confirmadas = new CuentaDestinoConfirmada(
            new Datos(dsl),
            transaccion.getTransactionManager(),
            new CuentaDestinoRepositorio(),
            cuentaCU,
            null,
            PIMIENTA,
            VERSION_LLAVE,
            false,
            new SimpleMeterRegistry());
    private final UUID persona = fixtura.usuario();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static ContextoSesion de(UUID quien) {
        return ContextoSesion.de(
                quien, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static EntradaRegistro cuenta(String numero, String banco) {
        return new EntradaRegistro("AHORRO", banco, numero, "Luis Choque", "5123456", "Luis Choque", "5123456", "BOB");
    }

    private UUID principal() {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = ? AND es_principal",
                        persona)
                .get(0, UUID.class);
    }

    private int cuentas() {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*)::int FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = ?", persona)
                .get(0, Integer.class);
    }

    private static void rechaza(String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable acto) {
        assertThatThrownBy(acto).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    @Test
    @DisplayName(
            "rechaza · el mismo número con otro banco, tipo o moneda no es la misma cuenta: AP-CU18-19 al preparar y al registrar, aunque ya sea la principal, y no cambia nada")
    void mismoNumeroConOtrosDatos() {
        UUID id = confirmadas
                .registrar(cuenta("4077788899", "Banco"), Optional.empty(), de(persona))
                .cuentaId();
        assertThat(principal()).isEqualTo(id);
        var bien = cuenta("4077788899", "Banco");
        for (var otra : List.of(
                cuenta("4077788899", "Otro banco"),
                new EntradaRegistro(
                        "AHORRO", "Banco", "4077788899", "Luis Choque", "5123456", "Luis Choque", "5123456", "USD"),
                new EntradaRegistro(
                        "CORRIENTE",
                        "Banco",
                        "4077788899",
                        "Luis Choque",
                        "5123456",
                        "Luis Choque",
                        "5123456",
                        "BOB"))) {
            rechaza("AP-CU18-19", () -> confirmadas.prepararRegistro(otra, de(persona)));
            rechaza("AP-CU18-19", () -> confirmadas.registrar(otra, Optional.empty(), de(persona)));
            // Tambien quien entra directo al caso de uso, con el turno tomado.
            rechaza("AP-CU18-19", () -> transaccion.execute(t -> cuentaCU.registrar(otra, de(persona))));
        }
        assertThat(cuentas()).isEqualTo(1);
        assertThat(principal()).isEqualTo(id);
        assertThat(confirmadas.registrar(bien, Optional.empty(), de(persona)).entidad())
                .isEqualTo("Banco");
    }

    @Test
    @DisplayName(
            "reintento · el banco escrito con otras mayúsculas, tildes o espacios es el mismo, y se muestra el registrado")
    void mismoBancoEscritoDistinto() {
        var datos = cuenta("4077788899", "Banco Unión");
        confirmadas.registrar(datos, Optional.empty(), de(persona));
        var otraVez = cuenta("4077788899", " banco  UNION ");
        assertThat(confirmadas.prepararRegistro(otraVez, de(persona)).entidad()).isEqualTo("Banco Unión");
        assertThat(confirmadas.registrar(otraVez, Optional.empty(), de(persona)).entidad())
                .isEqualTo("Banco Unión");
        assertThat(cuentas()).isEqualTo(1);
    }
}
