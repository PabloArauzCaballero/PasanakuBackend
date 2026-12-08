package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.kyc.aplicacion.VerificarTitularidad;
import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.infraestructura.RegistroDeAccesoRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Carril I (quinta vuelta) · CU-18 → CU-01: {@code VerificarTitularidad} contra PostgreSQL real y con el ROL REAL del
 * servicio ({@code svc_kyc}, que SI pasa por la politica de fila: el dueno de la base la saltearia y la prueba mentiria).
 *
 * <p>H4.S3.M4 (AMB-F3, AMB-F10): se mudo de identidad. El hash del documento lo lee kyc; el nombre lo da identidad por
 * su API, aca el doble {@link TitularesEnMemoria} en sus tres niveles: titular conocido (correcto), titular que
 * identidad no conoce (limite: «no coincide») e identidad caida (invalido: AP-CU01-13). Ademas: si el documento no
 * coincide, a identidad no se le pregunta nada.
 */
class CUVerificarTitularidadTest {

    private static final String PIMIENTA = "pimienta-de-prueba-no-es-la-de-produccion";

    private static DSLContext dsl;

    /** La cuenta que porta la credencial de servicio de entregas: quien pregunta queda en la bitacora (H4.S3.M5). */
    private static UUID cuentaDeServicio;

    private static TransactionTemplate transaccion;

