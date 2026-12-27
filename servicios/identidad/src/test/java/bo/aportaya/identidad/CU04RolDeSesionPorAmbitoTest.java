package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.nimbusds.jwt.SignedJWT;
import java.text.ParseException;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F1.L4.M09 · el rol de sesion sale del departamento REAL de los roles vigentes y no de «tiene algun rol GLOBAL», y la
 * vigencia de la asignacion se respeta. Contra PostgreSQL real y el rol del servicio con RLS forzada. Datos sinteticos.
 */
class CU04RolDeSesionPorAmbitoTest {

    private static DSLContext dsl;
    private static DSLContext siembra;
    private static TransactionTemplate transaccion;
    private static FixturaDeIdentidad fixtura;
    private static EmitirAcceso emitir;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_identidad");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        siembra = TransaccionesDePrueba.siembra(fuente);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        fixtura = new FixturaDeIdentidad(siembra);
        emitir = new EmitirAcceso(
                new Datos(dsl),
                new AccesosRepositorio(),
                new EmisorDeAcceso("", ""),
                Reloj.delSistema(),
                new UsuarioRepositorio());
    }

    private static final java.util.List<String> TELEFONOS = new java.util.concurrent.CopyOnWriteArrayList<>();

    private static String telefono() {
        String t = TelefonosDePrueba.unico();
        TELEFONOS.add(t);
        return t;
    }

    /** El cupo del piloto es de toda la corrida (AP-CU01-14): lo que esta clase crea se da de baja al terminar. */
    @org.junit.jupiter.api.AfterAll
    static void liberarElCupo() {
        for (String t : TELEFONOS) {
            siembra.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE telefono_e164 = ?", t);
        }
        siembra.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE id = ?", fixtura.otorgante());
    }

    private static UUID operadorConRol(String departamento, String vigenteHasta) {
        UUID operador = fixtura.usuario(telefono());
        String codigo = "RS" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999);
        UUID rol = UUID.randomUUID();
        siembra.execute(
                """
                INSERT INTO identidad.rol (id, codigo, nombre, ambito, es_sistema, departamento)
                VALUES (?, ?, ?, 'GLOBAL', false, ?)
                """,
                rol,
                codigo,
                codigo,
                departamento);
        siembra.execute(
                """
                INSERT INTO identidad.asignacion_rol (id, usuario_id, rol_id, ambito, otorgada_por, otorgada_en,
                vigente_hasta) VALUES (gen_random_uuid(), ?, ?, 'GLOBAL', ?, now(), ?::timestamptz)
                """,
                operador,
                rol,
                fixtura.otorgante(),
                vigenteHasta);
        return operador;
    }

    /** Los de los roles GLOBAL de la semilla: un departamento nuevo entra solo en la prueba. */
    private static java.util.Set<String> departamentosDelPersonal() throws java.io.IOException {
        var directorio = java.nio.file.Path.of("").toAbsolutePath();
        while (directorio != null && !java.nio.file.Files.isDirectory(directorio.resolve("infra/seeders/minimos"))) {
            directorio = directorio.getParent();
        }
        var semilla = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(directorio
                        .resolve("infra/seeders/minimos/10-roles-y-permisos.json")
                        .toFile());
        var departamentos = new java.util.TreeSet<String>();
        for (var fila : semilla.findParents("departamento")) {
            if ("GLOBAL".equals(fila.path("ambito").asText())) {
                departamentos.add(fila.path("departamento").asText());
            }
        }
        return departamentos;
    }

    private static String rolDelToken(UUID usuario) throws ParseException {
        var acceso = transaccion.execute(
                e -> emitir.ejecutar(usuario, "BACKOFFICE", "SIMPLIFICADA", null, UUID.randomUUID()));
        return SignedJWT.parse(acceso.token()).getJWTClaimsSet().getStringClaim("rol");
    }

    /** Filas de OTRO usuario que ve una sesion con ese rol de aplicacion, con el rol de base del servicio. */
    private static int filasAjenasQueVe(String rolDeSesion, UUID quienMira, UUID ajeno) {
        return transaccion.execute(e -> {
            siembra.execute("SET LOCAL ROLE svc_identidad");
            siembra.fetch(
                    "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', ?, true)",
                    quienMira.toString(),
                    rolDeSesion);
            return siembra.fetchValue("SELECT count(*)::int FROM identidad.usuario WHERE id = ?", ajeno)
                            instanceof Number n
                    ? n.intValue()
                    : -1;
        });
    }

    @Test
    @DisplayName(
            "Dado un operador del departamento COMERCIAL con el rol ANUNCIANTE · Cuando abre sesion · Entonces su rol de sesion es OPERADOR y no ve datos de otro participante")
    void elAnuncianteNoVeDatosAjenos() throws ParseException {
        UUID anunciante = operadorConRol("COMERCIAL", null);
        UUID participante = fixtura.usuario(telefono());

        String rol = rolDelToken(anunciante);

        assertThat(rol).isEqualTo("OPERADOR");
        assertThat(filasAjenasQueVe(rol, anunciante, participante)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un operador del departamento CUMPLIMIENTO · Cuando abre sesion · Entonces su rol de sesion es BACKOFFICE y ve al participante")
    void cumplimientoSiVe() throws ParseException {
        UUID oficial = operadorConRol("CUMPLIMIENTO", null);
        UUID participante = fixtura.usuario(telefono());

        String rol = rolDelToken(oficial);

        assertThat(rol).isEqualTo("BACKOFFICE");
        assertThat(filasAjenasQueVe(rol, oficial, participante)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls · cada departamento del catalogo abre sesion de operador: BACKOFFICE si justifica ver a otros, OPERADOR si no, y solo el primero ve al ajeno")
    void cadaDepartamento() throws Exception {
        var departamentos = departamentosDelPersonal();
        assertThat(departamentos).contains("COMERCIAL", "EJECUTIVO", "CUMPLIMIENTO", "SOPORTE");
        UUID ajeno = fixtura.usuario(telefono());
        for (String departamento : departamentos) {
            UUID operador = operadorConRol(departamento, null);
            boolean veAOtros = bo.aportaya.identidad.dominio.PerfilDeAcceso.DEPARTAMENTOS_CON_ACCESO_A_DATOS.contains(
                    departamento);
            String rol = rolDelToken(operador);
            assertThat(rol).as(departamento).isEqualTo(veAOtros ? "BACKOFFICE" : "OPERADOR");
            assertThat(filasAjenasQueVe(rol, operador, ajeno)).as(departamento).isEqualTo(veAOtros ? 1 : 0);
        }
    }

    @Test
    @DisplayName(
            "Dado un participante ajeno · Cuando lo consultan sesiones con rol BACKOFFICE, CUMPLIMIENTO, AUDITOR, OPERADOR y PARTICIPANTE · Entonces solo las tres primeras lo ven")
    void matrizDeRolDeSesion() {
        UUID mira = fixtura.usuario(telefono());
        UUID ajeno = fixtura.usuario(telefono());

        assertThat(filasAjenasQueVe("BACKOFFICE", mira, ajeno)).isEqualTo(1);
        assertThat(filasAjenasQueVe("CUMPLIMIENTO", mira, ajeno)).isEqualTo(1);
        assertThat(filasAjenasQueVe("AUDITOR", mira, ajeno)).isEqualTo(1);
        assertThat(filasAjenasQueVe("OPERADOR", mira, ajeno)).isZero();
        assertThat(filasAjenasQueVe("PARTICIPANTE", mira, ajeno)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un operador con un rol GLOBAL vencido · Cuando se calcula su perfil de acceso · Entonces ya no es operador")
    void elRolVencidoNoLlegaAlToken() {
        UUID exoperador = operadorConRol("CUMPLIMIENTO", "2020-01-01T00:00:00Z");

        assertThat(esOperador(exoperador)).isFalse();
        assertThat(esOperador(operadorConRol("CUMPLIMIENTO", null)))
                .as("con el rol vigente, la misma consulta si lo dice")
                .isTrue();
    }

    private static boolean esOperador(UUID usuario) {
        return transaccion.<Boolean>execute(e -> TransaccionesDePrueba.comoOperador(
                dsl, usuario, d -> new UsuarioRepositorio().perfilDe(d, usuario).esOperador()));
    }
}
