package bo.aportaya.identidad;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario;
import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.SolicitarVerificacionCorreo;
import bo.aportaya.identidad.dominio.CanalDeVerificacion;
import bo.aportaya.identidad.dominio.DocumentoDeIdentidad;
import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * El armado Spring + PostgreSQL real del recorrido del codigo de correo del alta (CU-01): configuracion, dobles
 * declarados (regla 65) de kyc y del correo, y los ayudantes comunes. Las pruebas que lo usan viven en
 * {@link CU01VerificacionCorreoTest} (el recorrido) y {@link CU01CorreoDeCuentaAjenaTest} (F1.L4.M13).
 */
@SpringBootTest
abstract class BaseDeCorreoDelAlta {

    private static final java.util.Map<String, String> TELEFONOS = new java.util.concurrent.ConcurrentHashMap<>();

    protected static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        // El codigo bajo prueba entra con el rol real del servicio (ADR-093); las fixturas usan `dsl`, la del dueno.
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
        // Todas las pruebas piden desde la misma red: el tope se prueba en CupoDeCorreosRepositorioTest.
        registro.add("IDENTIDAD_CORREO_ALTA", () -> "100000");
        registro.add("IDENTIDAD_CORREO_ALTA_POR_RED", () -> "100000");
        registro.add("ARCHIVOS_URL", () -> "http://archivos-de-prueba:9000");
        registro.add("ARCHIVOS_USUARIO", () -> "prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
    }

    @Autowired
    protected SolicitarVerificacionCorreo solicitar;

    @Autowired
    protected ConfirmarVerificacionCorreo confirmar;

    @Autowired
    protected CU01RegistrarUsuario registrar;

    @Autowired
    protected bo.aportaya.identidad.aplicacion.ComprobarVerificacionDeCorreo comprobar;

    protected final DSLContext dsl = org.jooq.impl.DSL.using(
            bo.aportaya.plataforma.pruebas.ComoElServicio.dueno(), org.jooq.SQLDialect.POSTGRES);

    @MockitoBean
    protected CorreoDeVerificacion correo;

    // H4.S3.M4: el documento y el borrador son de kyc, otro servicio. Aca lo reemplaza el DOBLE declarado (regla 65):
    // esta prueba recorre la parte de identidad del alta, no la integracion con kyc (eso es H4.S3.M6).
    @org.springframework.test.context.bean.override.convention.TestBean
    protected bo.aportaya.identidad.dominio.puertos.ExpedienteEnKyc kyc;

    static bo.aportaya.identidad.dominio.puertos.ExpedienteEnKyc kyc() {
        return new KycEnMemoria();
    }

    // El doble de arriba reemplaza el bean unico de correo: el de la invitacion del operador se dobla aparte.
    @MockitoBean
    protected bo.aportaya.identidad.dominio.puertos.CorreoDeCuenta correoDeCuenta;

    protected final AtomicReference<String> codigoEntregado = new AtomicReference<>();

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

    protected void envejecerEmisionesDe(UUID usuarioId) {
        dsl.execute(
                "UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '2 days' WHERE usuario_id = ?",
                usuarioId);
    }

    protected long avisosDe(UUID usuarioId) {
        return ((Number) dsl.fetchOne(
                                "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = 'identidad.aviso_de_acceso_solicitado'",
                                usuarioId)
                        .get(0))
                .longValue();
    }

    protected CU01RegistrarUsuario.EntradaRegistro entrada(String correo, UUID verificacion, String sufijo) {
        // El mismo sufijo es la misma persona (los reintentos la repiten); otro sufijo, otro telefono y otro documento.
        String telefono = TELEFONOS.computeIfAbsent(sufijo, s -> TelefonosDePrueba.unico());
        String documento = "123" + telefono.substring(TelefonosDePrueba.PREFIJO.length());
        return new CU01RegistrarUsuario.EntradaRegistro(
                telefono,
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

    protected ContextoSesion contexto() {
        return ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
    }

    protected int intentosFallidos(UUID id) {
        return ((Number) dsl.fetchOne("SELECT intentos_fallidos FROM identidad.token_verificacion WHERE id = ?", id)
                        .get(0))
                .intValue();
    }

    protected String estado(UUID id) {
        return String.valueOf(dsl.fetchOne("SELECT estado FROM identidad.token_verificacion WHERE id = ?", id)
                .get(0));
    }

    protected UUID usuarioDelToken(UUID id) {
        return (UUID) dsl.fetchOne("SELECT usuario_id FROM identidad.token_verificacion WHERE id = ?", id)
                .get(0);
    }

    protected long usuariosConCorreo(String correo) {
        return ((Number) dsl.fetchOne("SELECT count(*) FROM identidad.usuario WHERE correo = ?", correo)
                        .get(0))
                .longValue();
    }
}
