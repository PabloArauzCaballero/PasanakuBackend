package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.AperturaDePeriodos;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-15 · {@code Periodo.abrir()}: nadie pasaba un periodo de {@code PROGRAMADO} a {@code ABIERTO} y {@code aportes}
 * respondia AP-CU21-04 a toda generacion de obligaciones. Sobre PostgreSQL real, con el rol de produccion
 * ({@code SET LOCAL ROLE svc_grupos}); datos sinteticos.
 *
 * <p>El grupo de 4 cupos con 3 ocupados se inicia (CU-69) y queda con 3 periodos MENSUALES: el 1 se abre al iniciar; el 2
 * y el 3, cuando llega su {@code fecha_inicio}.
 */
class CU21AperturaDePeriodosTest extends BaseDeInicio {

    private AperturaDePeriodos apertura;

    @BeforeEach
    void prepararApertura() {
        apertura = new AperturaDePeriodos(
                new Datos(dsl), new CalendarioDelGrupoRepositorio(), Reloj.delSistema(), new Outbox("grupos"));
    }

    @Test
    @DisplayName(
            "Dado un grupo con fecha de inicio dentro de una semana · Cuando el organizador lo inicia con el rol real · "
                    + "Entonces el periodo 1 queda ABIERTO y el 2 y el 3 siguen PROGRAMADO")
    void alIniciarSeAbreElPeriodoUno() {
        UUID grupo = iniciadoConRolReal(LocalDate.now().plusDays(7));

        assertThat(estados(grupo)).containsExactly("ABIERTO", "PROGRAMADO", "PROGRAMADO");
    }

    @Test
    @DisplayName("Dado un grupo ya iniciado · Cuando llega el reintento del inicio con la misma clave · "
            + "Entonces devuelve lo mismo y los periodos no cambian (un inicio, una apertura)")
    void elReintentoDelInicioNoAbreNadaMas() {
        UUID grupo = grupoAbierto(4, del1Al(3), Set.of());
        UUID clave = UUID.randomUUID();
        iniciarConRolReal(grupo, clave);

        var otraVez = iniciarConRolReal(grupo, clave);

        assertThat(otraVez.estado()).isEqualTo("CONFORMADO");
        assertThat(estados(grupo)).containsExactly("ABIERTO", "PROGRAMADO", "PROGRAMADO");
    }

    @Test
    @DisplayName("Dado un grupo iniciado · Cuando la apertura corre el dia en que empieza el periodo 2 · "
            + "Entonces abre el 2 y solo el 2; y una segunda vuelta el mismo dia no abre nada (duplicado)")
    void abreElPeriodoDosEnSuFechaUnaSolaVez() {
        UUID grupo = iniciadoConRolReal(LocalDate.now());
        LocalDate dia2 = fechaInicio(grupo, 2);

        List<UUID> primera = abrirConRolReal(dia2);
        List<UUID> segunda = abrirConRolReal(dia2);

        assertThat(primera).contains(periodo(grupo, 2)).doesNotContain(periodo(grupo, 3));
        assertThat(segunda).doesNotContainAnyElementsOf(periodos(grupo));
        assertThat(estados(grupo)).containsExactly("ABIERTO", "ABIERTO", "PROGRAMADO");
    }

    @Test
    @DisplayName(
            "Dado un grupo iniciado · Cuando la apertura corre el dia anterior al periodo 2 · Entonces no abre nada de ese grupo")
    void antesDeSuFechaNoAbre() {
        UUID grupo = iniciadoConRolReal(LocalDate.now());

        List<UUID> abiertos = abrirConRolReal(fechaInicio(grupo, 2).minusDays(1));

        assertThat(abiertos).doesNotContainAnyElementsOf(periodos(grupo));
        assertThat(estados(grupo)).containsExactly("ABIERTO", "PROGRAMADO", "PROGRAMADO");
    }

    @Test
    @DisplayName("Dado un grupo que se quedo atras (llego la fecha del 2 y del 3) · Cuando corre la apertura · "
            + "Entonces se pone al dia en una sola vuelta")
    void unaVueltaPoneAlDia() {
        UUID grupo = iniciadoConRolReal(LocalDate.now());

        List<UUID> abiertos = abrirConRolReal(fechaInicio(grupo, 3));

        assertThat(abiertos).contains(periodo(grupo, 2), periodo(grupo, 3));
        assertThat(estados(grupo)).containsExactly("ABIERTO", "ABIERTO", "ABIERTO");
    }

    @Test
    @DisplayName(
            "Dado un periodo 2 todavia PROGRAMADO con fecha futura y un periodo 3 con fecha cumplida · Cuando corre la apertura · "
                    + "Entonces el 3 no se abre antes que el 2")
    void seAbrenEnOrden() {
        UUID grupo = iniciadoConRolReal(LocalDate.now());
        LocalDate dia3 = fechaInicio(grupo, 3);
        dslFixtura.execute(
                "UPDATE grupos.periodo SET fecha_inicio = ? WHERE grupo_id = ? AND numero = 2",
                dia3.plusDays(1),
                grupo);

        List<UUID> abiertos = abrirConRolReal(dia3);

        assertThat(abiertos).doesNotContainAnyElementsOf(periodos(grupo));
        assertThat(estados(grupo)).containsExactly("ABIERTO", "PROGRAMADO", "PROGRAMADO");
    }

