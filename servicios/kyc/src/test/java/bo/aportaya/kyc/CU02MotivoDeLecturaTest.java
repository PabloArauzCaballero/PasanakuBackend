package bo.aportaya.kyc;

import static bo.aportaya.kyc.CU02RevisionTest.IP;
import static bo.aportaya.kyc.ExpedientesDePrueba.clave;
import static bo.aportaya.kyc.ExpedientesDePrueba.contexto;
import static bo.aportaya.kyc.ExpedientesDePrueba.expediente;
import static bo.aportaya.kyc.ExpedientesDePrueba.persona;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import bo.aportaya.kyc.dominio.MotivoDeLectura;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** AP-CU01-14 · para que se abre una foto: con {@code svc_kyc} y la bitacora de lectura real. */
class CU02MotivoDeLecturaTest {

    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_kyc");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        ExpedientesDePrueba.usar(dslFixtura);
    }

    @Test
    @DisplayName(
            "rechaza decir «revision del alta» en un expediente resuelto; con el motivo cierto se abre y queda escrito")
    void elMotivoDeLecturaTieneQueSerCierto() {
        UUID usuario = new TitularesEnMemoria().conocido(persona(), "Ana", "Quispe");
        UUID verificacion = expediente(usuario, "APROBADA", true);
        String anverso = clave(usuario, "anverso");
        dslFixtura.execute("UPDATE kyc.documento_identidad SET url_anverso = ? WHERE usuario_id = ?", anverso, usuario);
        var caso =
                CU02RevisionTest.caso(dsl, new TitularesEnMemoria(), mock(AlmacenDeArchivos.class), Reloj.delSistema());
        ContextoSesion contexto = contexto(persona());

        assertThatThrownBy(() -> transaccion.execute(
                        e -> caso.foto(verificacion, "ANVERSO", MotivoDeLectura.REVISION_DEL_ALTA, IP, contexto)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-14"));
        assertThat(motivosDeLectura(contexto)).isEmpty();

        transaccion.execute(e -> caso.foto(verificacion, "ANVERSO", MotivoDeLectura.RECLAMO_DEL_TITULAR, IP, contexto));
        assertThat(motivosDeLectura(contexto)).singleElement().asString().endsWith("Motivo: RECLAMO_DEL_TITULAR");
    }

    private static java.util.List<String> motivosDeLectura(ContextoSesion quien) {
        return dslFixtura
                .fetch(
                        "SELECT justificacion FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                        quien.usuarioId())
                .getValues(0, String.class);
    }
}
