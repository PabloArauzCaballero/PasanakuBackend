package bo.aportaya.identidad.socios;

import bo.aportaya.identidad.aplicacion.BitacoraDeCuenta;
import bo.aportaya.identidad.aplicacion.EmisorDeInvitaciones;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.puertos.CorreoDeCuenta;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.Argon2Hasheador;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.identidad.infraestructura.LlavesDeFactor;
import bo.aportaya.identidad.infraestructura.RecuperacionesRepositorio;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.identidad.infraestructura.VerificadorTotp;
import bo.aportaya.identidad.socios.aplicacion.InvitacionesDeSocio;
import bo.aportaya.identidad.socios.infraestructura.BitacoraDeSocio;
import bo.aportaya.identidad.socios.infraestructura.TokensDeInvitacionDeSocio;
import bo.aportaya.identidad.socios.infraestructura.UrlDelPortalDeSocios;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * MKT Ola 2 · CU-145 (lado identidad): el armado de las pruebas de la invitacion del socio contra PostgreSQL real, con
 * las piezas construidas a mano (mismo patron que {@code BaseDeCuentaDeOperador}). El correo es un doble en memoria:
 * guarda el enlace que se habria mandado, nunca sale a ningun lado. Datos sinteticos (dominio {@code ejemplo.invalid}).
 *
 * <p>{@code sql/aplicar.sql} no siembra catalogos: el rol {@code ANUNCIANTE} y la politica {@code INVITACION_SOCIO}
 * se insertan aca con los mismos valores que {@code infra/seeders/minimos} (72 h, un uso, solo CORREO).
 */
abstract class BaseDeInvitacionDeSocio {

    static final String PORTAL = "https://portal-socios.ejemplo.invalid";
    private static final String LLAVE = "llave-sintetica-de-integracion-32-caracteres";
    private static final String SECRETO = "s".repeat(40);

    /** El doble del correo: guarda lo que se habria enviado (seguro entre hilos para la prueba concurrente). */
    static final class CorreoEnMemoria implements CorreoDeCuenta {
        final List<String> enlaces = Collections.synchronizedList(new ArrayList<>());
        final List<String> destinos = Collections.synchronizedList(new ArrayList<>());
        /** R0-H4 · por que canal salio cada correo: «SOCIO» (portal de socios) u «OPERADOR:<alcance>» (backoffice). */
        final List<String> canales = Collections.synchronizedList(new ArrayList<>());

        @Override
        public void enviarInvitacion(String destino, String enlace, AlcanceDeCuenta alcance, Duration vigencia) {
            destinos.add(destino);
            enlaces.add(enlace);
            canales.add("OPERADOR:" + alcance);
        }

        @Override
        public void enviarInvitacionDeSocio(String destino, String enlace, Duration vigencia) {
            destinos.add(destino);
            enlaces.add(enlace);
            canales.add("SOCIO");
        }

        String ultimoToken() {
            String enlace = enlaces.get(enlaces.size() - 1);
            return enlace.substring(enlace.indexOf("#token=") + "#token=".length());
        }
    }

    protected static DSLContext dsl;
    protected static TransactionTemplate transaccion;
    protected static Argon2Hasheador hasheador;

