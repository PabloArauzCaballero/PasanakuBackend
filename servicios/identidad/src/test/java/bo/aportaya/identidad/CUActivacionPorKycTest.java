package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc;
import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc.Resultado;
import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc.VerificacionResuelta;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H4.S3.M4 · el consumidor de {@code kyc.verificacion_resuelta} contra PostgreSQL real: lo que antes hacia la aprobacion
 * dentro de la transaccion de identidad ({@code RevisionRepositorio.java:195-235}) ahora lo hace este caso de uso, una
 * sola vez por evento. Datos sinteticos (FixturaDeIdentidad).
 */
class CUActivacionPorKycTest {

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static ActivacionPorVerificacionKyc activacion;
    private static FixturaDeIdentidad fixtura;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        activacion = new ActivacionPorVerificacionKyc(new Datos(dsl));
        fixtura = new FixturaDeIdentidad(dsl);
        // El contenedor aplica el esquema sin semillas: el rol del catalogo se carga como en CU02RevisionTest.
        dsl.execute(
                """
                INSERT INTO identidad.rol (codigo, nombre, ambito, es_sistema)
                VALUES ('PARTICIPANTE', 'Participante de grupo', 'GRUPO', TRUE)
                ON CONFLICT (codigo) DO NOTHING
                """);
    }

    private static UUID cuenta(String estado) {
        UUID id = fixtura.usuario(
                "+59176" + String.format("%06d", Math.abs(UUID.randomUUID().hashCode() % 1_000_000)));
        dsl.execute("UPDATE identidad.usuario SET estado = ?, nivel_kyc = 'NINGUNO' WHERE id = ?", estado, id);
        return id;
    }

    private static VerificacionResuelta evento(UUID eventoId, UUID usuario, String decision, String nivel) {
        // revisadaPor es una persona interna de identidad: otorga el rol (fk_asignacion_rol_otorgada_por).
        UUID revisor = cuenta("ACTIVO");
        return new VerificacionResuelta(
                eventoId, UUID.randomUUID(), UUID.randomUUID(), usuario, decision, nivel, revisor);
    }

    private static Resultado aplicar(VerificacionResuelta e) {
        return transaccion.execute(estado -> activacion.aplicar(e));
    }

    private static String estadoDe(UUID usuario) {
        return dsl.fetchValue("SELECT estado || '/' || nivel_kyc FROM identidad.usuario WHERE id = ?", usuario)
                .toString();
    }

    private static int participantes(UUID usuario) {
        return dsl.fetchCount(
                DSL.table("identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id"),
                DSL.condition("a.usuario_id = ? AND r.codigo = 'PARTICIPANTE'", usuario));
    }

    private static int marcas(UUID eventoId) {
        return dsl.fetchCount(
                DSL.table("identidad.evento_consumido"),
                DSL.condition("id_evento = ? AND consumidor = ?", eventoId, ActivacionPorVerificacionKyc.CONSUMIDOR));
    }

    @Test
    @DisplayName(
            "correcto: una APROBADA activa la cuenta pendiente, fija el nivel que decidio kyc y asigna PARTICIPANTE")
    void aprobadaActiva() {
        UUID usuario = cuenta("PENDIENTE_VERIFICACION");

        assertThat(aplicar(evento(UUID.randomUUID(), usuario, "APROBADA", "INTERMEDIO")))
                .isEqualTo(Resultado.ACTIVADA);

        assertThat(estadoDe(usuario)).isEqualTo("ACTIVO/INTERMEDIO");
        assertThat(participantes(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName("duplicado: el mismo evento dos veces activa una sola vez y deja una sola marca de consumo")
    void mismoEventoDosVecesActivaUnaVez() {
        UUID usuario = cuenta("PENDIENTE_VERIFICACION");
        UUID eventoId = UUID.randomUUID();
        var e = evento(eventoId, usuario, "APROBADA", "COMPLETO");

        assertThat(aplicar(e)).isEqualTo(Resultado.ACTIVADA);
        // Entre las dos entregas alguien bloquea la cuenta: si el reenvio se aplicara, la reactivaria.
        dsl.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", usuario);
        assertThat(aplicar(e)).isEqualTo(Resultado.DUPLICADO);

        assertThat(estadoDe(usuario)).isEqualTo("SUSPENDIDO/COMPLETO");
        assertThat(participantes(usuario)).isEqualTo(1);
        assertThat(marcas(eventoId)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite: un evento DISTINTO sobre una cuenta que ya no esta pendiente no la toca (precondicion en el UPDATE)")
    void cuentaNoPendienteNoCambia() {
        UUID usuario = cuenta("SUSPENDIDO");

        assertThat(aplicar(evento(UUID.randomUUID(), usuario, "APROBADA", "BASICO")))
                .isEqualTo(Resultado.SIN_CAMBIO);

        assertThat(estadoDe(usuario)).isEqualTo("SUSPENDIDO/NINGUNO");
    }

    @Test
    @DisplayName("limite: una RECHAZADA no cambia la cuenta ni asigna rol, pero queda consumida")
    void rechazadaNoCambia() {
        UUID usuario = cuenta("PENDIENTE_VERIFICACION");
        UUID eventoId = UUID.randomUUID();

        assertThat(aplicar(evento(eventoId, usuario, "RECHAZADA", "NINGUNO"))).isEqualTo(Resultado.RECHAZADA);

        assertThat(estadoDe(usuario)).isEqualTo("PENDIENTE_VERIFICACION/NINGUNO");
        assertThat(participantes(usuario)).isZero();
        assertThat(marcas(eventoId)).isEqualTo(1);
    }

    @Test
    @DisplayName("desorden: la APROBADA llega antes que la «iniciada» (cuenta aun INCOMPLETO_KYC) y activa igual")
    void aprobadaAntesQueIniciadaActiva() {
        UUID usuario = cuenta("INCOMPLETO_KYC");

        assertThat(aplicar(evento(UUID.randomUUID(), usuario, "APROBADA", "INTERMEDIO")))
                .isEqualTo(Resultado.ACTIVADA);

        assertThat(estadoDe(usuario)).isEqualTo("ACTIVO/INTERMEDIO");
    }
}