    @Test
    @DisplayName(
            "Dado un grupo SUSPENDIDO con la fecha del periodo 2 cumplida · Cuando corre la apertura · Entonces no abre nada")
    void unGrupoSuspendidoNoAbre() {
        UUID grupo = iniciadoConRolReal(LocalDate.now());
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'SUSPENDIDO' WHERE id = ?", grupo);

        List<UUID> abiertos = abrirConRolReal(fechaInicio(grupo, 3));

        assertThat(abiertos).doesNotContainAnyElementsOf(periodos(grupo));
        assertThat(estados(grupo)).containsExactly("ABIERTO", "PROGRAMADO", "PROGRAMADO");
    }

    @Test
    @DisplayName(
            "Dado un grupo con el periodo 2 por abrir · Cuando dos vueltas corren a la vez (dos hilos y dos "
                    + "transacciones, sin ShedLock) · Entonces el periodo 2 se abre una sola vez: lo garantiza la precondicion del UPDATE")
    void dosVueltasALaVezAbrenUnaSolaVez() throws Exception {
        UUID grupo = iniciadoConRolReal(LocalDate.now());
        LocalDate dia2 = fechaInicio(grupo, 2);
        CountDownLatch largada = new CountDownLatch(1);

        List<CompletableFuture<List<UUID>>> vueltas = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            vueltas.add(CompletableFuture.supplyAsync(() -> {
                try {
                    largada.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return abrirConRolReal(dia2);
            }));
        }
        largada.countDown();

        UUID dos = periodo(grupo, 2);
        long veces = 0;
        for (var v : vueltas) {
            veces += v.get(30, TimeUnit.SECONDS).stream().filter(dos::equals).count();
        }
        assertThat(veces).isEqualTo(1);
        assertThat(estados(grupo)).containsExactly("ABIERTO", "ABIERTO", "PROGRAMADO");
    }

    @Test
    @DisplayName(
            "Dado un repositorio roto cuyo UPDATE devuelve siempre el mismo periodo sin sacarlo de PROGRAMADO · "
                    + "Cuando corre la apertura · Entonces corta en el tope (por abrir + 1), falla y no deja nada abierto ni emitido (R8-03)")
    void unUpdateQueNoAvanzaCortaEnElTope() {
        UUID grupo = iniciadoConRolReal(LocalDate.now());
        UUID dos = periodo(grupo, 2);
        LocalDate dia2 = fechaInicio(grupo, 2);
        int[] pasadas = {0};
        var roto = new CalendarioDelGrupoRepositorio() {
            @Override
            public List<UUID> abrirLosQueLlegaron(org.jooq.DSLContext d, LocalDate hoy) {
                pasadas[0]++;
                return List.of(dos);
            }
        };
        var conRepositorioRoto = new AperturaDePeriodos(new Datos(dsl), roto, Reloj.delSistema(), new Outbox("grupos"));
        int porAbrir = transaccion.execute(t -> new CalendarioDelGrupoRepositorio().porAbrir(dsl, dia2));

        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_grupos");
                    return conRepositorioRoto.abrirHasta(
                            dia2, new Traza(UUID.randomUUID().toString()));
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no termino");

        assertThat(pasadas[0]).isEqualTo(porAbrir + 1);
        assertThat(estados(grupo)).containsExactly("ABIERTO", "PROGRAMADO", "PROGRAMADO");
        assertThat(contar(
                        "SELECT count(*)::int FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = 'grupos.periodo_abierto'",
                        dos))
                .isZero();
    }

    // --- armado -------------------------------------------------------------------------------------------------

    /** Un grupo de 4 cupos con 3 ocupados, con la fecha de inicio dada, iniciado con el rol real del servicio. */
    private UUID iniciadoConRolReal(LocalDate fechaInicio) {
        UUID grupo = grupoAbierto(4, del1Al(3), Set.of());
        dslFixtura.execute("UPDATE grupos.grupo SET fecha_inicio = ? WHERE id = ?", fechaInicio, grupo);
        iniciarConRolReal(grupo, UUID.randomUUID());
        return grupo;
    }

    private bo.aportaya.grupos.aplicacion.CU69IniciarGrupo.Iniciado iniciarConRolReal(UUID grupo, UUID clave) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return inicio.iniciar(grupo, clave, de(organizador));
        });
    }

    private List<UUID> abrirConRolReal(LocalDate hoy) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return apertura.abrirHasta(hoy, new Traza(UUID.randomUUID().toString()));
        });
    }

    private List<String> estados(UUID grupo) {
        return dslFixtura
                .fetch("SELECT estado FROM grupos.periodo WHERE grupo_id = ? ORDER BY numero", grupo)
                .map(f -> f.get(0, String.class));
    }

    private List<UUID> periodos(UUID grupo) {
        return dslFixtura
                .fetch("SELECT id FROM grupos.periodo WHERE grupo_id = ? ORDER BY numero", grupo)
                .map(f -> f.get(0, UUID.class));
    }

    private UUID periodo(UUID grupo, int numero) {
        return dslFixtura
                .fetchOne("SELECT id FROM grupos.periodo WHERE grupo_id = ? AND numero = ?", grupo, (short) numero)
                .get(0, UUID.class);
    }

    private LocalDate fechaInicio(UUID grupo, int numero) {
        return dslFixtura
                .fetchOne("SELECT fecha_inicio FROM grupos.periodo WHERE grupo_id = ? AND numero = ?", grupo, (short)
                        numero)
                .get(0, LocalDate.class);
    }
}
