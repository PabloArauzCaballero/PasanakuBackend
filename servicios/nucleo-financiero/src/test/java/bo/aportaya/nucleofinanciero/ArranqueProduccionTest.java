package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.infraestructura.SegundoFactorStepUp;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * H2.S1/H2.S3 · con perfil {@code production}, el proceso arranca CON
 * {@link SegundoFactorStepUp} — nunca con un bypass.
 *
 * <p>{@code SegundoFactorLocal} vive detras de {@code @Profile({"local","test"})}
 * (H2.S1.M2) y {@code SegundoFactorStepUp} detras de {@code @Profile("!local & !test")}
 * (H2.S2): en {@code production} el UNICO {@code SegundoFactor} candidato es el real.
 * Antes de que {@code SegundoFactorStepUp} existiera, este mismo archivo probaba lo
 * contrario —que el arranque FALLABA por falta de bean— y ese rojo intencional quedo
 * documentado en el historial de este carril: era la prueba de que la guardia hacia
 * lo que tenia que hacer antes de que el reemplazo apareciera.
 *
 * <p>F1.L1.M04: ya no hace falta un doble de {@link ProveedorDeRetiro} para arrancar. Con perfil
 * productivo el bean es {@code ProveedorDeRetiroNoConfigurado}, que falla cerrado al instruir.
 */
class ArranqueProduccionTest {

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("CUENTA_PUENTE_CUSTODIA", () -> "00000000-0000-0000-0000-0000000000c0");
        // SINTETICO (decision C, 2026-12-10): el saldo maximo real lo da Pablo y todavia no lo dio (regla 97.5.4).
        registro.add("SALDO_MAXIMO_BILLETERA_BOB", () -> "1000000.00");
        registro.add("SALDO_MAXIMO_BILLETERA_USD", () -> "150000.00");
        // Produccion no arranca con el libro apagado ni con el mapeo de cuentas sin confirmar
        // (GuardiaDeCuentasLogicas).
        registro.add("CONSUMO_DE_ASIENTOS_HABILITADO", () -> "true");
        registro.add("CONSUMO_DE_SOCIOS_HABILITADO", () -> "true");
        registro.add("CUENTAS_LOGICAS_APTO_PRODUCCION", () -> "true");
        registro.add("QR_INTERNO_CLAVE", () -> "clave-de-prueba-de-los-qr-internos-0001");
        registro.add("APORTAYA_CORS_ORIGENES", () -> "https://app.aportaya.bo");
        // SINTETICA: en production ningun servicio arranca sin su cuenta (CredencialDeServicioConfigurada).
        registro.add("NUCLEO_FINANCIERO_SERVICIO_TELEFONO", () -> "+59170000000");
        registro.add("NUCLEO_FINANCIERO_SERVICIO_CLAVE", () -> "clave-sintetica-de-prueba");
        registro.add("NUCLEO_FINANCIERO_SERVICIO_TOTP_SEMILLA", () -> "JBSWY3DPEHPK3PXP");
    }

    /** Caso 1 · production, sin nada mas: arranca, y el bean es el real. */
    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @ActiveProfiles("production")
    class ConAdaptadorReal {

        // F1.L1.M04: sin @MockitoBean del puerto. Arranca con el adaptador que falla cerrado.
        @Autowired
        private ProveedorDeRetiro proveedorDeRetiro;

        @Autowired
        private SegundoFactor segundoFactor;

        @Test
        void arrancaConSegundoFactorStepUp() {
            assertThat(segundoFactor).isInstanceOf(SegundoFactorStepUp.class);
            assertThat(proveedorDeRetiro)
                    .isInstanceOf(bo.aportaya.nucleofinanciero.infraestructura.ProveedorDeRetiroNoConfigurado.class);
        }
    }

    /**
     * Caso 2 · production con {@code aportaya.mfa.doble-local=true} forzado a mano: NO
     * tiene efecto. No hay bean que lea esa propiedad fuera de local/test —
     * {@code SegundoFactorLocal} ni siquiera existe en el contexto— asi que el
     * adaptador activo sigue siendo el real, nunca un bypass.
     */
    @Nested
    @SpringBootTest(
            webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
            properties = "aportaya.mfa.doble-local=true")
    @ActiveProfiles("production")
    class ConDobleLocalForzado {

        @Autowired
        private SegundoFactor segundoFactor;

        @Test
        void dobleLocalNoTieneEfectoEnProduccion() {
            assertThat(segundoFactor).isInstanceOf(SegundoFactorStepUp.class);
        }
    }

    /** Caso 3 · production sin la cuenta de servicio, aunque la variable de emergencia pida no exigirla: no arranca. */
    @Test
    void sinCuentaDeServicioNoArranca() {
        var contenedor = BaseDePrueba.contenedor();
        var arranque = new SpringApplicationBuilder(Aplicacion.class).profiles("production");
        String[] argumentos = {
            "--server.port=0",
            "--EXIGIR_CUENTA_DE_SERVICIO=false",
            "--spring.datasource.url=" + contenedor.getJdbcUrl(),
            "--spring.datasource.username=" + contenedor.getUsername(),
            "--spring.datasource.password=" + contenedor.getPassword(),
            "--spring.kafka.bootstrap-servers=localhost:9092",
            "--aportaya.jwt.jwks-uri=http://identidad:8080/.well-known/jwks.json",
            "--SEGURIDAD_PIMIENTA=pimienta-de-prueba",
            "--CUENTA_PUENTE_CUSTODIA=00000000-0000-0000-0000-0000000000c0",
            "--SALDO_MAXIMO_BILLETERA_BOB=1000000.00", // SINTETICO (decision C): el real lo da Pablo
            "--SALDO_MAXIMO_BILLETERA_USD=150000.00",
            "--QR_INTERNO_CLAVE=clave-de-prueba-de-los-qr-internos-0001",
            "--APORTAYA_CORS_ORIGENES=https://app.aportaya.bo"
        };

        assertThatThrownBy(() -> arranque.run(argumentos))
                .rootCause()
                .hasMessageContaining("NUCLEO_FINANCIERO_SERVICIO_TELEFONO");
    }
}
