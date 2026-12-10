package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario;
import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.SolicitarVerificacionCorreo;
import bo.aportaya.identidad.dominio.CanalDeVerificacion;
import bo.aportaya.identidad.dominio.DocumentoDeIdentidad;
import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.LocalDate;
import java.util.List;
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

/** Prueba el recorrido real: emitir, rechazar, confirmar y crear una sola cuenta. */
@SpringBootTest
class CU01VerificacionCorreoTest {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba-correo");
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

    @Autowired
    private CU01RegistrarUsuario registrar;

    @Autowired
    private DSLContext dsl;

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
            "Dado un correo al que ya se le emitió un código de verificación · Cuando se confirma con un código incorrecto y después con el correcto · Entonces el incorrecto no confirma y suma un intento fallido · Y el correcto consume la verificación y habilita exactamente un alta con ese correo · Y pedir otro código para otro correo con la misma clave de idempotencia se rechaza · Y reutilizar la verificación para dar de alta otro correo se rechaza sin crear usuario")
    void recorridoCompleto() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String destino = "alta-" + sufijo + "@example.com";
        ContextoSesion contexto = contexto();
        UUID idempotencia = UUID.randomUUID();
        var emitida = solicitar.ejecutar(destino, idempotencia, "127.0.0.1", "prueba-integracion", contexto);

        assertThat(codigoEntregado.get()).matches("\\d{6}");
        assertThatThrownBy(() -> solicitar.ejecutar(
                        "otro-" + destino, idempotencia, "127.0.0.1", "prueba-integracion", contexto))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("otro correo");
        String incorrecto = codigoEntregado.get().equals("999999") ? "000000" : "999999";
        assertThatThrownBy(() -> confirmar.ejecutar(
                        emitida.verificacionId(), destino, incorrecto, "127.0.0.1", "prueba-integracion", contexto))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no es correcto");
        assertThat(intentosFallidos(emitida.verificacionId())).isEqualTo(1);
        assertThat(estado(emitida.verificacionId())).isEqualTo("ENVIADO");

        confirmar.ejecutar(
                emitida.verificacionId(), destino, codigoEntregado.get(), "127.0.0.1", "prueba-integracion", contexto);
        assertThat(estado(emitida.verificacionId())).isEqualTo("CONSUMIDO");

        var creada = registrar.ejecutar(entrada(destino, emitida.verificacionId(), sufijo), contexto);
        assertThat(creada.usuarioId()).isNotNull();
        assertThat(usuarioDelToken(emitida.verificacionId())).isEqualTo(creada.usuarioId());

        String otroDestino = "otro-" + sufijo + "@example.com";
        long antes = usuariosConCorreo(otroDestino);
        assertThatThrownBy(() -> registrar.ejecutar(
                        entrada(otroDestino, emitida.verificacionId(), "z" + sufijo.substring(1)), contexto))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("Confirma el codigo correcto");
        assertThat(usuariosConCorreo(otroDestino)).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "F1.L4.M13 · Dado un correo que ya tiene cuenta · Cuando se pide el código para ese correo · Entonces la respuesta es la de un correo libre (mismo estado y forma) · Y no se envía ningún correo a quien escribe · Y el dueño recibe su aviso · Y el código que se preparó no se puede confirmar")
    void correoConCuentaRecibeLaMismaRespuestaYElDuenioElAviso() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String destino = "repetido-" + sufijo + "@example.com";
        ContextoSesion contexto = contexto();
        var emitida = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
        confirmar.ejecutar(
                emitida.verificacionId(), destino, codigoEntregado.get(), "127.0.0.1", "prueba-integracion", contexto);
        var cuenta = registrar.ejecutar(entrada(destino, emitida.verificacionId(), sufijo), contexto);
        codigoEntregado.set(null);
        long avisosAntes = avisosDe(cuenta.usuarioId());
        // El cooldown y el tope por hora valen igual para un correo con cuenta que para uno libre: se vencen moviendo
        // las emisiones anteriores dos dias atras.
        envejecerEmisionesDe(cuenta.usuarioId());

        var repetida = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
        assertThat(codigoEntregado.get()).as("a quien escribe no se le manda el codigo").isNull();
        assertThat(repetida.verificacionId()).isNotNull();
        assertThat(repetida.destinoEnmascarado()).isEqualTo(emitida.destinoEnmascarado());
        assertThat(repetida.expiraEn()).isNotNull();
        assertThat(avisosDe(cuenta.usuarioId())).isEqualTo(avisosAntes + 1);
        // El codigo que se preparo para el aviso no lo conoce nadie: confirmar con cualquier valor falla igual que un
        // codigo equivocado de un correo libre.
        assertThatThrownBy(() -> confirmar.ejecutar(
                        repetida.verificacionId(), destino, "000000", "127.0.0.1", "prueba-integracion", contexto))
                .isInstanceOf(ErrorDeNegocio.class);

        String libre = "libre-" + sufijo + "@example.com";
        var delLibre = solicitar.ejecutar(libre, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
        assertThat(codigoEntregado.get()).matches("\\d{6}");
        assertThat(delLibre.expiraEn()).isNotNull();
        assertThat(delLibre.destinoEnmascarado()).isNotBlank();
    }

    @Test
    @DisplayName(
            "F1.L4.M13 · límite · Dado un dueño al que ya se le avisó el tope del día · Cuando alguien insiste · Entonces no recibe más avisos y la respuesta de quien escribe sigue igual")
    void elAvisoAlDuenioTieneTopePorDia() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String destino = "tope-" + sufijo + "@example.com";
        ContextoSesion contexto = contexto();
        var emitida = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
        confirmar.ejecutar(
                emitida.verificacionId(), destino, codigoEntregado.get(), "127.0.0.1", "prueba-integracion", contexto);
        var cuenta = registrar.ejecutar(entrada(destino, emitida.verificacionId(), sufijo), contexto);
        long antes = avisosDe(cuenta.usuarioId());
        int tope = 3;
        for (int i = 0; i < tope + 4; i++) {
            envejecerEmisionesDe(cuenta.usuarioId());
            dsl.execute(
                    "UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '2 days'"
                            + " WHERE usuario_id IS NULL AND destino_enmascarado = ?",
                    emitida.destinoEnmascarado());
            var r = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
            assertThat(r.verificacionId()).isNotNull();
        }
        assertThat(avisosDe(cuenta.usuarioId()) - antes).isEqualTo(tope);
    }

    private void envejecerEmisionesDe(UUID usuarioId) {
        dsl.execute(
                "UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '2 days' WHERE usuario_id = ?",
                usuarioId);
    }

    private long avisosDe(UUID usuarioId) {
        return ((Number) dsl.fetchOne(
                                "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = 'identidad.aviso_de_acceso_solicitado'",
                                usuarioId)
                        .get(0))
                .longValue();
    }

    private CU01RegistrarUsuario.EntradaRegistro entrada(String correo, UUID verificacion, String sufijo) {
        String digitos = Integer.toUnsignedString(sufijo.hashCode());
        digitos = (digitos + "00000000").substring(0, 8);
        String documento = ("12345" + digitos).substring(0, 10);
        return new CU01RegistrarUsuario.EntradaRegistro(
                "+5917" + digitos.substring(0, 7),
                "Ana",
                "Quispe",
                LocalDate.of(1990, 1, 1),
                correo,
                CanalDeVerificacion.CORREO,
                verificacion,
                DocumentoDeIdentidad.de(
                        DocumentoDeIdentidad.Tipo.CI, documento, "pimienta-de-prueba-correo", "BO", "LP"),
                "cifrado:" + documento,
                // Sin cifras A PROPOSITO (EJEC-13): PoliticaDeClave rechaza una clave que contiene los 4 ultimos
                // caracteres del telefono o del documento, que aca salen de un sufijo aleatorio. Con "…-2026", ~2 de
                // cada
                // 10 000 corridas fallaban por DERIVADA_DE_DATOS_PERSONALES (causa en
                // docs/trabajo/2026-12-02-ejec13-stepup-v2/evidencia/h4-causa-cu01.txt).
                "clave-fuerte-sin-cifras".toCharArray(),
                List.of(UUID.randomUUID()),
                true,
                "127.0.0.1",
                "prueba-integracion");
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

    private UUID usuarioDelToken(UUID id) {
        return (UUID) dsl.fetchOne("SELECT usuario_id FROM identidad.token_verificacion WHERE id = ?", id)
                .get(0);
    }

    private long usuariosConCorreo(String correo) {
        return ((Number) dsl.fetchOne("SELECT count(*) FROM identidad.usuario WHERE correo = ?", correo)
                        .get(0))
                .longValue();
    }
}
