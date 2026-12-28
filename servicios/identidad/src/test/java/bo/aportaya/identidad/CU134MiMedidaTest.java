package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.AvisoDeAcceso;
import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante.MiMedida;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-134 · lo que la persona ve de la medida sobre su cuenta, con {@code svc_identidad} y su propia sesion. */
class CU134MiMedidaTest extends EscenarioDeCU134 {

    private static Optional<MiMedida> laDe(UUID persona) {
        var fuente = ComoElServicio.conRol("svc_identidad");
        var consulta = new CU134ConsultarParticipante(
                new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES)),
                new ParticipantesRepositorio(),
                new MedidasDeCuentaRepositorio(),
                (actor, evidencia, acto, recurso) -> false,
                Reloj.delSistema(),
                new AvisoDeAcceso(new Outbox("identidad"), new SimpleMeterRegistry()),
                120,
                30);
        var ctx = ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        return new TransactionTemplate(new DataSourceTransactionManager(fuente)).execute(t -> consulta.laMia(ctx));
    }

    private static UUID propuesta(UUID analista, UUID sobre, String causal, boolean cautelar) {
        return proponer(analista, sobre, causal, "SUSPENSION_TEMPORAL", cautelar).expediente().id();
    }

    private static void avisar(UUID expediente, UUID analista) {
        transaccion.execute(e -> medidas.notificar(expediente, OffsetDateTime.now(), como(analista)));
    }

    private static void contestar(UUID expediente, UUID titular) {
        transaccion.execute(
                e -> medidas.descargo(expediente, "Presento mis comprobantes de pago.", List.of(), como(titular)));
    }

    @Test
    @DisplayName(
            "Dada una cuenta suspendida con el plazo de descargo abierto · Cuando la persona consulta su medida · Entonces ve la causal, el estado y hasta cuándo puede contestar, y nunca el motivo ni quién lo decidió")
    void suspendida() {
        UUID analista = persona();
        UUID ana = persona();
        UUID expediente = propuesta(analista, ana, "FRAUDE_CON_EVIDENCIA", true);
        avisar(expediente, analista);

        var antes = laDe(ana).orElseThrow();
        assertThat(antes.expediente().id()).isEqualTo(expediente);
        assertThat(antes.expediente().causal()).isEqualTo("FRAUDE_CON_EVIDENCIA");
        assertThat(antes.expediente().estado()).isEqualTo("EN_DESCARGO");
        assertThat(antes.expediente().fechaLimiteDescargo()).isAfter(OffsetDateTime.now());
        assertThat(antes.descargoPresentado()).isFalse();
        assertThat(laDe(persona())).as("otra persona no ve nada").isEmpty();

        contestar(expediente, ana);
        assertThat(laDe(ana).orElseThrow().descargoPresentado()).isTrue();
        decidir(persona(), expediente, "CONFIRMADA");
        assertThat(laDe(ana).orElseThrow().expediente().fechaLimiteApelacion()).isAfter(OffsetDateTime.now());
    }

    @Test
    @DisplayName(
            "Dada una cuenta frenada por algo que no se le puede contar · Cuando la persona consulta su medida · Entonces la respuesta es la misma que si no tuviera ninguna")
    void loQueNoSeCuenta() {
        UUID porOtraCosa = persona();
        dsl.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", porOtraCosa);
        assertThat(laDe(porOtraCosa)).isEmpty();
        assertThat(laDe(persona())).isEmpty();
    }

    @Test
    @DisplayName("rechaza · una propuesta que todavia no se le aviso no aparece, y una cerrada deja de aparecer")
    void niAntesNiDespues() {
        UUID analista = persona();
        UUID ana = persona();
        UUID expediente = propuesta(analista, ana, "ABUSO_CONTRA_PARTICIPANTES", false);
        assertThat(laDe(ana)).as("propuesta sin avisar").isEmpty();
        avisar(expediente, analista);
        assertThat(laDe(ana)).as("avisada, aunque la cuenta siga activa").isPresent();
        contestar(expediente, ana);
        decidir(persona(), expediente, "DESESTIMADA");
        assertThat(laDe(ana)).as("cerrada").isEmpty();
    }

    @Test
    @DisplayName("fuera de orden · con un expediente abierto no se abre otro, y la persona sigue viendo el que frena")
    void elQueFrena() {
        UUID analista = persona();
        UUID ana = persona();
        UUID frena = propuesta(analista, ana, "FRAUDE_CON_EVIDENCIA", true);
        assertThatThrownBy(() -> propuesta(analista, ana, "ABUSO_CONTRA_PARTICIPANTES", false))
                .hasMessageContaining("Ya hay un expediente abierto");
        assertThat(laDe(ana).orElseThrow().expediente().id()).isEqualTo(frena);
    }
}
