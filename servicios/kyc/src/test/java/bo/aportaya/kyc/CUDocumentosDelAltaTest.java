package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.aplicacion.AperturaDelExpediente;
import bo.aportaya.kyc.aplicacion.AvisoDeVerificacionIniciada;
import bo.aportaya.kyc.aplicacion.DocumentosDelAlta;
import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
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
 * H4.S3.M4 (AMB-F11) · las dos operaciones internas que identidad usa durante el alta CU-01, contra PostgreSQL real:
 * si un documento esta libre y guardar el documento del alta. Los tres niveles: correcto (201 y un aviso), limite (el
 * reintento de la misma persona con el mismo documento devuelve la misma verificacion sin escribir nada; la cuenta que
 * se retoma no choca con su propio documento) e invalido (el documento de otra persona es AP-CU01-03; otro documento
 * para quien ya tiene expediente es AP-CU01-12).
 */
class CUDocumentosDelAltaTest {

    private static final String PIMIENTA = "pimienta-de-prueba";
    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;
    private static DocumentosDelAlta documentos;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_kyc");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        var registros = new RegistroRepositorio();
        documentos = new DocumentosDelAlta(
                new Datos(dsl),
                registros,
                new AperturaDelExpediente(registros, new AvisoDeVerificacionIniciada(new Outbox("kyc"))),
                Reloj.delSistema());
        ExpedientesDePrueba.usar(dslFixtura);
    }

    private static DocumentoDeIdentidad carnet(String numero) {
        return DocumentoDeIdentidad.de(
                DocumentoDeIdentidad.Tipo.CI,
                numero,
                PIMIENTA,
                "BO",
                "LP",
                LocalDate.now().plusYears(4));
    }

    private static String numero() {
        return String.valueOf(10_000_000 + (Math.abs(UUID.randomUUID().hashCode()) % 80_000_000));
    }

    private static DocumentosDelAlta.Registro registrar(UUID usuario, DocumentoDeIdentidad documento) {
        return transaccion.execute(e -> documentos.registrar(
                usuario,
                documento,
                "cifrado:" + documento.hashNumero(),
                UUID.randomUUID().toString()));
    }

    private static boolean disponible(DocumentoDeIdentidad documento, UUID excepto) {
        return Boolean.TRUE.equals(transaccion.execute(e -> documentos.disponible(
                documento.hashNumero(),
                documento.lugarExpedicion(),
                excepto,
                UUID.randomUUID().toString())));
    }

    private static long filas(String tabla, UUID usuario) {
        return dslFixtura.fetchCount(
                DSL.table(DSL.name("kyc", tabla)),
                DSL.field(DSL.name("usuario_id"), UUID.class).eq(usuario));
    }

    /** Un repositorio suelto, con la sesion del portal de riesgo: sin sesion la politica de fila no deja ver nada. */
    private static <T> T comoOperador(java.util.function.Function<DSLContext, T> consulta) {
        var operador = ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> new Datos(dsl).conContexto(operador, consulta));
    }

    @Test
    @DisplayName(
            "correcto: el documento del alta abre UNA verificacion BASICO EN_REVISION, con su aviso, tal como llego")
    void registraElDocumentoDelAlta() {
        UUID usuario = UUID.randomUUID();
        var documento = carnet(numero());

        var registro = registrar(usuario, documento);

        assertThat(registro.creado()).isTrue();
        var fila = dslFixtura.fetchOne(
                """
                SELECT d.estado AS documento, d.version_llave, d.numero_cifrado, v.estado, v.nivel_solicitado
                  FROM kyc.verificacion_kyc v JOIN kyc.documento_identidad d ON d.id = v.documento_id
                 WHERE v.id = ?
                """,
                registro.verificacionId());
        assertThat(fila.get("documento", String.class)).isEqualTo("EN_REVISION");
        assertThat(fila.get("version_llave", Short.class)).isEqualTo((short) 1);
        assertThat(fila.get("numero_cifrado", String.class)).isEqualTo("cifrado:" + documento.hashNumero());
        assertThat(fila.get("estado", String.class)).isEqualTo("EN_REVISION");
        assertThat(fila.get("nivel_solicitado", String.class)).isEqualTo("BASICO");
        assertThat(ExpedientesDePrueba.avisos(AvisoDeVerificacionIniciada.TIPO, registro.verificacionId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: el reintento con el mismo documento devuelve la misma verificacion y no escribe nada nuevo")
    void reintentoEsIdempotente() {
        UUID usuario = UUID.randomUUID();
        var documento = carnet(numero());
        var primero = registrar(usuario, documento);

        var segundo = registrar(usuario, documento);

        assertThat(segundo.creado()).isFalse();
        assertThat(segundo.verificacionId()).isEqualTo(primero.verificacionId());
        assertThat(filas("documento_identidad", usuario)).isEqualTo(1);
        assertThat(filas("verificacion_kyc", usuario)).isEqualTo(1);
        assertThat(ExpedientesDePrueba.avisos(AvisoDeVerificacionIniciada.TIPO, primero.verificacionId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("invalido: el documento de OTRA persona es AP-CU01-03 campo documento y no se escribe nada")
    void documentoDeOtraPersona() {
        var documento = carnet(numero());
        registrar(UUID.randomUUID(), documento);
        UUID otra = UUID.randomUUID();

        assertThatThrownBy(() -> registrar(otra, documento)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
            assertThat(e.codigo().valor()).isEqualTo("AP-CU01-03");
            assertThat(e.detalle()).containsEntry("campo", "documento");
        });
        assertThat(filas("documento_identidad", otra)).isZero();
        assertThat(filas("verificacion_kyc", otra)).isZero();
    }

    @Test
    @DisplayName("invalido: quien ya tiene expediente no abre otro con un documento distinto (AP-CU01-12)")
    void otroDocumentoParaQuienYaTieneExpediente() {
        UUID usuario = UUID.randomUUID();
        registrar(usuario, carnet(numero()));

        assertThatThrownBy(() -> registrar(usuario, carnet(numero())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-12"));
        assertThat(filas("documento_identidad", usuario)).isEqualTo(1);
    }

    /**
     * El indice UNIQUE es la ultima palabra (AMB-F2): con la pregunta previa pasada por alto —un documento sembrado sin
     * pasar por la aplicacion—, el {@code ON CONFLICT} igual rechaza el segundo. NULLS NOT DISTINCT: un pasaporte sin
     * lugar tambien es unico.
     */
    @Test
    @DisplayName("invalido: el indice UNIQUE rechaza el duplicado aunque el lugar sea nulo (pasaporte)")
    void indiceUnicoConLugarNulo() {
        var pasaporte = DocumentoDeIdentidad.de(
                DocumentoDeIdentidad.Tipo.PASAPORTE,
                "P" + numero(),
                PIMIENTA,
                "BO",
                null,
                LocalDate.now().plusYears(4));
        assertThat(registrar(UUID.randomUUID(), pasaporte).creado()).isTrue();

        var registros = new RegistroRepositorio();
        var segundo = comoOperador(contexto -> registros.guardarDocumento(
                contexto, UUID.randomUUID(), pasaporte, "cifrado:" + pasaporte.hashNumero()));

        assertThat(segundo).isEmpty();
    }

    @Test
    @DisplayName("disponibilidad: libre, ocupado por otro, y la cuenta que se retoma no choca con su propio documento")
    void disponibilidad() {
        var documento = carnet(numero());
        assertThat(disponible(documento, null)).isTrue();
        UUID duena = UUID.randomUUID();
        registrar(duena, documento);

        assertThat(disponible(documento, null)).isFalse();
        assertThat(disponible(documento, UUID.randomUUID())).isFalse();
        assertThat(disponible(documento, duena)).isTrue();
    }

    @Test
    @DisplayName("F1.L4.M13 · disponibilidad con titular: el ocupado dice quien lo tiene, el libre y el propio no")
    void disponibilidadConTitular() {
        var documento = carnet(numero());
        UUID duena = UUID.randomUUID();
        var libre = transaccion.execute(e -> documentos.disponibilidad(
                documento.hashNumero(),
                documento.lugarExpedicion(),
                null,
                UUID.randomUUID().toString()));
        assertThat(libre.libre()).isTrue();
        assertThat(libre.titularId()).isNull();
        registrar(duena, documento);

        var ocupado = transaccion.execute(e -> documentos.disponibilidad(
                documento.hashNumero(),
                documento.lugarExpedicion(),
                null,
                UUID.randomUUID().toString()));
        assertThat(ocupado.libre()).isFalse();
        assertThat(ocupado.titularId()).isEqualTo(duena);
        var propio = transaccion.execute(e -> documentos.disponibilidad(
                documento.hashNumero(),
                documento.lugarExpedicion(),
                duena,
                UUID.randomUUID().toString()));
        assertThat(propio.libre()).isTrue();
        assertThat(propio.titularId()).isNull();
    }
}
