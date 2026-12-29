package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.ConsultarPersonasParaCribado;
import bo.aportaya.identidad.dominio.PersonaParaCribar;
import bo.aportaya.identidad.infraestructura.PersonasParaCribadoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Condicion 125 · a quien se criba y que deja rastro, con {@code svc_identidad} y RLS. Datos sinteticos. */
class PersonasParaCribadoRepositorioTest {

    private static final String IP = "10.0.0.7";
    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;
    private static FixturaDeIdentidad fixtura;
    private static ConsultarPersonasParaCribado consulta;

    private final UUID servicio = persona("ACTIVO");
    private final ContextoSesion sesion = ContextoSesion.de(
            servicio, "SERVICIO_CUMPLIMIENTO", new Traza(UUID.randomUUID().toString()));

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_identidad");
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion =
                new TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(fuente));
        fixtura = new FixturaDeIdentidad(dslFixtura);
        consulta = new ConsultarPersonasParaCribado(
                new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES)),
                new PersonasParaCribadoRepositorio(),
                Reloj.delSistema());
    }

    private static UUID persona(String estado) {
        UUID id = fixtura.usuario(TelefonosDePrueba.unico());
        dslFixtura.execute("UPDATE identidad.usuario SET estado = ? WHERE id = ?", estado, id);
        return id;
    }

    private static List<UUID> ids(Supplier<List<PersonaParaCribar>> acto) {
        return transaccion.execute(t -> acto.get()).stream()
                .map(PersonaParaCribar::usuarioId)
                .toList();
    }

    private int rastroDe(UUID persona) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT count(*)::int FROM comun.registro_acceso_datos
                         WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND operacion = 'LECTURA'
                        """,
                        servicio,
                        persona)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName(
            "el recorrido pasa una vez por cada persona que ya paso la verificacion, bloqueada o no, y deja rastro")
    void recorrido() {
        UUID activa = persona("ACTIVO");
        UUID bloqueada = persona("BLOQUEADO_SEGURIDAD");
        UUID sinVerificar = persona("PENDIENTE_VERIFICACION");
        UUID incompleta = persona("INCOMPLETO_KYC");

        List<UUID> todas = new ArrayList<>();
        UUID ultimo = null;
        while (true) {
            UUID desde = ultimo;
            var pagina = ids(() -> consulta.despuesDe(desde, 3, IP, sesion));
            todas.addAll(pagina);
            if (pagina.size() < 3) {
                break;
            }
            ultimo = pagina.getLast();
        }

        assertThat(todas).doesNotHaveDuplicates().contains(activa, bloqueada).doesNotContain(sinVerificar, incompleta);
        assertThat(todas.stream().map(UUID::toString).toList()).isSorted();
        assertThat(rastroDe(activa)).isEqualTo(1);
        assertThat(rastroDe(sinVerificar)).isZero();
    }

    @Test
    @DisplayName(
            "por identificador vale cualquier estado: se la criba apenas se la aprueba; quien no existe no aparece")
    void porIdentificador() {
        UUID recien = persona("PENDIENTE_VERIFICACION");
        UUID nadie = UUID.randomUUID();
        var leidas = transaccion.execute(t -> consulta.de(List.of(recien, nadie), IP, sesion));
        assertThat(leidas).singleElement().satisfies(p -> {
            assertThat(p.usuarioId()).isEqualTo(recien);
            assertThat(p.nombreCompleto()).isEqualTo("Ana Quispe");
            assertThat(p.nacimiento()).isNotNull();
        });
        assertThat(rastroDe(recien)).isEqualTo(1);
        assertThat(rastroDe(nadie)).isZero();
    }

    @Test
    @DisplayName("limite: una cuenta de servicio no es una persona y no se recorre")
    void cuentaDeServicio() {
        UUID maquina = persona("ACTIVO");
        UUID quien = persona("ACTIVO");
        dslFixtura.execute(
                """
                INSERT INTO identidad.rol (codigo, nombre, ambito, es_sistema)
                VALUES ('SERVICIO_CUMPLIMIENTO', 'Servicio', 'GLOBAL', true) ON CONFLICT (codigo) DO NOTHING
                """);
        dslFixtura.execute(
                """
                INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
                SELECT ?, id, 'GLOBAL', ?, now() FROM identidad.rol WHERE codigo = 'SERVICIO_CUMPLIMIENTO'
                """,
                maquina,
                quien);
        assertThat(ids(() -> consulta.despuesDe(null, 10_000, IP, sesion)))
                .contains(quien)
                .doesNotContain(maquina);
    }
}
