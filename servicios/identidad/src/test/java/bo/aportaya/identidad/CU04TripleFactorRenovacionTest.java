package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.SinContextoDeSesion;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Triple factor on the refresh path, against real PostgreSQL: a session opened before the holder became SUPER_ADMIN
 * never proved the three factors and cannot keep renewing SUPER_ADMIN tokens. Correct, boundary and invalid levels.
 */
class CU04TripleFactorRenovacionTest extends BaseDeCU04 {

    private static final SecretoDeInvitacion PEPPER = new SecretoDeInvitacion("p".repeat(40));
    private static final String SEARCH_PATH_DEL_SERVICIO = "SET LOCAL search_path TO identidad, catalogo, comun";
    private static final List<UUID> CREADOS = new CopyOnWriteArrayList<>();

    private RenovarSesion refresco;
    private EmitirAcceso emitirAcceso;
    private UUID superAdmin;

    @BeforeEach
    void armarRefrescoYEmision() {
        dsl.execute(
                """
                INSERT INTO identidad.politica_token
                    (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora,
                     cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos,
                     exige_dispositivo_conocido, invalida_anteriores, vigente_desde)
                VALUES ('REFRESCO_SESION', 43200, 64, 1, 0, 0, 200, 'COOKIE_HTTPONLY', false, false,
                        '2026-01-01T00:00:00-04:00')
                ON CONFLICT (proposito, vigente_desde) DO NOTHING
                """);
        // The ephemeral CI database has the schema without operational seeds: the role is created explicitly.
        dsl.execute(
                """
                INSERT INTO identidad.rol (id, codigo, nombre, ambito, es_sistema)
                VALUES (?, 'SUPER_ADMIN', 'Super administrador de prueba', 'GLOBAL', true)
                ON CONFLICT (codigo) DO NOTHING
                """,
                UUID.randomUUID());
        superAdmin = dsl.fetchSingle("SELECT id FROM identidad.rol WHERE codigo = 'SUPER_ADMIN'")
                .get(0, UUID.class);
        var usuarios = new UsuarioRepositorio();
        refresco = new RenovarSesion(new Datos(dsl), usuarios, Reloj.delSistema(), Ids.seguros(), PEPPER);
        emitirAcceso = new EmitirAcceso(
                new Datos(dsl), new AccesosRepositorio(), new EmisorDeAcceso("", ""), Reloj.delSistema(), usuarios);
    }

    @AfterAll
    static void liberarElCupo() {
        // The pilot quota (AP-CU01-14) spans the whole run: what this class creates is retired at the end.
        for (UUID u : CREADOS) {
            dsl.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE id = ?", u);
        }
    }

    @Test
    @DisplayName("Dado una sesion abierta antes del SUPER_ADMIN · Cuando refresca · Entonces se revoca y no hay token")
    void sesionPreviaALaElevacionSeRevoca() {
        UUID usuario = operadorConTotp();
        UUID sesion = sesionIniciadaHace(usuario, "10 minutes");
        String refresh = emitir(usuario, sesion);
        otorgarSuperAdmin(usuario, "0 seconds");

        assertThatThrownBy(() -> token(usuario, sesion)).isInstanceOf(SinContextoDeSesion.class);
        assertThat(renovar(refresh).renovada()).isFalse();

        assertThat(dsl.fetchValue("SELECT motivo_revocacion FROM identidad.sesion WHERE id = ?", sesion))
                .isEqualTo("TRIPLE_FACTOR_REQUERIDO");
        // No successor was issued: the family still holds only the original refresh, dead with its session.
        assertThat(refreshEmitidos(usuario)).isEqualTo(1L);
        // The revocation sticks: the refresh cannot be retried into a token later.
        assertThat(renovar(refresh).renovada()).isFalse();
    }

    @Test
    @DisplayName(
            "Dado un SUPER_ADMIN que abrio la sesion ya con el rol · Cuando refresca · Entonces renueva con el rol")
    void sesionPosteriorALaElevacionRenueva() {
        UUID usuario = operadorConTotp();
        otorgarSuperAdmin(usuario, "1 hour");
        UUID sesion = sesionIniciadaHace(usuario, "1 minute");
        String refresh = emitir(usuario, sesion);

        var renovacion = renovar(refresh);

        assertThat(renovacion.renovada()).isTrue();
        assertThat(token(usuario, sesion).permisos()).contains("SUPER_ADMIN");
        assertThat(dsl.fetchValue("SELECT revocada_en IS NULL FROM identidad.sesion WHERE id = ?", sesion))
                .isEqualTo(true);
    }

