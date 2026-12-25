package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.kyc.dominio.AprobadaVigente;
import bo.aportaya.kyc.infraestructura.RegistroDeAccesoRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Quien esta aprobado y vigente HOY, contra PostgreSQL real y con el rol real del servicio ({@code svc_kyc}). Es lo que
 * identidad pregunta antes de activar una cuenta que quedo en revision: lo que aca se cuela, se activa.
 */
class CUAprobadasVigentesTest {

    private static final Reloj RELOJ = Reloj.delSistema();
    private static final LocalDate HOY = RELOJ.hoy();

    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;
    private static LecturasDelExpediente lecturas;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_kyc");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        lecturas = new LecturasDelExpediente(
                new RevisionRepositorio(),
                new RegistroRepositorio(),
                new RegistroDeAccesoRepositorio(),
                new Datos(dsl),
                RELOJ);
    }

    private static UUID verificacion(UUID usuario, String nivel, String estado, int haceDias, LocalDate vigenteHasta) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO kyc.verificacion_kyc
                    (id, usuario_id, nivel_solicitado, estado, proveedor, iniciada_en, revisada_por, vigente_hasta)
                VALUES (?, ?, ?, ?, 'simulador', now() - make_interval(days => ?), ?, ?::date)
                """,
                id,
                usuario,
                nivel,
                estado,
                haceDias,
                UUID.randomUUID(),
                vigenteHasta);
        return id;
    }

    private static void documento(UUID usuario, String estado, LocalDate vence) {
        dslFixtura.execute(
                """
                INSERT INTO kyc.documento_identidad
                    (usuario_id, tipo, numero_cifrado, version_llave, hash_numero, lugar_expedicion, pais_emision,
                     fecha_expiracion, estado)
                VALUES (?, 'CI', 'cifrado:prueba', 1, ?, 'LP', 'BO', ?::date, ?)
                """,
                usuario,
                (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", ""),
                vence,
                estado);
    }

    private static UUID aprobada(LocalDate venceElDocumento) {
        UUID usuario = UUID.randomUUID();
        verificacion(usuario, "INTERMEDIO", "APROBADA", 10, null);
        documento(usuario, "APROBADA", venceElDocumento);
        return usuario;
    }

    private static List<AprobadaVigente> consultar(UUID... usuarios) {
        var ctx = ContextoSesion.de(
                UUID.randomUUID(),
                "SERVICIO_IDENTIDAD",
                new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> lecturas.aprobadasVigentes(List.of(usuarios), ctx));
    }

    @Test
    @DisplayName(
            "correcto: vuelve la aprobada con su verificacion, y AVANZADO sale como COMPLETO; la no pedida no sale")
    void aprobadaVigente() {
        UUID usuario = UUID.randomUUID();
        UUID id = verificacion(usuario, "AVANZADO", "APROBADA", 3, null);
        documento(usuario, "APROBADA", HOY.plusYears(2));
        aprobada(HOY.plusYears(2));

        assertThat(consultar(usuario)).singleElement().satisfies(a -> {
            assertThat(a.usuarioId()).isEqualTo(usuario);
            assertThat(a.verificacionId()).isEqualTo(id);
            assertThat(a.nivelOtorgado()).isEqualTo("COMPLETO");
            assertThat(a.revisadaPor()).isNotNull();
        });
    }

    @Test
    @DisplayName("limite: el documento que vence hoy todavia vale; el que vencio ayer y el que no tiene fecha, no")
    void vencimientoDelDocumento() {
        UUID hoy = aprobada(HOY);
        UUID ayer = aprobada(HOY.minusDays(1));
        UUID sinFecha = aprobada(null);

        assertThat(consultar(hoy, ayer, sinFecha))
                .extracting(AprobadaVigente::usuarioId)
                .containsExactly(hoy);
    }

    @Test
    @DisplayName("rechaza: manda la ULTIMA verificacion; una rechazada, vencida o reabierta despues deja afuera")
    void mandaLaUltima() {
        for (String despues : List.of("RECHAZADA", "VENCIDA", "EN_REVISION", "PENDIENTE")) {
            UUID usuario = aprobada(HOY.plusYears(1));
            verificacion(usuario, "INTERMEDIO", despues, 1, null);

            assertThat(consultar(usuario)).as(despues).isEmpty();
        }
    }

    @Test
    @DisplayName("rechaza: una aprobacion que dejo de regir, o un documento que ya no esta aprobado, no alcanza")
    void aprobacionQueDejoDeRegir() {
        UUID caduca = UUID.randomUUID();
        verificacion(caduca, "BASICO", "APROBADA", 5, HOY.minusDays(1));
        documento(caduca, "APROBADA", HOY.plusYears(1));
        UUID documentoRechazado = UUID.randomUUID();
        verificacion(documentoRechazado, "BASICO", "APROBADA", 5, null);
        documento(documentoRechazado, "RECHAZADA", HOY.plusYears(1));

        assertThat(consultar(caduca, documentoRechazado, UUID.randomUUID())).isEmpty();
    }
}
