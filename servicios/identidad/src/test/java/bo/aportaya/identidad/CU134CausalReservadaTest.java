package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida.Evidencia;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida.Propuesta;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Hechos;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Relacion;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-134 · lo que anota el personal no cambia nada de lo que lee la titular, y lo reservado no entra por este caso. */
class CU134CausalReservadaTest extends EscenarioDeCU134 {

    private static final String COMUN = "Los comprobantes presentados no coinciden con los pagos que figuran.";
    private static final String RESERVADA = "Coincide con un caso reservado de Cumplimiento: lista y reporte a la UIF.";

    private static CU134GestionarMedida reales;
    private static TransactionTemplate servicio;

    @BeforeAll
    static void conElRolReal() {
        var fuente = ComoElServicio.conRol("svc_identidad");
        servicio = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        reales = new CU134GestionarMedida(
                new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES)),
                new MedidasDeCuentaRepositorio(),
                new AccesosRepositorio(),
                (actor, evidencia, acto, recurso) -> false,
                new Outbox("identidad"),
                Reloj.delSistema());
    }

    private static ContextoSesion titular(UUID persona) {
        return ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** Lo unico que puede variar entre dos personas: identificadores y fechas. */
    private static String sinIdsNiFechas(Object vista) {
        return String.valueOf(vista)
                .replaceAll("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}", "ID")
                .replaceAll("\\d{4}-\\d{2}-\\d{2}T[0-9:.]+(Z|[+-]\\d{2}:\\d{2})", "FECHA");
    }

    private static String error(UUID id, UUID persona) {
        try {
            servicio.execute(e -> reales.apelar(id, "Vuelvo a apelar la medida.", titular(persona)));
            return "sin error";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor() + " " + e.getMessage();
        }
    }

    /** Todo lo que una persona llega a leer de su medida, de punta a punta, con la nota del personal que se indique. */
    private static List<String> loQueLee(String nota) {
        UUID analista = persona();
        UUID responsable = persona();
        UUID ana = persona();
        UUID id = transaccion
                .execute(e -> medidas.proponer(
                        ana,
                        new Propuesta(
                                "FRAUDE_CON_EVIDENCIA",
                                "SUSPENSION_TEMPORAL",
                                true,
                                nota,
                                List.of(new Evidencia(nota, null)),
                                Optional.empty(),
                                Optional.empty()),
                        UUID.randomUUID().toString(),
                        como(analista)))
                .expediente()
                .id();
        // Lo que la titular lee es esto y nada de la nota: lo escribe una persona y lo revisa otra.
        explicar(id, analista, new Hechos(Relacion.NINGUNA, HECHOS));
        List<String> leido = new ArrayList<>();
        leido.add(sinIdsNiFechas(servicio.execute(e -> reales.consultar(id, titular(ana), "10.0.0.1"))));
        leido.add(error(id, ana));
        transaccion.execute(e -> medidas.notificar(id, OffsetDateTime.now(), como(analista)));
        leido.add(sinIdsNiFechas(
                servicio.execute(e -> reales.descargo(id, "Presento mis comprobantes.", List.of(), titular(ana)))));
        transaccion.execute(
                e -> medidas.decidir(id, "CONFIRMADA", nota, Optional.of(RAZONES), EVIDENCIA, como(responsable)));
        leido.add(sinIdsNiFechas(servicio.execute(e -> reales.consultar(id, titular(ana), "10.0.0.1"))));
        leido.add(sinIdsNiFechas(servicio.execute(e -> reales.apelar(id, "Esos retiros los hice yo.", titular(ana)))));
        leido.add(error(id, ana));
        return leido;
    }

    @Test
    @DisplayName(
            "rls · con una nota reservada y con una comun, la titular lee exactamente lo mismo en todo el recorrido")
    void nadaLasDistingue() {
        List<String> comun = loQueLee(COMUN);
        List<String> reservada = loQueLee(RESERVADA);
        assertThat(comun).hasSize(6).allSatisfy(t -> assertThat(t).isNotBlank().doesNotContain(COMUN));
        assertThat(comun.get(0)).contains("FRAUDE_CON_EVIDENCIA");
        assertThat(reservada).isEqualTo(comun);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"SOSPECHA_DE_LAVADO", "COINCIDENCIA_EN_LISTAS", "REPORTE_A_LA_UIF", "ORDEN_DE_AUTORIDAD"})
    @DisplayName("rechaza · una causal reservada no abre una medida de cuenta: ni por el servicio ni en la base")
    void lasReservadasNoEntran(String causal) {
        UUID analista = persona();
        UUID ana = persona();
        assertThatThrownBy(() -> proponer(analista, ana, causal, "SUSPENSION_TEMPORAL", false))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU134-04"));
        assertThat(siembra.fetchValue(
                        "SELECT count(*)::int FROM identidad.expediente_medida_cuenta WHERE usuario_id = ?", ana))
                .isEqualTo(0);
        UUID comun = proponer(analista, ana, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", false)
                .expediente()
                .id();
        assertThat(rechazaLaBase(
                        "UPDATE identidad.expediente_medida_cuenta SET causal = ? WHERE id = ?", causal, comun))
                .contains("ck_expediente_medida_cuenta_causal");
    }
}
