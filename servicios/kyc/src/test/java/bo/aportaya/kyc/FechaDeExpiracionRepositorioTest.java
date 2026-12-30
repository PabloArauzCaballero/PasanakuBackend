package bo.aportaya.kyc;

import static bo.aportaya.kyc.ExpedientesDePrueba.expediente;
import static bo.aportaya.kyc.ExpedientesDePrueba.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.infraestructura.FechaDeExpiracionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalDate;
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

/**
 * CU-02 · La fecha de vencimiento del documento solo se completa mientras el expediente sigue abierto
 * (PENDIENTE o EN_REVISION), contra PostgreSQL real. Cubre {@link FechaDeExpiracionRepositorio}.
 *
 * <p>H4.S3.M4: se mudo de identidad sin cambiar ninguna asercion; las tablas son las de {@code kyc}.
 */
class FechaDeExpiracionRepositorioTest {

    private static final LocalDate VENCE = LocalDate.of(2031, 5, 20);

    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;
    private static FechaDeExpiracionRepositorio repositorio;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_kyc");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        repositorio = new FechaDeExpiracionRepositorio();
        ExpedientesDePrueba.usar(dslFixtura);
    }

    private static void actualizar(UUID usuario) {
        comoOperador(contexto -> {
            repositorio.actualizarFechaExpiracion(contexto, usuario, VENCE);
            return null;
        });
    }

    private static LocalDate fechaGuardada(UUID usuario) {
        return dslFixtura
                .fetchOne("SELECT fecha_expiracion FROM kyc.documento_identidad WHERE usuario_id = ?", usuario)
                .get(0, LocalDate.class);
    }

    /** Un repositorio suelto, con la sesion del portal de riesgo: sin sesion la politica de fila no deja ver nada. */
    private static <T> T comoOperador(java.util.function.Function<DSLContext, T> consulta) {
        var operador = ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> new Datos(dsl).conContexto(operador, consulta));
    }

    @Test
    @DisplayName("actualiza · con el expediente PENDIENTE o EN_REVISION la fecha queda en el documento")
    void expedienteAbiertoGuarda() {
        UUID pendiente = usuario();
        expediente(pendiente, "PENDIENTE", true);
        UUID enRevision = usuario();
        expediente(enRevision, "EN_REVISION", true);

        actualizar(pendiente);
        actualizar(enRevision);

        assertThat(fechaGuardada(pendiente)).isEqualTo(VENCE);
        assertThat(fechaGuardada(enRevision)).isEqualTo(VENCE);
    }

    @Test
    @DisplayName("rechaza · un expediente ya decidido (APROBADA o RECHAZADA) no admite cambios")
    void expedienteDecididoRechaza() {
        for (String estado : new String[] {"APROBADA", "RECHAZADA"}) {
            UUID persona = usuario();
            expediente(persona, estado, true);

            assertThatThrownBy(() -> actualizar(persona)).isInstanceOf(ErrorDeNegocio.class);
            assertThat(fechaGuardada(persona)).isNull();
        }
    }

    @Test
    @DisplayName("rechaza · sin expediente abierto, o con expediente pero sin documento cargado")
    void sinExpedienteOSinDocumentoRechaza() {
        UUID sinExpediente = usuario();
        UUID sinDocumento = usuario();
        expediente(sinDocumento, "PENDIENTE", false);

        assertThatThrownBy(() -> actualizar(sinExpediente)).isExactlyInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> actualizar(sinDocumento)).isExactlyInstanceOf(ErrorDeDominio.class);
    }

    @Test
    @DisplayName("limite · al corregir en una recaptura, el documento ya aprobado no se toca")
    void soloElDocumentoEnRevision() {
        UUID persona = usuario();
        expediente(persona, "APROBADA", true);
        dslFixtura.execute("UPDATE kyc.documento_identidad SET estado = 'APROBADA' WHERE usuario_id = ?", persona);
        dslFixtura.execute(
                "UPDATE kyc.verificacion_kyc SET iniciada_en = now() - interval '1 day' WHERE usuario_id = ?", persona);
        expediente(persona, "EN_REVISION", true);

        actualizar(persona);

        assertThat(dslFixtura
                        .fetchOne(
                                """
                                SELECT string_agg(estado || ':' || coalesce(fecha_expiracion::text, '-'), ','
                                                  ORDER BY estado)
                                  FROM kyc.documento_identidad WHERE usuario_id = ?
                                """,
                                persona)
                        .get(0, String.class))
                .isEqualTo("APROBADA:-,EN_REVISION:2031-05-20");
    }
}
