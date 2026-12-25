package bo.aportaya.kyc;

import static bo.aportaya.kyc.ExpedientesDePrueba.avisos;
import static bo.aportaya.kyc.ExpedientesDePrueba.expediente;
import static bo.aportaya.kyc.ExpedientesDePrueba.expedienteCompleto;
import static bo.aportaya.kyc.ExpedientesDePrueba.persona;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import bo.aportaya.kyc.aplicacion.CU02RevisarExpediente;
import bo.aportaya.kyc.aplicacion.VerificacionAutomatica;
import bo.aportaya.kyc.aplicacion.VerificacionAutomatica.Destino;
import bo.aportaya.kyc.dominio.puertos.VerificadorDeIdentidad;
import bo.aportaya.kyc.dominio.puertos.VerificadorDeIdentidad.Veredicto;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import java.util.function.Function;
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
 * H3.S5.M1 · la verificacion automatica contra PostgreSQL real, con un DOBLE del proveedor (todavia no hay uno
 * contratado; regla 65): el doble cumple {@link VerificadorDeIdentidad} en sus tres niveles — correcto (claro), limite
 * (dudoso, PEP, expediente incompleto o vencido, mismo expediente dos veces) e invalido (el proveedor falla). Lo que
 * queda sin verificar es el adaptador real, cuando exista.
 */
