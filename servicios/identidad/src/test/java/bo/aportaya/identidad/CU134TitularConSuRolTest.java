package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida.Vista;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-134 (regla 91.4) · la titular se defiende con SU rol: {@code svc_identidad} y {@code PARTICIPANTE}, como en produccion. Las
 * demas pruebas del caso entran con el rol del personal, y la politica de fila los trata distinto.
 */
class CU134TitularConSuRolTest extends EscenarioDeCU134 {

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

    private static Optional<Vista> leer(UUID expediente, UUID quien) {
        return servicio.execute(e -> reales.consultar(expediente, titular(quien), "10.0.0.1"));
    }

    private static UUID propuesta(UUID sobre, UUID analista, boolean cautelar) {
        return proponer(analista, sobre, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", cautelar)
                .expediente()
                .id();
    }

    @Test
    @DisplayName("rls · la titular consulta, presenta su descargo y apela, y nunca recibe las notas internas")
    void laTitular() {
        UUID analista = persona();
        UUID ana = persona();
        UUID id = propuesta(ana, analista, true);
        transaccion.execute(e -> medidas.notificar(id, OffsetDateTime.now(), como(analista)));

        Vista leida = leer(id, ana).orElseThrow();
        assertThat(leida.expediente().causal()).isEqualTo("FRAUDE_CON_EVIDENCIA");
        assertThat(leida.expediente().fechaLimiteDescargo()).isAfter(OffsetDateTime.now());
        Vista contestada = servicio.execute(
                e -> reales.descargo(id, "Presento mis comprobantes de pago.", List.of(), titular(ana)));
        decidir(persona(), id, "CONFIRMADA");
        Vista decidida = leer(id, ana).orElseThrow();
        Vista apelada = servicio.execute(e -> reales.apelar(id, "Esos retiros los hice yo.", titular(ana)));
        assertThat(apelada.expediente().estado()).isEqualTo("EN_APELACION");

        for (Vista v : List.of(leida, contestada, decidida, apelada)) {
            assertThat(v.expediente().motivo()).isNull();
            assertThat(v.expediente().fundamentoDecision()).isNull();
            assertThat(v.expediente().propuestaPor()).isNull();
            assertThat(v.expediente().decididaPor()).isNull();
            assertThat(v.lineaDeTiempo()).isNotEmpty().allSatisfy(h -> assertThat(h.motivo())
                    .isNull());
        }
    }

    @Test
    @DisplayName("rls · otra persona no consulta, no contesta ni apela lo ajeno, y no cambia nada")
    void otraPersona() {
        UUID analista = persona();
        UUID ana = persona();
        UUID eva = persona();
        UUID id = propuesta(ana, analista, true);
        transaccion.execute(e -> medidas.notificar(id, OffsetDateTime.now(), como(analista)));
        assertThat(leer(id, eva)).isEmpty();
        assertThatThrownBy(
                        () -> servicio.execute(e -> reales.descargo(id, "Contesto por otra", List.of(), titular(eva))))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> servicio.execute(e -> reales.apelar(id, "Apelo por otra", titular(eva))))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(dsl.fetchValue(
                        "SELECT count(*)::int FROM identidad.evidencia_medida_cuenta WHERE expediente_medida_cuenta_id = ? AND tipo = 'DESCARGO'",
                        id))
                .isEqualTo(0);
        assertThat(dsl.fetchValue("SELECT estado FROM identidad.expediente_medida_cuenta WHERE id = ?", id))
                .isEqualTo("EN_DESCARGO");
    }

    @Test
    @DisplayName("rechaza · una medida propuesta que no se le aviso no existe para ella, igual que una inventada")
    void sinAvisar() {
        UUID ana = persona();
        UUID id = propuesta(ana, persona(), false);
        for (UUID cual : List.of(id, UUID.randomUUID())) {
            assertThat(leer(cual, ana)).isEmpty();
            assertThatThrownBy(() -> servicio.execute(e -> reales.descargo(cual, "Sin aviso", List.of(), titular(ana))))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU134-10"));
        }
    }
}