    private final TitularesEnMemoria titulares = new TitularesEnMemoria();
    private final VerificarTitularidad verificar = new VerificarTitularidad(
            new LecturasDelExpediente(
                    new RevisionRepositorio(),
                    new RegistroRepositorio(),
                    new RegistroDeAccesoRepositorio(),
                    new Datos(dsl),
                    Reloj.delSistema()),
            titulares,
            PIMIENTA);

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        ExpedientesDePrueba.usar(dsl);
        cuentaDeServicio = ExpedientesDePrueba.persona();
    }

    private UUID titularConDocumento(String documento) {
        UUID usuario = titulares.conocido(ExpedientesDePrueba.persona(), "Ana", "Quispe");
        dsl.execute(
                """
                INSERT INTO kyc.documento_identidad
                    (id, usuario_id, tipo, numero_cifrado, version_llave, hash_numero, pais_emision, estado)
                VALUES (gen_random_uuid(), ?, 'CI', 'cifrado-de-prueba', 1, ?, 'BO', 'APROBADA')
                """,
                usuario,
                DocumentoDeIdentidad.hashDeNumero(documento, PIMIENTA));
        return usuario;
    }

    /** Quien pregunta es un servicio, no el titular ni backoffice: la politica de fila NO le abre la fila. */
    private boolean comoServicio(UUID usuario, String nombre, String documento) {
        var ctx = ContextoSesion.de(
                cuentaDeServicio,
                // H4.S3.M5: el reclamo `rol` REAL de la credencial de servicio de entregas. La cuenta de servicio entra
                // por /sesiones y su rol SERVICIO_ENTREGAS es de ambito GLOBAL, asi que identidad la emite como
                // operador: rol=BACKOFFICE (SesionesController#ROL_DE_OPERADOR); SERVICIO_ENTREGAS viaja en los
                // permisos, que es lo que mira la guardia. Con un `rol` que identidad no emite, la politica de fila
                // de la bitacora de lectura (comun.registro_acceso_datos) rechazaria el rastro que la lectura exige.
                "BACKOFFICE",
                new Traza(UUID.randomUUID().toString()));
        // En produccion la lectura del hash es su propia transaccion; aca la abre la prueba para fijar el rol REAL
        // del servicio antes de leer (el doble de identidad no toca la base).
        return Boolean.TRUE.equals(transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_kyc");
            return verificar.coincide(usuario, nombre, documento, "192.0.2.20", ctx, null);
        }));
    }

    @Test
    @DisplayName(
            "correcto: nombre y documento del titular (sin tildes ni mayusculas) coinciden aunque pregunte un servicio"
                    + " por OTRA persona")
    void coincideElTitular() {
        UUID titular = titularConDocumento("7654321");

        assertThat(comoServicio(titular, "ANA  quispe", "7654321")).isTrue();
    }

    @Test
    @DisplayName("rechaza: otro nombre, otro documento, un usuario sin documento y un usuario inexistente NO coinciden")
    void rechazaLoQueNoCoincide() {
        UUID titular = titularConDocumento("7654322");
        UUID sinDocumento = titulares.conocido(UUID.randomUUID(), "Ana", "Quispe");

        assertThat(comoServicio(titular, "Pablo Arauz", "7654322")).isFalse();
        assertThat(comoServicio(titular, "Ana Quispe", "1111111")).isFalse();
        assertThat(comoServicio(sinDocumento, "Ana Quispe", "7654322")).isFalse();
        assertThat(comoServicio(UUID.randomUUID(), "Ana Quispe", "7654322")).isFalse();
    }

    @Test
    @DisplayName("limite: con el documento equivocado no se le pide nada a identidad; titular desconocido NO coincide")
    void soloPreguntaAIdentidadSiElDocumentoCoincide() {
        UUID titular = titularConDocumento("7654323");

        assertThat(comoServicio(titular, "Ana Quispe", "0000000")).isFalse();
        assertThat(titulares.pedidos()).isEmpty();

        UUID huerfano = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO kyc.documento_identidad
                    (id, usuario_id, tipo, numero_cifrado, version_llave, hash_numero, pais_emision, estado)
                VALUES (gen_random_uuid(), ?, 'CI', 'cifrado-de-prueba', 1, ?, 'BO', 'APROBADA')
                """,
                huerfano,
                DocumentoDeIdentidad.hashDeNumero("7654324", PIMIENTA));
        assertThat(comoServicio(huerfano, "Ana Quispe", "7654324")).isFalse();
    }

    @Test
    @DisplayName("invalido: con identidad caida la respuesta es AP-CU01-13, nunca un si")
    void identidadCaidaEsUnErrorDelContrato() {
        UUID titular = titularConDocumento("7654325");
        titulares.caer();

        assertThatThrownBy(() -> comoServicio(titular, "Ana Quispe", "7654325"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-13"));
    }

    private UUID titularConDocumentoEn(String documento, String estado, String fechaExpiracion) {
        UUID usuario = titulares.conocido(ExpedientesDePrueba.persona(), "Ana", "Quispe");
        dsl.execute(
                """
                INSERT INTO kyc.documento_identidad
                    (id, usuario_id, tipo, numero_cifrado, version_llave, hash_numero, pais_emision, estado, fecha_expiracion)
                VALUES (gen_random_uuid(), ?, 'CI', 'cifrado-de-prueba', 1, ?, 'BO', ?, ?::date)
                """,
                usuario,
                DocumentoDeIdentidad.hashDeNumero(documento, PIMIENTA),
                estado,
                fechaExpiracion);
        return usuario;
    }

    @Test
    @DisplayName(
            "F1.L4.M18 · solo un documento APROBADO y vigente coteja; los demas estados dan «no coincide», nunca 500")
    void soloCotejaContraKycAprobadoVigente() {
        assertThat(comoServicio(titularConDocumentoEn("7654330", "APROBADA", null), "Ana Quispe", "7654330"))
                .isTrue();
        assertThat(comoServicio(titularConDocumentoEn("7654331", "APROBADA", "2999-01-01"), "Ana Quispe", "7654331"))
                .isTrue();
        String[] estados = {"PENDIENTE", "EN_REVISION", "RECHAZADA", "VENCIDA", "NO_INICIADA"};
        for (int i = 0; i < estados.length; i++) {
            String documento = "76543" + (40 + i); // el hash del documento es unico: uno por estado
            String estado = estados[i];
            assertThat(comoServicio(titularConDocumentoEn(documento, estado, null), "Ana Quispe", documento))
                    .as(estado)
                    .isFalse();
        }
        assertThat(comoServicio(titularConDocumentoEn("7654333", "APROBADA", "2000-01-01"), "Ana Quispe", "7654333"))
                .as("aprobado pero con documento vencido por fecha")
                .isFalse();
        assertThat(titulares.pedidos())
                .as("sin documento verificado no se consulta a identidad")
                .isEmpty();
    }
}