class CUVerificacionAutomaticaTest {

    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;
    private static CU02RevisarExpediente revision;
    private static RevisionRepositorio revisiones;
    private static Datos datos;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_kyc");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        ExpedientesDePrueba.usar(dslFixtura);
        datos = new Datos(dsl);
        revisiones = new RevisionRepositorio();
        revision =
                CU02RevisionTest.caso(dsl, new TitularesEnMemoria(), mock(AlmacenDeArchivos.class), Reloj.delSistema());
    }

    private static VerificacionAutomatica con(Function<UUID, Veredicto> doble) {
        VerificadorDeIdentidad verificador = s -> doble.apply(s.verificacionId());
        return new VerificacionAutomatica(
                verificador, revision, revisiones, datos, new Outbox("kyc"), transaccion, Reloj.delSistema());
    }

    private static String estado(UUID verificacion) {
        return String.valueOf(dslFixtura
                .fetchOne("SELECT estado FROM kyc.verificacion_kyc WHERE id = ?", verificacion)
                .get(0));
    }

    private static Destino intentar(VerificacionAutomatica v, UUID usuario) {
        return v.alCompletarse(usuario, UUID.randomUUID().toString());
    }

    @Test
    @DisplayName("Correcto · un KYC claro y sin PEP se aprueba sin persona, con el aviso a identidad, una sola vez")
    void claroSeApruebaSolo() {
        UUID usuario = persona();
        UUID verificacion = expedienteCompleto(usuario, "2030-01-01");
        var v = con(id -> Veredicto.claro("REF-1"));

        assertThat(intentar(v, usuario)).isEqualTo(Destino.APROBADA_AUTOMATICAMENTE);

        assertThat(estado(verificacion)).isEqualTo("APROBADA");
        assertThat(avisos("kyc.verificacion_resuelta", verificacion)).isEqualTo(1);
        // Reintento: ya no espera decision, no hay segundo aviso.
        assertThat(intentar(v, usuario)).isEqualTo(Destino.SIN_ACCION);
        assertThat(avisos("kyc.verificacion_resuelta", verificacion)).isEqualTo(1);
    }

    @Test
    @DisplayName("Limite · un veredicto dudoso va a la bandeja: sigue esperando a una persona y no se rechaza")
    void dudosoVaALaBandeja() {
        UUID usuario = persona();
        UUID verificacion = expedienteCompleto(usuario, "2030-01-01");

        assertThat(intentar(con(id -> Veredicto.dudoso("REF-2")), usuario)).isEqualTo(Destino.BANDEJA_POR_EXCEPCION);

        assertThat(estado(verificacion)).isEqualTo("EN_REVISION");
        assertThat(avisos("kyc.verificacion_resuelta", verificacion)).isZero();
    }

    @Test
    @DisplayName("Limite · un PEP aunque sea claro va a la bandeja y avisa a Cumplimiento por el outbox, sin aprobar")
    void pepVaACumplimiento() {
        UUID usuario = persona();
        UUID verificacion = expedienteCompleto(usuario, "2030-01-01");

        assertThat(intentar(con(id -> Veredicto.claroPeroPep("REF-3")), usuario))
                .isEqualTo(Destino.BANDEJA_POR_PEP);

        assertThat(estado(verificacion)).isEqualTo("EN_REVISION");
        assertThat(avisos(VerificacionAutomatica.EVENTO_A_CUMPLIMIENTO, verificacion))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Limite · un veredicto dudoso con indicio de PEP va a la bandeja y Cumplimiento se entera, marcado sin confirmar")
    void dudosoYQuizasPep() {
        UUID usuario = persona();
        UUID verificacion = expedienteCompleto(usuario, "2030-01-01");

        assertThat(intentar(con(id -> Veredicto.dudosoYQuizasPep("REF-4")), usuario))
                .isEqualTo(Destino.BANDEJA_POR_EXCEPCION);

        assertThat(estado(verificacion)).isEqualTo("EN_REVISION");
        assertThat(dsl.fetchValue(
                        "SELECT string_agg(payload->>'motivo', ',') FROM kyc.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        VerificacionAutomatica.EVENTO_A_CUMPLIMIENTO,
                        verificacion))
                .isEqualTo("PEP_SIN_CONFIRMAR");
    }

    @Test
    @DisplayName("Limite · un expediente incompleto no se aprueba aunque el proveedor diga claro, ni se consulta")
    void incompletoNoSeAprueba() {
        UUID usuario = persona();
        UUID verificacion = expediente(usuario, "EN_REVISION", true);
        int[] llamadas = {0};

        var destino = intentar(
                con(id -> {
                    llamadas[0]++;
                    return Veredicto.claro("REF-4");
                }),
                usuario);

        assertThat(destino).isEqualTo(Destino.BANDEJA_POR_EXCEPCION);
        assertThat(estado(verificacion)).isEqualTo("EN_REVISION");
        assertThat(llamadas[0]).isZero();
    }

    @Test
    @DisplayName("Limite · un documento vencido no se aprueba solo aunque el proveedor diga claro")
    void vencidoNoSeAprueba() {
        UUID usuario = persona();
        UUID verificacion = expedienteCompleto(usuario, "2020-01-01");

        assertThat(intentar(con(id -> Veredicto.claro("REF-5")), usuario)).isEqualTo(Destino.BANDEJA_POR_EXCEPCION);

        assertThat(estado(verificacion)).isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName("Invalido · si el proveedor falla o devuelve nulo, queda en la bandeja: ni se aprueba ni se rechaza")
    void proveedorCaidoOIlegible() {
        UUID caido = persona();
        UUID vCaido = expedienteCompleto(caido, "2030-01-01");
        UUID ilegible = persona();
        UUID vIlegible = expedienteCompleto(ilegible, "2030-01-01");

        assertThat(intentar(
                        con(id -> {
                            throw new IllegalStateException("tiempo de espera agotado");
                        }),
                        caido))
                .isEqualTo(Destino.BANDEJA_POR_FALLO_DEL_PROVEEDOR);
        assertThat(intentar(con(id -> null), ilegible)).isEqualTo(Destino.BANDEJA_POR_EXCEPCION);

        assertThat(estado(vCaido)).isEqualTo("EN_REVISION");
        assertThat(estado(vIlegible)).isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName("Limite · sin verificacion abierta no hace nada")
    void sinVerificacionAbierta() {
        assertThat(intentar(con(id -> Veredicto.claro("REF-6")), persona())).isEqualTo(Destino.SIN_ACCION);
    }
}
