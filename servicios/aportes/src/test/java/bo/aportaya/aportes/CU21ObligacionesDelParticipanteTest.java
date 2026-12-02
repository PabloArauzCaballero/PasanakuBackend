package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PertenenciaDelParticipante;
import bo.aportaya.aportes.dominio.ObligacionAPagar;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * B-39 · la lectura de las obligaciones de quien paga, con el ROL REAL de la base ({@code svc_aportes}): cada conexion
 * de este caso de uso hace {@code SET ROLE svc_aportes}, como en produccion (el resto de la suite conecta como dueno).
 *
 * <p>La pertenencia participante -> usuario es de {@code grupos}: aca la contesta un DOBLE declarado de
 * {@link HechosDeGrupos} (regla 65), ejercitado en sus tres niveles: es del usuario, no es del usuario, y
 * {@code grupos} no contesta (falla cerrado con AP-CU21-07). Pendiente de verificar contra {@code grupos} real.
 */
class CU21ObligacionesDelParticipanteTest extends BaseDeAportes {

    /** El doble de {@code grupos}: de quien es cada participante, y si esta caido. */
    private static final class GruposDoble implements HechosDeGrupos {
        final Map<UUID, UUID> duenoDe = new ConcurrentHashMap<>();
        volatile boolean caido;
        volatile UUID preguntaDe;

        @Override
        public Optional<Admisibilidad> admisibilidad(UUID participanteId, UUID periodoId) {
            if (caido) {
                return Optional.empty();
            }
            return Optional.of(
                    new Admisibilidad(preguntaDe != null && preguntaDe.equals(duenoDe.get(participanteId)), true));
        }
    }

    /** Toda conexion sale con el rol del servicio, no con el dueno de la base. */
    private static final class ConRolDeServicio extends DriverManagerDataSource {
        ConRolDeServicio(String url, String usuario, String clave) {
            super(url, usuario, clave);
        }

        @Override
        protected Connection getConnectionFromDriver(Properties props) throws SQLException {
            Connection c = super.getConnectionFromDriver(props);
            try (var s = c.createStatement()) {
                s.execute("SET ROLE svc_aportes");
            }
            return c;
        }
    }

    private GruposDoble grupos;
    private ConsultarObligacionesDelParticipante consulta;

