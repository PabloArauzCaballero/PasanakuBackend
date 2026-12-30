package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc;
import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc.Resultado;
import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc.VerificacionResuelta;
import bo.aportaya.identidad.aplicacion.RevisionPorVerificacionKyc;
import bo.aportaya.identidad.aplicacion.RevisionPorVerificacionKyc.VerificacionIniciada;
import bo.aportaya.identidad.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
 * H4.S3.M4 · el consumidor de {@code kyc.verificacion_resuelta} contra PostgreSQL real: lo que antes hacia la aprobacion
 * dentro de la transaccion de identidad ({@code RevisionRepositorio.java:195-235}) ahora lo hace este caso de uso, una
 * sola vez por evento. Datos sinteticos (FixturaDeIdentidad).
 */
class CUActivacionPorKycTest {

    private static DSLContext dsl;
    private static DSLContext siembra;
    private static TransactionTemplate transaccion;
    private static ActivacionPorVerificacionKyc activacion;
    private static FixturaDeIdentidad fixtura;
    private static RevisionPorVerificacionKyc revision;
    private static DSLContext otraConexion;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_identidad");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        siembra = TransaccionesDePrueba.siembra(fuente);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        activacion = new ActivacionPorVerificacionKyc(new Datos(dsl));
        fixtura = new FixturaDeIdentidad(siembra);
        revision = new RevisionPorVerificacionKyc(new Datos(dsl), new RegistroRepositorio());
        otraConexion = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        // El contenedor aplica el esquema sin semillas: el rol del catalogo se carga como en CU02RevisionTest.
        siembra.execute(
                """
                INSERT INTO identidad.rol (codigo, nombre, ambito, es_sistema)
                VALUES ('PARTICIPANTE', 'Participante de grupo', 'GRUPO', TRUE)
                ON CONFLICT (codigo) DO NOTHING
                """);
    }

    private static UUID cuenta(String estado) {
        UUID id = fixtura.usuario(TelefonosDePrueba.unico());
        siembra.execute("UPDATE identidad.usuario SET estado = ?, nivel_kyc = 'NINGUNO' WHERE id = ?", estado, id);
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
        return siembra.fetchValue("SELECT estado || '/' || nivel_kyc FROM identidad.usuario WHERE id = ?", usuario)
                .toString();
    }

    private static int participantes(UUID usuario) {
        return siembra.fetchCount(
                DSL.table("identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id"),
                DSL.condition("a.usuario_id = ? AND r.codigo = 'PARTICIPANTE'", usuario));
    }

    private static int marcas(UUID eventoId) {
        return siembra.fetchCount(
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
        siembra.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", usuario);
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

    private static RevisionPorVerificacionKyc.Resultado iniciar(UUID eventoId, UUID usuario) {
        return transaccion.execute(estado -> revision.aplicar(
                new VerificacionIniciada(eventoId, UUID.randomUUID(), UUID.randomUUID(), usuario, "INTERMEDIO")));
    }

    @Test
    @DisplayName(
            "fuera de orden: la APROBADA que llega antes que la iniciada se rechaza sin marcarse, y al reintentarla activa la cuenta")
    void aprobadaAntesQueIniciada() {
        UUID usuario = cuenta("INCOMPLETO_KYC");
        UUID aprobada = UUID.randomUUID();
        UUID iniciada = UUID.randomUUID();
        var e = evento(aprobada, usuario, "APROBADA", "INTERMEDIO");

        // Tambien si se repite: ningun intento la da por atendida.
        for (int intento = 0; intento < 3; intento++) {
            assertThatThrownBy(() -> aplicar(e))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("antes que iniciada");
        }
        assertThat(estadoDe(usuario)).isEqualTo("INCOMPLETO_KYC/NINGUNO");
        assertThat(participantes(usuario)).isZero();
        assertThat(marcas(aprobada)).isZero();

        assertThat(iniciar(iniciada, usuario)).isEqualTo(RevisionPorVerificacionKyc.Resultado.EN_REVISION);
        assertThat(aplicar(e)).isEqualTo(Resultado.ACTIVADA);
        assertThat(aplicar(e)).isEqualTo(Resultado.DUPLICADO);
        assertThat(iniciar(iniciada, usuario)).isEqualTo(RevisionPorVerificacionKyc.Resultado.DUPLICADO);

        assertThat(estadoDe(usuario)).isEqualTo("ACTIVO/INTERMEDIO");
        assertThat(participantes(usuario)).isEqualTo(1);
        assertThat(marcas(aprobada)).isEqualTo(1);
    }

    @Test
    @DisplayName("en orden: la iniciada, repetida, y despues la APROBADA dejan la cuenta activa")
    void enOrden() {
        UUID usuario = cuenta("INCOMPLETO_KYC");
        UUID iniciada = UUID.randomUUID();

        iniciar(iniciada, usuario);
        iniciar(iniciada, usuario);

        assertThat(aplicar(evento(UUID.randomUUID(), usuario, "APROBADA", "BASICO")))
                .isEqualTo(Resultado.ACTIVADA);
        assertThat(estadoDe(usuario)).isEqualTo("ACTIVO/BASICO");
    }

    @Test
    @DisplayName("concurrencia: si la iniciada se esta aplicando a la vez, la APROBADA la espera y activa")
    void iniciadaYAprobadaALaVez() throws Exception {
        UUID usuario = cuenta("INCOMPLETO_KYC");
        var e = evento(UUID.randomUUID(), usuario, "APROBADA", "BASICO");
        var pool = Executors.newSingleThreadExecutor();
        try {
            Future<Resultado> aprobada = transaccion.execute(estado -> {
                revision.aplicar(new VerificacionIniciada(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), usuario, "BASICO"));
                Future<Resultado> pedida = pool.submit(() -> aplicar(e));
                esperarQueAlguienEspere();
                return pedida;
            });

            assertThat(aprobada.get(20, TimeUnit.SECONDS)).isEqualTo(Resultado.ACTIVADA);
        } finally {
            pool.shutdownNow();
        }
        assertThat(estadoDe(usuario)).isEqualTo("ACTIVO/BASICO");
    }

    /** Hasta que la base diga que hay una consulta sobre la cuenta frenada por un candado. */
    private static void esperarQueAlguienEspere() {
        long limite = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (otraConexion.fetchCount(
                        DSL.table("pg_stat_activity"),
                        DSL.condition("wait_event_type = 'Lock' AND query LIKE '%identidad.usuario%'"))
                == 0) {
            assertThat(System.nanoTime()).as("la APROBADA tenia que esperar").isLessThan(limite);
            Thread.onSpinWait();
        }
    }

    @Test
    @DisplayName("nivel: sobre una cuenta activa sube y nunca baja; bloqueada no se toca; repetido no repite")
    void cuentaActivaSoloSube() {
        UUID usuario = cuenta("ACTIVO");
        siembra.execute("UPDATE identidad.usuario SET nivel_kyc = 'BASICO' WHERE id = ?", usuario);
        var sube = evento(UUID.randomUUID(), usuario, "APROBADA", "COMPLETO");

        assertThat(aplicar(sube)).isEqualTo(Resultado.NIVEL_SUBIDO);
        assertThat(aplicar(sube)).isEqualTo(Resultado.DUPLICADO);
        assertThat(aplicar(evento(UUID.randomUUID(), usuario, "APROBADA", "BASICO")))
                .isEqualTo(Resultado.SIN_CAMBIO);
        assertThat(estadoDe(usuario)).isEqualTo("ACTIVO/COMPLETO");

        UUID bloqueada = cuenta("SUSPENDIDO");
        assertThat(aplicar(evento(UUID.randomUUID(), bloqueada, "APROBADA", "COMPLETO")))
                .isEqualTo(Resultado.SIN_CAMBIO);
        assertThat(estadoDe(bloqueada)).isEqualTo("SUSPENDIDO/NINGUNO");
    }
}
