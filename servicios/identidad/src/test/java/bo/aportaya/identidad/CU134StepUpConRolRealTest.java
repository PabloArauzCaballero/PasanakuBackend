package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.EvidenciaStepUpConsumidaRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-04 · CU-134 con el ROL REAL del servicio ({@code svc_identidad}, RLS forzada). Revelar un dato completo y decidir
 * (o resolver, o liberar) una medida gastan la evidencia step-up de quien actua en
 * {@code identidad.evidencia_step_up_consumida}; si el consumo corre antes de fijar el contexto de la sesion, la
 * politica de fila lo rechaza con 42501. El escenario comun de CU-134 usa un doble que no escribe esa tabla.
 *
 * <p><b>Doble declarado</b> (regla 65): solo la validacion de la FIRMA del JWT de step-up; el consumo es el real.
 */
class CU134StepUpConRolRealTest extends EscenarioDeCU134 {

    private static CU134ConsultarParticipante consultaReal;
    private static CU134GestionarMedida medidasReales;

    @BeforeAll
    static void armarConConsumoReal() {
        Datos datos = new Datos(dsl);
        var consumidas = new EvidenciaStepUpConsumidaRepositorio(dsl);
        EvidenciaDeStepUp firmaDoble = (actor, evidencia, acto, recurso) -> consumidas.consumir(
                UUID.fromString(evidencia),
                actor,
                "ADMIN",
                OffsetDateTime.now(),
                OffsetDateTime.now().plusMinutes(5));
        var repo = new MedidasDeCuentaRepositorio();
        consultaReal = new CU134ConsultarParticipante(
                datos,
                new ParticipantesRepositorio(),
                repo,
                firmaDoble,
                Reloj.delSistema(),
                Avisos.deIdentidad(),
                120,
                30);
        medidasReales = new CU134GestionarMedida(
                datos, repo, new AccesosRepositorio(), firmaDoble, new Outbox("identidad"), Reloj.delSistema());
    }

    @Test
    @DisplayName(
            "rls: con el rol real, revelar el telefono gasta la evidencia y deja la lectura en el rastro (sin 42501)")
    void revelarConElRolReal() {
        UUID operador = persona();
        UUID participante = persona();
        UUID jti = UUID.randomUUID();

        var dato = comoServicio(() -> consultaReal.revelar(
                participante,
                "TELEFONO",
                "Verificar titularidad por llamada",
                jti.toString(),
                "10.0.0.1",
                como(operador)));

        assertThat(dato.map(CU134ConsultarParticipante.DatoCompleto::valor)).contains(telefonoDe(participante));
        assertThat(consumidas(jti)).isEqualTo(1);
    }

    @Test
    @DisplayName("rls: con el rol real, la misma evidencia no revela un segundo dato (AP-CU134-03)")
    void revelarNoReusaLaEvidencia() {
        UUID operador = persona();
        UUID participante = persona();
        UUID jti = UUID.randomUUID();
        comoServicio(() -> consultaReal.revelar(
                participante,
                "TELEFONO",
                "Verificar titularidad por llamada",
                jti.toString(),
                "10.0.0.1",
                como(operador)));

        assertThatThrownBy(() -> comoServicio(() -> consultaReal.revelar(
                        participante,
                        "CORREO",
                        "Verificar titularidad por correo",
                        jti.toString(),
                        "10.0.0.1",
                        como(operador))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU134-03"));
    }

    @Test
    @DisplayName("rls: con el rol real, decidir una medida gasta la evidencia del responsable y la medida queda firme")
    void decidirConElRolReal() {
        UUID analista = persona();
        UUID responsable = persona();
        UUID participante = persona();
        UUID id = proponer(analista, participante, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", true)
                .expediente()
                .id();
        transaccion.execute(e -> medidas.notificar(id, OffsetDateTime.now(), como(analista)));
        transaccion.execute(e -> medidas.descargo(
                id, "Presento mi descargo con los comprobantes de mis pagos.", List.of(), como(participante)));
        UUID jti = UUID.randomUUID();

        var vista = comoServicio(() -> medidasReales.decidir(
                id,
                "CONFIRMADA",
                "La evidencia del sistema y el descargo se ponderaron y sostienen la medida propuesta.",
                jti.toString(),
                como(responsable)));

        assertThat(vista.expediente().id()).isEqualTo(id);
        assertThat(consumidas(jti)).isEqualTo(1);
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(estado -> {
            siembra.execute("SET LOCAL ROLE svc_identidad");
            return acto.get();
        });
    }

    private static int consumidas(UUID jti) {
        return (Integer) siembra.fetchValue(
                "SELECT count(*)::int FROM identidad.evidencia_step_up_consumida WHERE jti = ?", jti);
    }
}
