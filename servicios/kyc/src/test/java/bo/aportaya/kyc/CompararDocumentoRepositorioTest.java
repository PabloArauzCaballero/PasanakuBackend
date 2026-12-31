package bo.aportaya.kyc;

import static bo.aportaya.kyc.aplicacion.CompararDocumento.Resultado.DISTINTO;
import static bo.aportaya.kyc.aplicacion.CompararDocumento.Resultado.IGUAL;
import static bo.aportaya.kyc.aplicacion.CompararDocumento.Resultado.MISMO_NUMERO;
import static bo.aportaya.kyc.aplicacion.CompararDocumento.Resultado.SIN_COMPARAR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.aplicacion.AperturaDelExpediente;
import bo.aportaya.kyc.aplicacion.AvisoDeVerificacionIniciada;
import bo.aportaya.kyc.aplicacion.CU02IniciarVerificacion;
import bo.aportaya.kyc.aplicacion.CompararDocumento;
import bo.aportaya.kyc.aplicacion.CompararDocumento.Resultado;
import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.infraestructura.HuellasDeUnaPersonaRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroDeAccesoRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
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

/** Condicion 190 · si un documento declarado es de una persona, con {@code svc_kyc} y RLS. Datos sinteticos. */
class CompararDocumentoRepositorioTest {

    private static final String CLAVE = "clave-sintetica-de-treinta-y-dos-o-mas";
    private static final HuellasDeDocumento HUELLAS = new HuellasDeDocumento(CLAVE);
    private static DSLContext fixtura;
    private static Datos datos;
    private static TransactionTemplate transaccion;
    private static CU02IniciarVerificacion iniciar;

