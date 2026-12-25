package bo.aportaya.identidad.socios;

import bo.aportaya.identidad.Avisos;
import bo.aportaya.identidad.PiezasDeOperador;
import bo.aportaya.identidad.aplicacion.BitacoraDeCuenta;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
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
import bo.aportaya.identidad.socios.aplicacion.AceptacionDeSocio;
import bo.aportaya.identidad.socios.aplicacion.InvitacionesDeSocio;
import bo.aportaya.identidad.socios.aplicacion.PersonasDeSocio;
import bo.aportaya.identidad.socios.infraestructura.BitacoraDeSocio;
import bo.aportaya.identidad.socios.infraestructura.PersonasDeSocioRepositorio;
import bo.aportaya.identidad.socios.infraestructura.TokensDeInvitacionDeSocio;
import bo.aportaya.identidad.socios.infraestructura.UrlDelPortalDeSocios;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalDate;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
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
abstract class BaseDeInvitacionDeSocio extends LecturasDeSocio {

    static final String PORTAL = "https://portal-socios.ejemplo.invalid";
    private static final String LLAVE = "llave-sintetica-de-integracion-32-caracteres";
    private static final String SECRETO = "s".repeat(40);

    private static DSLContext delServicio;
    protected static TransactionTemplate transaccion;
    protected static Argon2Hasheador hasheador;

    protected CorreoEnMemoria correo;
    protected InvitacionesDeSocio socios;
    protected PersonasDeSocio personas;
    protected InvitacionesDeCuenta aceptacion;
    protected UUID servicio;

    @BeforeAll
    static void armar() {
        // El codigo bajo prueba entra con el rol real del servicio; la fixtura y las lecturas, como duena de la base.
        DataSource fuente = ComoElServicio.conRol("svc_identidad");
        delServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dsl = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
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
        Datos datos = new Datos(delServicio);
        var secreto = new SecretoDeInvitacion(SECRETO);
        var tokens = new TokensDeCuentaRepositorio(secreto);
        var tokensDeSocio = new TokensDeInvitacionDeSocio(secreto);
        var factores = new FactorTotpRepositorio();
        var llaves = new LlavesDeFactor("1:" + LLAVE, "1");
        var verificador =
                new VerificadorTotp(datos, factores, llaves, Reloj.delSistema(), transaccion.getTransactionManager());
        var bitacora = new BitacoraDeCuenta(Avisos.deIdentidad());
        correo = new CorreoEnMemoria();
        var emisor = PiezasDeOperador.emisor(tokens, correo, datos, transaccion.getTransactionManager());
        personas = new PersonasDeSocio(datos, new PersonasDeSocioRepositorio(), Reloj.delSistema());
        socios = new InvitacionesDeSocio(
                datos,
                tokensDeSocio,
                new AccesosRepositorio(),
                emisor,
                new UrlDelPortalDeSocios(new StandardEnvironment(), PORTAL),
                personas,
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
                new AceptacionDeSocio(tokensDeSocio, new BitacoraDeSocio()),
                PiezasDeOperador.respaldos());
        servicio = usuario(null);
    }

    // ---- fixtura sintetica

    /** Un participante con correo (o sin correo si {@code correo} es null) y su credencial de CU-01. */
    protected static UUID usuario(String correoDeLaPersona) {
        UUID id = UUID.randomUUID();
        String telefono = bo.aportaya.identidad.TelefonosDePrueba.unico();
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

    // ---- acciones

    protected ContextoSesion comoServicio() {
        return ContextoSesion.de(
                servicio, "SERVICIO_PUBLICIDAD", new Traza(UUID.randomUUID().toString()));
    }

    protected InvitacionesDeSocio.Invitado invitar(UUID clave, String correoDeLaPersona) {
        return invitar(clave, correoDeLaPersona, null, null);
    }

    protected InvitacionesDeSocio.Invitado invitar(
            UUID clave, String correoDeLaPersona, String telefono, LocalDate nacimiento) {
        return transaccion.execute(e -> socios.invitar(
                clave,
                new InvitacionesDeSocio.Entrada(
                        correoDeLaPersona, "Ana Prueba", UUID.randomUUID(), telefono, nacimiento),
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
}