    protected CorreoEnMemoria correo;
    protected InvitacionesDeSocio socios;
    protected InvitacionesDeCuenta aceptacion;
    protected UUID servicio;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        hasheador = new Argon2Hasheador("pimienta-de-prueba");
        dsl.execute(
                """
                INSERT INTO identidad.rol (id, codigo, nombre, ambito, es_sistema)
                VALUES (gen_random_uuid(), 'ANUNCIANTE', 'Anunciante', 'GLOBAL', true)
                ON CONFLICT DO NOTHING
                """);
        dsl.execute(
                """
                INSERT INTO identidad.politica_token
                    (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion,
                     max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia,
                     canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde)
                VALUES ('INVITACION_SOCIO', 259200, 32, 5, 0, 300, 5, 'CORREO', false, true,
                        '2026-01-01T00:00:00-04:00'::timestamptz)
                ON CONFLICT (proposito, vigente_desde) DO NOTHING
                """);
    }

    @BeforeEach
    void armarPiezas() {
        Datos datos = new Datos(dsl);
        var secreto = new SecretoDeInvitacion(SECRETO);
        var tokens = new TokensDeCuentaRepositorio(secreto);
        var tokensDeSocio = new TokensDeInvitacionDeSocio(secreto);
        var factores = new FactorTotpRepositorio();
        var llaves = new LlavesDeFactor("1:" + LLAVE, "1");
        var verificador =
                new VerificadorTotp(datos, factores, llaves, Reloj.delSistema(), transaccion.getTransactionManager());
        var bitacora = new BitacoraDeCuenta(new Outbox("identidad"));
        correo = new CorreoEnMemoria();
        var emisor = new EmisorDeInvitaciones(
                tokens, correo, bitacora, Reloj.delSistema(), "https://backoffice.ejemplo.invalid");
        socios = new InvitacionesDeSocio(
                datos,
                tokensDeSocio,
                new AccesosRepositorio(),
                emisor,
                new UrlDelPortalDeSocios(new StandardEnvironment(), PORTAL),
                Reloj.delSistema());
        aceptacion = new InvitacionesDeCuenta(
                datos,
                tokens,
                new UsuarioRepositorio(),
                new CredencialRepositorio(),
                new RecuperacionesRepositorio(),
                factores,
                llaves,
                verificador,
                hasheador,
                bitacora,
                Reloj.delSistema(),
                10,
                5,
                tokensDeSocio,
                new BitacoraDeSocio());
        servicio = usuario(null);
    }

    // ---- fixtura sintetica

    /** Un participante con correo (o sin correo si {@code correo} es null) y su credencial de CU-01. */
    protected static UUID usuario(String correoDeLaPersona) {
        UUID id = UUID.randomUUID();
        String telefono = "+5917" + ThreadLocalRandom.current().nextInt(1_000_000, 10_000_000);
        dsl.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, correo,
                     estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Ana', 'Prueba', ?, DATE '1990-01-01', ?, 'ACTIVO', 'BASICO',
                        'es', 'America/La_Paz', now())
                """,
                id,
                "AY-" + id.toString().substring(0, 8),
                telefono,
                correoDeLaPersona);
        // Toda cuenta de participante nace con credencial (CU-01, RegistroRepositorio): la fixtura tambien.
        dsl.execute(
                """
                INSERT INTO identidad.credencial_acceso
                    (id, usuario_id, hash_contrasena, algoritmo, parametros_kdf, requiere_cambio, cambiada_en)
                VALUES (gen_random_uuid(), ?, ?, 'ARGON2ID', '{}'::jsonb, false, now())
                """,
                id,
                hasheador.hashear(UUID.randomUUID().toString().toCharArray()));
        return id;
    }

    protected static String correoNuevo() {
        return "socio-" + UUID.randomUUID().toString().substring(0, 12) + "@ejemplo.invalid";
    }

    protected static void personalInterno(UUID usuario) {
        dsl.execute(
                """
                INSERT INTO identidad.usuario_interno (id, usuario_id, departamento, cargo, debe_cambiar_contrasena)
                VALUES (gen_random_uuid(), ?, 'Sistemas', 'Analista', true)
                """,
                usuario);
    }

    protected static void totpConfirmado(UUID usuario) {
        dsl.execute(
                """
                INSERT INTO identidad.factor_mfa
                    (id, usuario_id, tipo, secreto_cifrado, version_llave, activo, es_principal, confirmado_en)
                VALUES (gen_random_uuid(), ?, 'TOTP', 'cifrado', 1, true, true, now())
                """,
                usuario);
    }

    protected static UUID sesionAbierta(UUID usuario) {
        UUID dispositivo = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO identidad.dispositivo
                    (id, usuario_id, huella, plataforma, modelo, version_app, es_confiable, ultimo_uso_en)
                VALUES (?, ?, ?, 'ANDROID', 'prueba', '1.0', true, now())
                """,
                dispositivo,
                usuario,
                "huella-" + UUID.randomUUID());
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO identidad.sesion
                    (id, usuario_id, dispositivo_id, iniciada_en, ultima_actividad_en, expira_en, ip_origen)
                VALUES (?, ?, ?, now(), now(), now() + interval '12 hours', '127.0.0.1'::inet)
                """,
                id,
                usuario,
                dispositivo);
        return id;
    }

    // ---- acciones

    protected ContextoSesion comoServicio() {
        return ContextoSesion.de(
                servicio, "SERVICIO_PUBLICIDAD", new Traza(UUID.randomUUID().toString()));
    }

    protected InvitacionesDeSocio.Resultado invitar(UUID clave, String correoDeLaPersona) {
        return transaccion.execute(e -> socios.invitar(
                clave,
                new InvitacionesDeSocio.Entrada(correoDeLaPersona, "Ana Prueba", UUID.randomUUID()),
                comoServicio()));
    }

    protected String rechazoDeInvitar(UUID clave, String correoDeLaPersona) {
        try {
            invitar(clave, correoDeLaPersona);
            return "SIN RECHAZO";
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
    }

    protected boolean revocar(UUID usuario) {
        return Boolean.TRUE.equals(transaccion.execute(e -> socios.revocar(usuario, comoServicio())));
    }

    protected InvitacionesDeCuenta.Origen origen() {
        return new InvitacionesDeCuenta.Origen(
                "127.0.0.1", "prueba", new Traza(UUID.randomUUID().toString()));
    }

    protected InvitacionesDeCuenta.Resultado completar(String token, String clave, UUID factorId, String codigo) {
        return transaccion.execute(e ->
                aceptacion.completar(new InvitacionesDeCuenta.Entrada(token, clave, null, factorId, codigo), origen()));
    }

    protected String rechazoDeConsultar(String token) {
        try {
            transaccion.execute(e -> aceptacion.verificarVigencia(token, origen()));
            return "SIN RECHAZO";
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
    }

    protected String rechazoDeIniciarFactor(String token) {
        try {
            transaccion.execute(e -> aceptacion.iniciarFactor(token, origen()));
            return "SIN RECHAZO";
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
    }

    // ---- lecturas

    protected static List<String> rolesVivos(UUID usuario) {
        return dsl.fetch(
                        """
                        SELECT r.codigo FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id
                        WHERE a.usuario_id = ? AND a.revocada_en IS NULL ORDER BY r.codigo
                        """,
                        usuario)
                .getValues(0, String.class);
    }

    protected static List<String> estadosDeTokensDeSocio(UUID usuario) {
        return dsl.fetch(
                        """
                        SELECT estado FROM identidad.token_verificacion
                        WHERE usuario_id = ? AND proposito = 'INVITACION_SOCIO' ORDER BY emitido_en
                        """,
                        usuario)
                .getValues(0, String.class);
    }

    protected static int sesionesVivas(UUID usuario) {
        return dsl.fetchCount(
                DSL.table("identidad.sesion"),
                DSL.field("usuario_id").eq(usuario).and(DSL.field("revocada_en").isNull()));
    }
}