    private final UUID servicio = ExpedientesDePrueba.persona();
    private final ContextoSesion sesion = ContextoSesion.de(
            servicio, "SERVICIO_PUBLICIDAD", new Traza(UUID.randomUUID().toString()));

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_kyc");
        fixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        ExpedientesDePrueba.usar(fixtura);
        datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        var registros = new RegistroRepositorio();
        iniciar = new CU02IniciarVerificacion(
                datos,
                registros,
                new AperturaDelExpediente(registros, new AvisoDeVerificacionIniciada(new Outbox("kyc"))),
                Reloj.delSistema());
    }

    private static CompararDocumento con(String clave) {
        return new CompararDocumento(
                datos,
                new HuellasDeUnaPersonaRepositorio(),
                new RegistroDeAccesoRepositorio(),
                Reloj.delSistema(),
                clave);
    }

    private static String numero() {
        return String.valueOf(10_000_000 + (Math.abs(UUID.randomUUID().hashCode()) % 80_000_000));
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

    private static UUID cargar(String numero, String lugar) {
        return cargar(ExpedientesDePrueba.persona(), numero, lugar, HUELLAS);
    }

    private Resultado comparar(UUID persona, String... declarados) {
        return transaccion.execute(t -> con(CLAVE).comparar(persona, List.of(declarados), "10.0.0.7", sesion));
    }

    private static void rechazar(UUID persona) {
        fixtura.execute("UPDATE kyc.documento_identidad SET estado = 'RECHAZADA' WHERE usuario_id = ?", persona);
        fixtura.execute("UPDATE kyc.verificacion_kyc SET estado = 'RECHAZADA' WHERE usuario_id = ?", persona);
    }

    @Test
    @DisplayName("el mismo documento coincide aunque venga con otra escritura; un numero distinto, no")
    void escrituras() {
        String n = numero();
        UUID persona = cargar(n, "LP");
        String conPuntos = n.substring(0, 2) + "." + n.substring(2, 5) + "." + n.substring(5);

        assertThat(comparar(persona, conPuntos + " LP")).isEqualTo(IGUAL);
        assertThat(comparar(persona, n + "-lp")).isEqualTo(IGUAL);
        for (String declarado : List.of(n, conPuntos, n + "-1a", n + "-1A", n + " SC", "0" + n)) {
            assertThat(comparar(persona, declarado)).as(declarado).isEqualTo(MISMO_NUMERO);
        }
        assertThat(comparar(persona, numero(), numero())).isEqualTo(DISTINTO);
        assertThat(comparar(persona, " - ")).as("sin ningun numero").isEqualTo(DISTINTO);
        assertThat(comparar(persona, numero(), n + " LP", n))
                .as("gana el que mas coincide, en cualquier posicion")
                .isEqualTo(IGUAL);
    }

    @Test
    @DisplayName("mira solo los documentos de esa persona, y tambien los rechazados")
    void deEsaPersona() {
        String n = numero();
        UUID duena = cargar(n, "LP");
        rechazar(duena);
        assertThat(comparar(duena, n + " LP")).isEqualTo(IGUAL);
        assertThat(comparar(cargar(numero(), "LP"), n + " LP")).isEqualTo(DISTINTO);
    }

    @Test
    @DisplayName("limite: sin documento, sin huella o con la huella de otra clave dice que no lo pudo comparar")
    void sinComparar() {
        String n = numero();
        String otro = numero();
        UUID deAntes = cargar(ExpedientesDePrueba.persona(), n, "LP", new HuellasDeDocumento(""));
        UUID otraClave = cargar(
                ExpedientesDePrueba.persona(),
                otro,
                "LP",
                new HuellasDeDocumento("otra-clave-sintetica-de-treinta-y-dos"));
        for (UUID persona : List.of(deAntes, otraClave, ExpedientesDePrueba.persona())) {
            assertThat(comparar(persona, n + " LP", otro + " LP")).isEqualTo(SIN_COMPARAR);
        }

        rechazar(deAntes);
        String nuevo = numero();
        cargar(deAntes, nuevo, "LP", HUELLAS);
        assertThat(comparar(deAntes, numero()))
                .as("le queda uno viejo sin comparar")
                .isEqualTo(SIN_COMPARAR);
        assertThat(comparar(deAntes, nuevo + " LP")).isEqualTo(IGUAL);
    }

    @Test
    @DisplayName(
            "invalido: sin la clave contesta que no puede (AP-CU143-17) y no deja rastro de una lectura que no hubo")
    void sinClave() {
        String n = numero();
        UUID persona = cargar(n, "LP");
        assertThatThrownBy(() ->
                        transaccion.execute(t -> con("").comparar(persona, List.of(n + " LP"), "10.0.0.7", sesion)))
                .isInstanceOfSatisfying(
                        ServicioNoDisponible.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU143-17"));
        assertThat(rastroDe(persona)).isEmpty();
    }

    @Test
    @DisplayName("cada consulta deja una fila con quien pregunto y el resultado, nunca el numero")
    void rastro() {
        String n = numero();
        UUID persona = cargar(n, "LP");
        comparar(persona, n + " LP", numero());
        comparar(persona, numero());

        assertThat(rastroDe(persona))
                .hasSize(2)
                .allSatisfy(fila -> assertThat(fila).doesNotContain(n).contains("CU-145", "10.0.0.7"))
                .anySatisfy(fila -> assertThat(fila).contains("IGUAL"))
                .anySatisfy(fila -> assertThat(fila).contains("DISTINTO"));
        assertThat(fixtura.fetchOne(
                                "SELECT to_jsonb(d)::text FROM kyc.documento_identidad d WHERE usuario_id = ?", persona)
                        .get(0, String.class))
                .doesNotContain(n);
    }

    private List<String> rastroDe(UUID persona) {
        return fixtura.fetch(
                        """
                        SELECT to_jsonb(r)::text FROM comun.registro_acceso_datos r
                         WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND tipo_dato = 'DOCUMENTO_IDENTIDAD'
                        """,
                        servicio,
                        persona)
                .map(f -> f.get(0, String.class));
    }

    @Test
    @DisplayName("un declarado sin letras ni numeros no coincide con nada: dice solo si hay un documento comparable")
    void soloSiHayDocumentoComparable() {
        assertThat(comparar(cargar(numero(), "LP"), "-")).isEqualTo(DISTINTO);
        assertThat(comparar(ExpedientesDePrueba.persona(), "-")).isEqualTo(SIN_COMPARAR);
    }
}
