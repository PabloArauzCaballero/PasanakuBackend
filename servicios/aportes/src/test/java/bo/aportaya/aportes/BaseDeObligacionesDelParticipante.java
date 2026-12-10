package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PertenenciaDelParticipante;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.sql.SQLException;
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
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * B-39 · el armado comun de las pruebas de las obligaciones de quien paga, con el ROL REAL de la base ({@code svc_aportes})
 * y el DOBLE declarado de {@link HechosDeGrupos} (regla 65). Separado de las pruebas por tamano (barrido: 300 lineas).
 */
abstract class BaseDeObligacionesDelParticipante extends BaseDeAportes {

    /** El doble de {@code grupos}: de quien es cada participante, y si esta caido. */
    protected static final class GruposDoble implements HechosDeGrupos {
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
    protected static final class ConRolDeServicio extends DriverManagerDataSource {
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

    protected GruposDoble grupos;
    protected ConsultarObligacionesDelParticipante consulta;
    // H3.S1.M4: las mismas piezas con el rol real, para armar otros casos de uso sobre la misma pertenencia.
    protected Datos datosDelServicio;
    protected PertenenciaDelParticipante pertenenciaDelServicio;
    protected DataSourceTransactionManager transaccionesDelServicio;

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
        datosDelServicio = new Datos(dslDelServicio);
        pertenenciaDelServicio = pertenencia;
        transaccionesDelServicio = new DataSourceTransactionManager(fuente);
        consulta = new ConsultarObligacionesDelParticipante(
                new Datos(dslDelServicio), new ObligacionRepositorio(), pertenencia);
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected record Caso(UUID usuario, FixturaDeAportes.Obligacion primera, UUID periodo, UUID cupo) {}

    protected Caso caso() {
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
    protected UUID otra(Caso c, String estado, int diasHastaVencer) {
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

    protected ContextoSesion como(UUID usuario) {
        grupos.preguntaDe = usuario;
        return contextoDe(usuario);
    }
}