    @BeforeEach
    void armarConRolReal() {
        String url = System.getenv("APORTAYA_TEST_DB_URL");
        DataSource fuente;
        if (url != null && !url.isBlank()) {
            fuente = new ConRolDeServicio(
                    url,
                    System.getenv().getOrDefault("APORTAYA_TEST_DB_USER", "pasanaku"),
                    System.getenv().getOrDefault("APORTAYA_TEST_DB_PASSWORD", ""));
        } else {
            var c = BaseDePrueba.contenedor();
            fuente = new ConRolDeServicio(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        }
        var dslDelServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        grupos = new GruposDoble();
        var pertenencia = new PertenenciaDelParticipante(
                new Datos(dslDelServicio),
                new DataSourceTransactionManager(fuente),
                new EstadoDelParticipanteRepositorio(),
                new ObligacionRepositorio(),
                new PagoRepositorio(),
                grupos);
        consulta = new ConsultarObligacionesDelParticipante(
                new Datos(dslDelServicio), new ObligacionRepositorio(), pertenencia);
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(UUID usuario, FixturaDeAportes.Obligacion primera, UUID periodo, UUID cupo) {}

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        var primera = fixtura.obligacion(usuario, "500.00", 10);
        grupos.duenoDe.put(primera.participanteId(), usuario);
        var fila = dslFixtura.fetchOne(
                "SELECT periodo_id, cupo_id FROM aportes.obligacion_aporte WHERE id = ?", primera.id());
        return new Caso(usuario, primera, fila.get(0, UUID.class), fila.get(1, UUID.class));
    }

    private int numeroDePeriodo = 1;

    /**
     * Otra obligacion de la MISMA participacion, con su estado y vencimiento, en un periodo propio: hay una sola
     * obligacion por periodo y cupo (uq_obligacion_periodo_cupo).
     */
    private UUID otra(Caso c, String estado, int diasHastaVencer) {
        UUID periodo = UUID.randomUUID();
        numeroDePeriodo++;
        dslFixtura.execute(
                """
                INSERT INTO grupos.periodo
                    (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia,
                     fecha_entrega_prevista, estado, monto_objetivo, monto_recaudado, cupos_morosos)
                VALUES (?, ?, ?, current_date - 30, current_date + ?, current_date + ?,
                        current_date + 60, 'ABIERTO', 1500.00, 0, 0)
                """,
                periodo,
                c.primera().grupoId(),
                numeroDePeriodo,
                diasHastaVencer,
                diasHastaVencer);
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.obligacion_aporte
                    (id, grupo_id, periodo_id, cupo_id, participante_id, tipo, monto_esperado,
                     moneda, monto_pagado, monto_recargo, monto_condonado, monto_cubierto_garantia,
                     estado, fecha_vencimiento, fecha_fin_gracia, dias_mora, version)
                VALUES (?, ?, ?, ?, ?, 'APORTE_PERIODICO', 300.00, 'BOB', 0, 0, 0, 0,
                        ?, current_date + ?, current_date + ?, 0, 0)
                """,
                id,
                c.primera().grupoId(),
                periodo,
                c.cupo(),
                c.primera().participanteId(),
                estado,
                diasHastaVencer,
                diasHastaVencer);
        return id;
    }

    private ContextoSesion como(UUID usuario) {
        grupos.preguntaDe = usuario;
        return contextoDe(usuario);
    }

    @Test
    @DisplayName("rls: con svc_aportes la persona ve SU obligacion con el saldo pendiente exacto (esperado + recargo -"
            + " pagado), su moneda, vencimiento, estado y periodo (B-39)")
    void veSuObligacion() {
        Caso c = caso();
        dslFixtura.execute(
                """
                UPDATE aportes.obligacion_aporte
                   SET monto_recargo = 25.00, monto_pagado = 100.00, estado = 'PAGADO_PARCIAL'
                 WHERE id = ?
                """,
                c.primera().id());

        Optional<ObligacionAPagar> vista = consulta.una(c.primera().id(), como(c.usuario()));

        assertThat(vista).isPresent();
        var o = vista.get();
        assertThat(o.pendiente()).isEqualTo(Dinero.de("425.00", Moneda.BOB));
        assertThat(o.estado()).isEqualTo("PAGADO_PARCIAL");
        assertThat(o.vence()).isEqualTo(LocalDate.now().plusDays(10));
        assertThat(o.periodoId()).isEqualTo(c.periodo());
        assertThat(o.grupoId()).isEqualTo(c.primera().grupoId());
        assertThat(o.tipo()).isEqualTo("APORTE_PERIODICO");
    }

    @Test
    @DisplayName(
            "rechaza mostrar la obligacion de otra persona: vacio, la web contesta 404 sin confirmar que existe (B-39)")
    void noMuestraLaAjena() {
        Caso c = caso();
        UUID otraPersona = fixtura.usuario();

        assertThat(consulta.una(c.primera().id(), como(otraPersona))).isEmpty();
    }

    @Test
    @DisplayName("rechaza una obligacion que no existe con la misma respuesta que una ajena: vacio (B-39)")
    void inexistente() {
        Caso c = caso();

        assertThat(consulta.una(UUID.randomUUID(), como(c.usuario()))).isEmpty();
    }

    @Test
    @DisplayName("rls: las abiertas de la participacion propia, la que vence primero adelante, sin las pagadas ni"
            + " las anuladas (B-39)")
    void abiertasOrdenadas() {
        Caso c = caso();
        UUID vencida = otra(c, "VENCIDO", -3);
        UUID tardia = otra(c, "PROGRAMADO", 40);
        otra(c, "PAGADO", 5);
        otra(c, "ANULADO", 6);

        var pagina = consulta.abiertas(
                        c.primera().participanteId(), 20, Optional.empty(), Optional.empty(), como(c.usuario()))
                .orElseThrow();

        assertThat(pagina.items())
                .extracting(ObligacionAPagar::id)
                .containsExactly(vencida, c.primera().id(), tardia);
        assertThat(pagina.proximoDespuesDe()).isEmpty();
        assertThat(pagina.items())
                .allSatisfy(o -> assertThat(o.pendiente().monto()).isPositive());
    }

    @Test
    @DisplayName("rls: paginacion por cursor (vencimiento, id): dos paginas de 2 y 1 sin repetir ni saltear (B-39)")
    void paginacion() {
        Caso c = caso();
        otra(c, "PENDIENTE", 20);
        otra(c, "PENDIENTE", 30);
        ContextoSesion suyo = como(c.usuario());

        var primera = consulta.abiertas(c.primera().participanteId(), 2, Optional.empty(), Optional.empty(), suyo)
                .orElseThrow();
        var segunda = consulta.abiertas(
                        c.primera().participanteId(), 2, primera.proximoDespuesDe(), primera.proximoDespuesDeId(), suyo)
                .orElseThrow();

        assertThat(primera.items()).hasSize(2);
        assertThat(primera.proximoDespuesDeId()).contains(primera.items().get(1).id());
        assertThat(segunda.items()).hasSize(1);
        assertThat(segunda.proximoDespuesDe()).isEmpty();
        List<UUID> todas = new java.util.ArrayList<>(
                primera.items().stream().map(ObligacionAPagar::id).toList());
        todas.addAll(segunda.items().stream().map(ObligacionAPagar::id).toList());
        assertThat(todas).doesNotHaveDuplicates().hasSize(3);
    }

    @Test
    @DisplayName(
            "rechaza listar las obligaciones de la participacion de otra persona: vacio, la web contesta 404 (B-39)")
    void noListaLaAjena() {
        Caso c = caso();
        UUID otraPersona = fixtura.usuario();

        assertThat(consulta.abiertas(
                        c.primera().participanteId(), 20, Optional.empty(), Optional.empty(), como(otraPersona)))
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza listar una participacion inexistente con la misma respuesta que una ajena: vacio, 404"
            + " (REV1-R3-02, falla cerrado)")
    void rechazaListarLaInexistente() {
        caso();
        UUID cualquiera = fixtura.usuario();

        assertThat(consulta.abiertas(UUID.randomUUID(), 20, Optional.empty(), Optional.empty(), como(cualquiera)))
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza listar una participacion ajena SIN obligaciones: vacio, 404; antes respondia 200 con lista"
            + " vacia y servia de oraculo de existencia (REV1-R3-02)")
    void rechazaListarLaAjenaSinObligaciones() {
        UUID dueno = fixtura.usuario();
        UUID participacionSinObligaciones = UUID.randomUUID();
        grupos.duenoDe.put(participacionSinObligaciones, dueno);
        UUID otraPersona = fixtura.usuario();

        assertThat(consulta.abiertas(
                        participacionSinObligaciones, 20, Optional.empty(), Optional.empty(), como(otraPersona)))
                .isEmpty();
        // sin un periodo del cual preguntar no hay prueba de titularidad: ni el propio dueno la obtiene (declarado)
        assertThat(consulta.abiertas(participacionSinObligaciones, 20, Optional.empty(), Optional.empty(), como(dueno)))
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza listar una participacion ajena CON obligaciones abiertas: vacio, 404 (REV1-R3-02)")
    void rechazaListarLaAjenaConObligaciones() {
        Caso c = caso();
        otra(c, "PENDIENTE", 20);
        UUID otraPersona = fixtura.usuario();

        assertThat(consulta.abiertas(
                        c.primera().participanteId(), 20, Optional.empty(), Optional.empty(), como(otraPersona)))
                .isEmpty();
        assertThat(consulta.abiertas(
                        c.primera().participanteId(), 20, Optional.empty(), Optional.empty(), como(c.usuario())))
                .hasValueSatisfying(pagina -> assertThat(pagina.items()).hasSize(2));
    }

    @Test
    @DisplayName("rechaza afirmar la pertenencia si grupos no contesta (AP-CU21-07): falla cerrado, no muestra nada"
            + " (B-39)")
    void gruposCaido() {
        Caso c = caso();
        grupos.caido = true;

        assertThatThrownBy(() -> consulta.una(c.primera().id(), como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-07"));
        assertThatThrownBy(() -> consulta.abiertas(
                        c.primera().participanteId(), 20, Optional.empty(), Optional.empty(), como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("rls: el rol de las conexiones de esta prueba es svc_aportes, no el dueno de la base (B-39)")
    void elRolEsElDelServicio() {
        // Control de la prueba: si el SET ROLE no se aplicara, todo lo anterior estaria corriendo como superusuario.
        String url = System.getenv("APORTAYA_TEST_DB_URL");
        var c = url != null && !url.isBlank() ? null : BaseDePrueba.contenedor();
        DataSource fuente = c == null
                ? new ConRolDeServicio(
                        url,
                        System.getenv().getOrDefault("APORTAYA_TEST_DB_USER", "pasanaku"),
                        System.getenv().getOrDefault("APORTAYA_TEST_DB_PASSWORD", ""))
                : new ConRolDeServicio(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        String rol = DSL.using(fuente, SQLDialect.POSTGRES)
                .fetchOne("SELECT current_user")
                .get(0, String.class);
        assertThat(rol).isEqualTo("svc_aportes");
    }
}
