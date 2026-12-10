package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales;
import bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales.Avance;
import bo.aportaya.identidad.dominio.ProgresoDeTutorialFila;
import bo.aportaya.identidad.infraestructura.ProgresoDeTutorialRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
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
 * ADR-045 · progreso de tutoriales contra PostgreSQL real y con el ROL REAL del servicio ({@code svc_identidad}, con su
 * politica de fila y sin DELETE): correcto (guardar y listar, idempotente), limite (reiniciar, reiniciar lo que no esta,
 * empezar de nuevo, marcas de tiempo en el futuro) e invalido (estado desconocido, indice negativo, ajeno, DELETE).
 * Datos SINTETICOS.
 */
class ProgresoDeTutorialRepositorioTest {

    private static final Instant AHORA = Instant.parse("2026-12-10T12:00:00Z");
    private static final OffsetDateTime T0 = OffsetDateTime.parse("2026-12-10T10:00:00Z");
    private static final OffsetDateTime T1 = OffsetDateTime.parse("2026-12-10T10:05:00Z");

    private static DSLContext dsl;
    private static TransactionTemplate tx;
    private static FixturaDeIdentidad fixtura;
    private static ProgresoDeTutoriales progreso;

    @BeforeAll
    static void preparar() {
        var pg = BaseDePrueba.contenedor();
        var ds = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(ds), SQLDialect.POSTGRES);
        tx = new TransactionTemplate(TransaccionesDePrueba.gestor(ds));
        fixtura = new FixturaDeIdentidad(dsl);
        Reloj fijo = () -> AHORA;
        progreso = new ProgresoDeTutoriales(new Datos(dsl), new ProgresoDeTutorialRepositorio(), fijo);
    }

    private static String telefono() {
        return "+591" + String.format("%08d", Math.abs(UUID.randomUUID().hashCode() % 100000000));
    }

    private static ContextoSesion ctx(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** Con el rol del servicio: lo que corre en produccion, con su RLS y sin DELETE. */
    private static <T> T comoServicio(Supplier<T> acto) {
        return tx.execute(estado -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return acto.get();
        });
    }

    private static Avance avance(String tutorial, String estado, int indice, int repeticiones) {
        return new Avance(tutorial, "1", estado, "paso-" + indice, indice, T0, null, T1, repeticiones);
    }

    private static int filasEnTabla(UUID usuario, String tutorial) {
        return dsl.fetchOne(
                        "SELECT count(*) FROM identidad.progreso_tutorial WHERE usuario_id = ? AND tutorial_id = ?",
                        usuario,
                        tutorial)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName("correcto: guardar y listar devuelve lo guardado, y la misma fila dos veces deja una sola fila igual")
    void guardarYListarEsIdempotente() {
        UUID u = fixtura.usuario(telefono());
        Avance a = avance("bienvenida", "en-progreso", 2, 1);

        ProgresoDeTutorialFila primera = comoServicio(() -> progreso.guardar(a, ctx(u)));
        ProgresoDeTutorialFila segunda = comoServicio(() -> progreso.guardar(a, ctx(u)));

        assertThat(segunda).isEqualTo(primera);
        assertThat(filasEnTabla(u, "bienvenida")).isEqualTo(1);
        List<ProgresoDeTutorialFila> listado = comoServicio(() -> progreso.listar(ctx(u)));
        assertThat(listado).containsExactly(primera);
        assertThat(primera.estado()).isEqualTo("en-progreso");
        assertThat(primera.indice()).isEqualTo(2);
        assertThat(primera.terminadoEn()).isNull();
    }

    @Test
    @DisplayName("limite: un avance nunca baja las repeticiones ni mueve el inicio de un tutorial en curso")
    void elAvanceNoRetrocede() {
        UUID u = fixtura.usuario(telefono());
        comoServicio(() -> progreso.guardar(avance("pagos", "en-progreso", 1, 3), ctx(u)));
        var masTarde = new Avance("pagos", "1", "en-progreso", "paso-4", 4, T1, null, T1.plusMinutes(1), 1);

        ProgresoDeTutorialFila f = comoServicio(() -> progreso.guardar(masTarde, ctx(u)));

        assertThat(f.repeticiones())
                .as("repeticiones: el mayor entre lo guardado y lo nuevo")
                .isEqualTo(3);
        assertThat(f.iniciadoEn()).as("el inicio original").isEqualTo(T0);
        assertThat(f.indice()).isEqualTo(4);
    }

    @Test
    @DisplayName(
            "limite: un estado final sin terminadoEn lo completa el servidor, y una marca futura se recorta al ahora")
    void estadoFinalYMarcasFuturas() {
        UUID u = fixtura.usuario(telefono());
        var futuro = OffsetDateTime.ofInstant(AHORA.plusSeconds(86_400), ZoneOffset.UTC);
        var a = new Avance("cierre", "1", "completado", null, 5, T0, null, futuro, 0);

        ProgresoDeTutorialFila f = comoServicio(() -> progreso.guardar(a, ctx(u)));

        assertThat(f.ultimaInteraccion()).isEqualTo(OffsetDateTime.ofInstant(AHORA, ZoneOffset.UTC));
        assertThat(f.terminadoEn()).isEqualTo(f.ultimaInteraccion());
        assertThat(f.estado()).isEqualTo("completado");
    }

    @Test
    @DisplayName(
            "limite: reiniciar saca el tutorial del listado, reiniciar de nuevo o lo que no esta no falla, y se puede empezar otra vez")
    void reiniciarEsIdempotenteYSeEmpiezaDeNuevo() {
        UUID u = fixtura.usuario(telefono());
        comoServicio(() -> progreso.guardar(avance("sorteo", "completado", 6, 2), ctx(u)));

        comoServicio(() -> {
            progreso.reiniciar("sorteo", ctx(u));
            progreso.reiniciar("sorteo", ctx(u));
            progreso.reiniciar("nunca-empezado", ctx(u));
            return null;
        });

        assertThat(comoServicio(() -> progreso.listar(ctx(u)))).isEmpty();
        assertThat(filasEnTabla(u, "sorteo")).as("no se borra: queda pendiente").isEqualTo(1);
        assertThat(filasEnTabla(u, "nunca-empezado")).isZero();

        var de0 = new Avance("sorteo", "2", "en-progreso", "paso-0", 0, T1, null, T1, 0);
        ProgresoDeTutorialFila f = comoServicio(() -> progreso.guardar(de0, ctx(u)));
        assertThat(f.iniciadoEn()).as("empieza de cero con las fechas nuevas").isEqualTo(T1);
        assertThat(f.repeticiones()).isZero();
        assertThat(f.version()).isEqualTo("2");
    }

    @Test
    @DisplayName("invalido: un estado desconocido o un indice negativo se rechazan antes de tocar la base")
    void entradaInvalida() {
        UUID u = fixtura.usuario(telefono());

        assertThatThrownBy(() -> comoServicio(() -> progreso.guardar(avance("x", "terminado", 0, 0), ctx(u))))
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> comoServicio(() -> progreso.guardar(avance("x", "en-progreso", -1, 0), ctx(u))))
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> comoServicio(() -> progreso.guardar(avance("x", "en-progreso", 0, -1), ctx(u))))
                .isInstanceOf(ErrorDeDominio.class);
        assertThat(filasEnTabla(u, "x")).isZero();
    }

    @Test
    @DisplayName(
            "invalido (ajeno): una persona no ve, no pisa y no reinicia el avance de otra, ni con el mismo tutorial")
    void aislamientoEntrePersonas() {
        UUID a = fixtura.usuario(telefono());
        UUID b = fixtura.usuario(telefono());
        comoServicio(() -> progreso.guardar(avance("bienvenida", "completado", 9, 1), ctx(a)));

        assertThat(comoServicio(() -> progreso.listar(ctx(b)))).isEmpty();
        comoServicio(() -> progreso.guardar(avance("bienvenida", "en-progreso", 1, 0), ctx(b)));
        comoServicio(() -> {
            progreso.reiniciar("bienvenida", ctx(b));
            return null;
        });

        ProgresoDeTutorialFila deA = comoServicio(() -> progreso.listar(ctx(a))).get(0);
        assertThat(deA.estado()).isEqualTo("completado");
        assertThat(deA.indice()).isEqualTo(9);
        assertThat(comoServicio(() -> progreso.listar(ctx(b)))).isEmpty();
    }

    @Test
    @DisplayName("invalido (RLS): con el rol real y la sesion de B, la base no deja leer ni escribir filas de A")
    void laBaseNoDejaLoAjeno() {
        UUID a = fixtura.usuario(telefono());
        UUID b = fixtura.usuario(telefono());
        comoServicio(() -> progreso.guardar(avance("rls", "en-progreso", 3, 0), ctx(a)));

        int vistas = tx.execute(estado -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            dsl.execute(
                    "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'PARTICIPANTE', true)",
                    b.toString());
            return dsl.fetchOne("SELECT count(*) FROM identidad.progreso_tutorial WHERE usuario_id = ?", a)
                    .get(0, Integer.class);
        });
        assertThat(vistas).as("filas de A que ve la sesion de B").isZero();

        assertThatThrownBy(() -> tx.execute(estado -> {
                    dsl.execute("SET LOCAL ROLE svc_identidad");
                    dsl.execute(
                            "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'PARTICIPANTE', true)",
                            b.toString());
                    return dsl.execute(
                            "INSERT INTO identidad.progreso_tutorial (usuario_id, tutorial_id, version, estado, indice,"
                                    + " iniciado_en, ultima_interaccion, repeticiones)"
                                    + " VALUES (?, 'rls-ajeno', '1', 'en-progreso', 0, now(), now(), 0)",
                            a);
                }))
                .hasMessageContaining("row-level security");
    }

    @Test
    @DisplayName(
            "invalido (permisos): el rol del servicio no tiene DELETE, por eso reiniciar es una actualizacion y no un borrado")
    void elRolNoPuedeBorrar() {
        UUID u = fixtura.usuario(telefono());
        comoServicio(() -> progreso.guardar(avance("sin-delete", "en-progreso", 1, 0), ctx(u)));

        assertThatThrownBy(() -> comoServicio(
                        () -> dsl.execute("DELETE FROM identidad.progreso_tutorial WHERE usuario_id = ?", u)))
                .hasMessageContaining("permission denied");
    }
}
