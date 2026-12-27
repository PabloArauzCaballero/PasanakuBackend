package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.SolicitarVerificacionCorreo;
import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** F1.L4.M12 · un OTP ya consumido cuenta intentos, bloquea y no devuelve el borrador por reintento. */
@SpringBootTest
class CU01CodigoConsumidoTest {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_identidad");
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba-correo");
        registro.add("DOCUMENTO_HUELLA_CLAVE", () -> "");
        // F1.L4.M03: la prueba es un entorno descartable (clave de firma en memoria) y la
        // clave de invitaciones se valida al arrancar.
        registro.add("aportaya.entorno.descartable", () -> "true");
        registro.add("INVITACIONES_CLAVE", () -> "invitaciones-sinteticas-de-prueba-0000000000");
        // Llave SINTETICA de prueba para el secreto TOTP (F1.S3.M2): sin ella el contexto no arranca.
        registro.add("MFA_LLAVES", () -> "1:llave-sintetica-de-prueba-de-32-caracteres-o-mas");
        registro.add("MFA_LLAVE_VIGENTE", () -> "1");
        // REV-13 B7: obligatoria y sin valor por omision. Fecha SINTETICA de prueba (la real la decide Pablo, P-18).
        registro.add("IDENTIDAD_STEP_UP_V1_HASTA", () -> "2026-12-15T00:00:00Z");
        registro.add("ARCHIVOS_URL", () -> "http://archivos-de-prueba:9000");
        registro.add("ARCHIVOS_USUARIO", () -> "prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
    }

    @Autowired
    private SolicitarVerificacionCorreo solicitar;

    @Autowired
    private ConfirmarVerificacionCorreo confirmar;

    /** La del dueno: fixturas y lecturas de control. El codigo bajo prueba entra con el rol del servicio (ADR-093). */
    private final DSLContext dsl = org.jooq.impl.DSL.using(
            bo.aportaya.plataforma.pruebas.ComoElServicio.dueno(), org.jooq.SQLDialect.POSTGRES);

    @MockitoBean
    private CorreoDeVerificacion correo;

    // H4.S3.M4: el documento y el borrador son de kyc, otro servicio. Aca lo reemplaza el DOBLE declarado (regla 65):
    // esta prueba recorre la parte de identidad del alta, no la integracion con kyc (eso es H4.S3.M6).
    @org.springframework.test.context.bean.override.convention.TestBean
    private bo.aportaya.identidad.dominio.puertos.ExpedienteEnKyc kyc;

    static bo.aportaya.identidad.dominio.puertos.ExpedienteEnKyc kyc() {
        return new KycEnMemoria();
    }

    // El doble de arriba reemplaza el bean unico de correo: el de la invitacion del operador se dobla aparte.
    @MockitoBean
    private bo.aportaya.identidad.dominio.puertos.CorreoDeCuenta correoDeCuenta;

    private final AtomicReference<String> codigoEntregado = new AtomicReference<>();

    @BeforeEach
    void capturarCodigo() {
        dsl.execute(
                """
                INSERT INTO identidad.politica_token
                    (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion,
                     max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia,
                     canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde)
                VALUES ('VERIFICACION_CORREO', 600, 6, 5, 2, 60, 5, 'CORREO', false, true,
                        '2026-10-07T00:00:00-04:00'::timestamptz)
                ON CONFLICT (proposito, vigente_desde) DO NOTHING
                """);
        codigoEntregado.set(null);
        doAnswer(invocacion -> {
                    codigoEntregado.set(invocacion.getArgument(1, String.class));
                    return null;
                })
                .when(correo)
                .enviarCodigo(any(), any(), any());
    }

    @Test
    @DisplayName(
            "reintento · F1.L4.M12 · Dado un OTP ya consumido · Cuando se reenvía el código correcto · Entonces responde confirmado sin borrador (sin PII) y no suma intentos")
    void reintentoLegitimoNoDevuelveElBorrador() {
        String destino = "consumido-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        var emitida = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto());
        String codigo = codigoEntregado.get();
        confirmar.ejecutar(emitida.verificacionId(), destino, codigo, "127.0.0.1", "prueba-integracion", contexto());
        assertThat(estado(emitida.verificacionId())).isEqualTo("CONSUMIDO");

        var otraVez = confirmar.ejecutar(
                emitida.verificacionId(), destino, codigo, "127.0.0.1", "prueba-integracion", contexto());

        assertThat(otraVez.verificada()).isTrue();
        assertThat(otraVez.onboardingIncompleto()).isFalse();
        assertThat(otraVez.borrador()).isNull();
        assertThat(intentosFallidos(emitida.verificacionId())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza · F1.L4.M12 · Dado un OTP ya consumido y un tope de 5 intentos · Cuando se prueban 5 códigos incorrectos y después 1 más · Entonces cada incorrecto suma un intento, el sexto queda bloqueado y ni el código correcto lo desbloquea")
    void fuerzaBrutaSobreConsumidoBloquea() {
        String destino = "bloqueo-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        var emitida = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto());
        String codigo = codigoEntregado.get();
        confirmar.ejecutar(emitida.verificacionId(), destino, codigo, "127.0.0.1", "prueba-integracion", contexto());
        String incorrecto = codigo.equals("999999") ? "000000" : "999999";

        for (int i = 1; i <= 5; i++) {
            assertThatThrownBy(() -> confirmar.ejecutar(
                            emitida.verificacionId(),
                            destino,
                            incorrecto,
                            "127.0.0.1",
                            "prueba-integracion",
                            contexto()))
                    .isInstanceOf(ErrorDeNegocio.class);
            assertThat(intentosFallidos(emitida.verificacionId())).isEqualTo(i);
        }
        assertThatThrownBy(() -> confirmar.ejecutar(
                        emitida.verificacionId(), destino, codigo, "127.0.0.1", "prueba-integracion", contexto()))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(intentosFallidos(emitida.verificacionId())).isEqualTo(5);
        assertThat(((Number) dsl.fetchOne(
                                        "SELECT count(*) FROM identidad.intento_validacion_token WHERE token_id = ? AND resultado = 'BLOQUEADO_POR_INTENTOS'",
                                        emitida.verificacionId())
                                .get(0))
                        .intValue())
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · F1.L4.M12 · Dado un OTP consumido · Cuando se prueba un código con otro correo · Entonces se rechaza sin tocar el contador de intentos del correo dueño")
    void otroCorreoNoSumaIntentosDelDueno() {
        String destino = "dueno-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        var emitida = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto());
        confirmar.ejecutar(
                emitida.verificacionId(),
                destino,
                codigoEntregado.get(),
                "127.0.0.1",
                "prueba-integracion",
                contexto());

        assertThatThrownBy(() -> confirmar.ejecutar(
                        emitida.verificacionId(),
                        "otro-" + destino,
                        "123456",
                        "127.0.0.1",
                        "prueba-integracion",
                        contexto()))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(intentosFallidos(emitida.verificacionId())).isZero();
    }

    private ContextoSesion contexto() {
        return ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
    }

    private int intentosFallidos(UUID id) {
        return ((Number) dsl.fetchOne("SELECT intentos_fallidos FROM identidad.token_verificacion WHERE id = ?", id)
                        .get(0))
                .intValue();
    }

    private String estado(UUID id) {
        return String.valueOf(dsl.fetchOne("SELECT estado FROM identidad.token_verificacion WHERE id = ?", id)
                .get(0));
    }
}