    @Test
    @DisplayName(
            "Dado un SUPER_ADMIN otorgado despues de la sesion y ya revocado · Cuando refresca · Entonces renueva sin el rol")
    void elevacionRevocadaNoBloquea() {
        UUID usuario = operadorConTotp();
        UUID sesion = sesionIniciadaHace(usuario, "10 minutes");
        String refresh = emitir(usuario, sesion);
        otorgarSuperAdmin(usuario, "0 seconds");
        dsl.execute(
                """
                UPDATE identidad.asignacion_rol SET revocada_en = now(), motivo_revocacion = 'prueba'
                 WHERE usuario_id = ? AND rol_id = ?
                """,
                usuario,
                superAdmin);

        assertThat(renovar(refresh).renovada()).isTrue();
        assertThat(token(usuario, sesion).permisos()).doesNotContain("SUPER_ADMIN");
    }

    @Test
    @DisplayName(
            "Dado un SUPER_ADMIN otorgado despues de la sesion pero ya vencido · Cuando refresca · Entonces renueva sin el rol")
    void elevacionVencidaNoBloquea() {
        UUID usuario = operadorConTotp();
        UUID sesion = sesionIniciadaHace(usuario, "10 minutes");
        String refresh = emitir(usuario, sesion);
        otorgarSuperAdmin(usuario, "0 seconds");
        dsl.execute(
                """
                UPDATE identidad.asignacion_rol SET vigente_hasta = now() - interval '1 second'
                 WHERE usuario_id = ? AND rol_id = ?
                """,
                usuario,
                superAdmin);

        assertThat(renovar(refresh).renovada()).isTrue();
    }

    @Test
    @DisplayName(
            "Dado una sesion de otra persona · Cuando a alguien mas le otorgan SUPER_ADMIN · Entonces esa sesion sigue renovando")
    void sesionDeOtroUsuarioNoSeConfunde() {
        UUID elevado = operadorConTotp();
        UUID otro = operadorConTotp();
        UUID sesionDelOtro = sesionIniciadaHace(otro, "10 minutes");
        String refresh = emitir(otro, sesionDelOtro);
        otorgarSuperAdmin(elevado, "0 seconds");

        assertThat(renovar(refresh).renovada()).isTrue();
    }

    private UUID operadorConTotp() {
        UUID usuario = fixtura.usuario("+5917" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000));
        CREADOS.add(usuario);
        fixtura.factor(usuario, "TOTP", true, true);
        return usuario;
    }

    /** {@code haceCuanto} is a PostgreSQL interval: how long ago the grant happened ("0 seconds" = now). */
    private void otorgarSuperAdmin(UUID usuario, String haceCuanto) {
        dsl.execute(
                """
                INSERT INTO identidad.asignacion_rol (id, usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
                VALUES (gen_random_uuid(), ?, ?, 'GLOBAL', ?, now() - ?::interval)
                """,
                usuario,
                superAdmin,
                fixtura.otorgante(),
                haceCuanto);
    }

    private UUID sesionIniciadaHace(UUID usuario, String intervalo) {
        UUID sesion = fixtura.sesionAbierta(usuario);
        dsl.execute("UPDATE identidad.sesion SET iniciada_en = now() - ?::interval WHERE id = ?", intervalo, sesion);
        return sesion;
    }

    private long refreshEmitidos(UUID usuario) {
        return ((Number) dsl.fetchValue(
                        "SELECT count(*) FROM identidad.token_verificacion WHERE usuario_id = ? AND tipo_token = 'REFRESCO'",
                        usuario))
                .longValue();
    }

    private EmitirAcceso.Acceso token(UUID usuario, UUID sesion) {
        // In production @Transactional opens the transaction; without Spring the test opens it.
        return transaccion.execute(e -> emitirAcceso.ejecutar(usuario, "BACKOFFICE", "SIMPLIFICADA", null, sesion));
    }

    private String emitir(UUID usuario, UUID sesion) {
        return transaccion
                .execute(e -> {
                    dsl.execute(SEARCH_PATH_DEL_SERVICIO);
                    return refresco.emitir(
                            usuario,
                            sesion,
                            "127.0.0.1",
                            "prueba",
                            UUID.randomUUID().toString());
                })
                .token();
    }

    private RenovarSesion.Renovacion renovar(String token) {
        return transaccion.execute(e -> {
            dsl.execute(SEARCH_PATH_DEL_SERVICIO);
            return refresco.renovar(
                    token, "127.0.0.1", "prueba", UUID.randomUUID().toString());
        });
    }
}
