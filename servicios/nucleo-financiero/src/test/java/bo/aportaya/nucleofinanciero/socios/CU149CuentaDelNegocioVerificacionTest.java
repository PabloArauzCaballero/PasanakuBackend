package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S6.M1 y M2 (CU-149) · step-up y verificacion contra PostgreSQL real: la cuenta del negocio del socio sobre {@code instrumento_fondeo}.
 * publicidad es DOBLE en sus dos contratos (consultarRepresentacion y la razon social + NIT), en tres niveles (regla 65).
 * Numeros de cuenta y NIT SINTETICOS.
 */
class CU149CuentaDelNegocioVerificacionTest extends BaseDeCuentaDelNegocio {

    // ---------------------------------------------------------------- step-up del usuario del socio (H7 de R0 #620)

    @Test
    @DisplayName("Dado el ADMIN del socio con la cuenta del negocio ya verificada · Cuando la cambia sin evidencia de"
            + " step-up · Entonces recibe 422 AP-CU11-02 y la cuenta registrada sigue siendo la anterior")
    void cambiarSinStepUp() {
        var anterior = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        verificar(true, UUID.randomUUID().toString(), otroOperador);

        assertThatThrownBy(() -> registrarDesdeElPortal(
                        numeroSintetico(), UUID.randomUUID().toString(), null))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-02"));
        assertThatThrownBy(() -> registrarDesdeElPortal(
                        numeroSintetico(), UUID.randomUUID().toString(), "  "))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-02"));

        var vigente = cuentaCU.consultar(socio, QuienOpera.OPERADOR, operador);
        assertThat(vigente.id()).isEqualTo(anterior.id());
        assertThat(vigente.estadoVerificacion()).isEqualTo("VERIFICADO");
        assertThat(filasDelSocio()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza el step-up invalido o ya usado al cambiar la cuenta desde el portal: 422 AP-CU11-07 sin"
            + " escribir")
    void stepUpInvalidoOUsado() {
        var anterior = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        String usada = stepUp();
        registrarDesdeElPortal(numeroSintetico(), UUID.randomUUID().toString(), usada);
        int filas = filasDelSocio();

        assertThatThrownBy(() -> registrarDesdeElPortal(
                        numeroSintetico(), UUID.randomUUID().toString(), usada))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-07"));
        assertThatThrownBy(() -> registrarDesdeElPortal(
                        numeroSintetico(), UUID.randomUUID().toString(), "evidencia-sintetica-de-otro-usuario-0001"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-07"));
        assertThat(filasDelSocio()).isEqualTo(filas);
        assertThat(anterior.id()).isNotNull();
    }

    @Test
    @DisplayName("reintento del portal con la misma clave: devuelve la misma cuenta aunque el step-up ya se consumio")
    void reintentoDelPortal() {
        String clave = UUID.randomUUID().toString();
        String numero = numeroSintetico();
        String evidencia = stepUp();

        var primera = registrarDesdeElPortal(numero, clave, evidencia);
        var segunda = registrarDesdeElPortal(numero, clave, evidencia);

        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThat(filasDelSocio()).isEqualTo(1);
    }

    // ---------------------------------------------------------------- M2: verificar

    @Test
    @DisplayName(
            "rechaza M2 · cuatro ojos: quien registro no verifica (403 AP-CU149-04); otro operador VERIFICA sin acortar")
    void verificarCuatroOjos() {
        var registrada = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);

        assertThatThrownBy(() -> verificar(true, UUID.randomUUID().toString(), operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-04"));

        var verificada = verificar(true, UUID.randomUUID().toString(), otroOperador);
        assertThat(verificada.estadoVerificacion()).isEqualTo("VERIFICADO");
        assertThat(verificada.verificadoEn()).isPresent();
        assertThat(verificada.bloqueadoHasta()).isEqualTo(registrada.bloqueadoHasta());
    }

    @Test
    @DisplayName(
            "reintento M2 · misma clave devuelve lo mismo; decidir otra vez una cuenta ya decidida → 409 AP-CU149-03")
    void verificarIdempotente() {
        registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        String clave = UUID.randomUUID().toString();
        var primera = verificar(false, clave, otroOperador);
        var segunda = verificar(false, clave, otroOperador);

        assertThat(primera.estadoVerificacion()).isEqualTo("RECHAZADO");
        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThatThrownBy(() -> verificar(true, UUID.randomUUID().toString(), otroOperador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-03"));
    }

    @Test
    @DisplayName("rechaza M2 · sin cuenta registrada → 404; sin rastro de quien registro → 403 (falla cerrado)")
    void verificarSinCuentaOSinRastro() {
        assertThatThrownBy(() -> verificar(true, UUID.randomUUID().toString(), otroOperador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU148-03"));

        var c = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        dslFixtura.execute(
                "DELETE FROM nucleo_financiero.respuesta_idempotente WHERE cuerpo_respuesta ->> 'instrumentoId' = ?",
                c.id().toString());
        assertThatThrownBy(() -> verificar(true, UUID.randomUUID().toString(), otroOperador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-04"));
    }
}
