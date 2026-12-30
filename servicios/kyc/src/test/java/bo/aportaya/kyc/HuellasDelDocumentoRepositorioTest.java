package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.aplicacion.AperturaDelExpediente;
import bo.aportaya.kyc.aplicacion.AvisoDeVerificacionIniciada;
import bo.aportaya.kyc.aplicacion.CU02IniciarVerificacion;
import bo.aportaya.kyc.aplicacion.CompararDocumentosDeListas;
import bo.aportaya.kyc.aplicacion.CompararDocumentosDeListas.Coincidencia;
import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.infraestructura.HuellasRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroDeAccesoRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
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
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condicion 125 · las huellas quedan al recibir el documento y dicen quien coincide con una lista, sin el numero. Con
 * {@code svc_kyc} y RLS. Datos sinteticos.
 */
class HuellasDelDocumentoRepositorioTest {

    private static final String CLAVE = "clave-sintetica-de-treinta-y-dos-o-mas";
    private static final HuellasDeDocumento HUELLAS = new HuellasDeDocumento(CLAVE);
    private static DSLContext dslFixtura;
    private static Datos datos;
    private static TransactionTemplate transaccion;
    private static CU02IniciarVerificacion iniciar;

    private final UUID servicio = ExpedientesDePrueba.persona();
    private final ContextoSesion sesion = ContextoSesion.de(
            servicio, "SERVICIO_CUMPLIMIENTO", new Traza(UUID.randomUUID().toString()));
    private final CompararDocumentosDeListas comparacion = con(CLAVE);

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_kyc");
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        ExpedientesDePrueba.usar(dslFixtura);
        datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        var registros = new RegistroRepositorio();
        iniciar = new CU02IniciarVerificacion(
                datos,
                registros,
                new AperturaDelExpediente(registros, new AvisoDeVerificacionIniciada(new Outbox("kyc"))),
                Reloj.delSistema());
    }

    private static CompararDocumentosDeListas con(String clave) {
        return new CompararDocumentosDeListas(
                datos, new HuellasRepositorio(), new RegistroDeAccesoRepositorio(), Reloj.delSistema(), clave);
    }

    private static String numero() {
        return String.valueOf(10_000_000 + (Math.abs(UUID.randomUUID().hashCode()) % 80_000_000));
    }

    private static UUID cargar(String numero, String lugar, HuellasDeDocumento huellas) {
        return cargar(ExpedientesDePrueba.persona(), numero, lugar, huellas);
    }

    private static UUID cargar(UUID persona, String numero, String lugar, HuellasDeDocumento huellas) {
        var documento = DocumentoDeIdentidad.de(
                        DocumentoDeIdentidad.Tipo.CI,
                        numero,
                        "pimienta-de-prueba",
                        "BO",
                        lugar,
                        LocalDate.now().plusYears(4))
                .conHuella(huellas, numero);
        transaccion.execute(t -> iniciar.ejecutar(
                persona, documento, "cifrado:x", UUID.randomUUID().toString()));
        return persona;
    }

    private List<Coincidencia> buscar(CompararDocumentosDeListas con, String... deLasListas) {
        var documentos = java.util.Arrays.stream(deLasListas)
                .map(DocumentoNormalizado::de)
                .toList();
        return transaccion.execute(t -> con.coincidencias(documentos, "10.0.0.7", sesion));
    }

    private int rastroDe(UUID persona) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT count(*)::int FROM comun.registro_acceso_datos
                         WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND tipo_dato = 'DOCUMENTO_IDENTIDAD'
                        """,
                        servicio,
                        persona)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName("correcto: dice quien, en que posicion y cuanto coincide, y deja un rastro por persona encontrada")
    void coincide() {
        String numero = numero();
        UUID igual = cargar(numero, "LP", HUELLAS);
        UUID otroLugar = cargar(numero, "SC", HUELLAS);
        UUID nadaQueVer = cargar(numero(), "LP", HUELLAS);

        assertThat(buscar(comparacion, numero() + " CB", numero + "-LP", numero))
                .containsExactlyInAnyOrder(
                        new Coincidencia(1, igual, Comparacion.IGUAL),
                        new Coincidencia(1, otroLugar, Comparacion.MISMO_NUMERO),
                        new Coincidencia(2, igual, Comparacion.MISMO_NUMERO),
                        new Coincidencia(2, otroLugar, Comparacion.MISMO_NUMERO));
        assertThat(rastroDe(igual)).isEqualTo(1);
        assertThat(rastroDe(otroLugar)).isEqualTo(1);
        assertThat(rastroDe(nadaQueVer)).isZero();
    }

    @Test
    @DisplayName("en la base quedan las dos huellas y su clave, nunca el numero")
    void loQueSeGuarda() {
        String numero = numero();
        UUID persona = cargar(numero, "LP", HUELLAS);
        var fila = dslFixtura.fetchOne(
                "SELECT d.*, to_jsonb(d)::text AS todo FROM kyc.documento_identidad d WHERE usuario_id = ?", persona);
        assertThat(fila.get("huella_numero", String.class)).hasSize(64);
        assertThat(fila.get("huella_completa", String.class)).hasSize(64);
        assertThat(fila.get("huella_clave", String.class))
                .isEqualTo(HUELLAS.claveId().orElseThrow());
        assertThat(fila.get("todo", String.class)).doesNotContain(numero);
    }

    @Test
    @DisplayName(
            "limite: sin huella, con otra clave o con el documento rechazado queda sin comparar; al recargarlo, ya no")
    void sinComparar() {
        String numero = numero();
        UUID conHuella = cargar(numero(), "LP", HUELLAS);
        UUID deAntes = cargar(numero, "LP", new HuellasDeDocumento(""));
        UUID otraClave = cargar(numero(), "LP", new HuellasDeDocumento("otra-clave-sintetica-de-treinta-y-dos"));
        UUID rechazada = cargar(numero(), "LP", HUELLAS);
        for (UUID u : List.of(deAntes, rechazada)) {
            dslFixtura.execute("UPDATE kyc.documento_identidad SET estado = 'RECHAZADA' WHERE usuario_id = ?", u);
            dslFixtura.execute("UPDATE kyc.verificacion_kyc SET estado = 'RECHAZADA' WHERE usuario_id = ?", u);
        }
        UUID sinDocumento = ExpedientesDePrueba.persona();
        var todas = List.of(conHuella, deAntes, otraClave, rechazada, sinDocumento);

        assertThat(transaccion.<java.util.Set<UUID>>execute(t -> comparacion.sinComparar(todas, "10.0.0.7", sesion)))
                .containsExactlyInAnyOrder(deAntes, otraClave, rechazada, sinDocumento);
        assertThat(rastroDe(deAntes)).as("queda quien pregunto por ella").isEqualTo(1);
        assertThat(rastroDe(conHuella)).isZero();

        cargar(deAntes, numero, "LP", HUELLAS);
        assertThat(transaccion.<java.util.Set<UUID>>execute(t -> comparacion.sinComparar(todas, "10.0.0.7", sesion)))
                .doesNotContain(deAntes);
        assertThat(buscar(comparacion, numero + " LP"))
                .containsExactly(new Coincidencia(0, deAntes, Comparacion.IGUAL));
    }

    @Test
    @DisplayName("invalido: sin la clave contesta que no puede (AP-CU143-17), nunca que no hay coincidencias")
    void sinClave() {
        var sinClave = con("");
        assertThatThrownBy(() -> buscar(sinClave, "1234567 LP"))
                .isInstanceOfSatisfying(
                        ServicioNoDisponible.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU143-17"));
        assertThatThrownBy(() -> sinClave.sinComparar(List.of(UUID.randomUUID()), "10.0.0.7", sesion))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(buscar(comparacion, " - ")).isEmpty();
    }
}
