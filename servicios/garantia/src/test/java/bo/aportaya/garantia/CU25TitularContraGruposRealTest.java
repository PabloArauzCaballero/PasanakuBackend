package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora.TitularNoResuelto;
import bo.aportaya.garantia.infraestructura.TitularDelParticipantePorHttp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-19d (H2.S2.M4, regla 98.8) · el titular del participante contra {@code grupos} REAL: el jar de `grupos`
 * ({@code bootJar}) corre como un proceso aparte sobre la misma PostgreSQL de la prueba, con su filtro de seguridad y su
 * verificacion de firma reales (un JWKS local firma el token de la cuenta de servicio de garantia), y el adaptador REAL
 * {@link TitularDelParticipantePorHttp} le pregunta por HTTP. Ya no hay doble del titular.
 *
 * <p>Tres niveles: correcto (participante existente, y el expediente se abre con ese usuario), limite (participante
 * inexistente: 404 del contrato; el mismo aviso dos veces: un solo expediente) e invalido (grupos caido: no se abre nada,
 * el aviso queda para el reintento y, al volver grupos, abre UNO solo; permiso equivocado 403; sin token 401).
 *
 * <p>Lo unico doble es la identidad: el token lo firma esta prueba con su propia clave y no lo emite `identidad`. No
 * cubre: Kafka, Kong ni el despliegue (el jar corre sin broker).
 */
class CU25TitularContraGruposRealTest extends BaseDeGarantia {

    private static final HttpClient HTTP = GruposReal.HTTP;
    private static final Base64.Encoder B64 = GruposReal.B64;

    @BeforeAll
    static void levantar() throws Exception {
        GruposReal.levantar();
    }

    @AfterAll
    static void apagarTodo() throws Exception {
        GruposReal.apagarTodo();
    }

    @AfterEach
    void limpiar() throws Exception {
        if (!GruposReal.vivo()) {
            GruposReal.arrancarGrupos();
        }
        fixtura.limpiar();
    }

    // ------------------------------------------------------------------ el flujo de garantia

    private record Caso(UUID usuario, FixturaDeGarantia.Escenario escenario) {}

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        return new Caso(usuario, fixtura.escenario(usuario));
    }

    private static CuotaEnMora cuota(Caso c, UUID eventoId) {
        var e = c.escenario();
        return new CuotaEnMora(
                eventoId,
                UUID.randomUUID(),
                e.obligacionId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de("500.00", Moneda.BOB),
                1,
                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
    }

    private Resultado procesar(CuotaEnMora cuota, TitularDelParticipantePorHttp titulares) {
        var apertura = new AperturaAutomaticaDelExpediente(
                new Datos(dsl),
                expedienteCU,
                new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema());
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return new ExpedientePorCuotaEnMora(
                            titulares,
                            CU25AvisoViejoTest.seDebe(cuota),
                            apertura,
                            bo.aportaya.plataforma.dominio.Reloj.delSistema())
                    .procesar(cuota);
        });
    }

    private int expedientes(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?", obligacionId);
    }

    // ------------------------------------------------------------------ correcto

    @Test
    @DisplayName(
            "Dada una cuota en mora de un participante que grupos conoce · Cuando garantia pregunta su titular a grupos y procesa la cuota · Entonces grupos responde el usuario y el expediente se abre contra ese usuario")
    void participanteExistente() throws Exception {
        var c = caso();
        var titulares = GruposReal.adaptador();

        assertThat(titulares.usuarioDe(c.escenario().participanteId())).contains(c.usuario());
        assertThat(procesar(cuota(c, UUID.randomUUID()), titulares)).isEqualTo(Resultado.ABIERTO);

        assertThat(expedientes(c.escenario().obligacionId())).isEqualTo(1);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT usuario_id FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                                c.escenario().obligacionId())
                        .get(0, UUID.class))
                .isEqualTo(c.usuario());
    }

    // ------------------------------------------------------------------ limite

    @Test
    @DisplayName(
            "Dado el mismo aviso de mora republicado y con grupos real · Cuando garantia lo procesa de nuevo · Entonces queda un solo expediente por la obligacion")
    void sinDobleExpediente() throws Exception {
        var c = caso();
        var titulares = GruposReal.adaptador();
        UUID evento = UUID.randomUUID();

        assertThat(procesar(cuota(c, evento), titulares)).isEqualTo(Resultado.ABIERTO);
        assertThat(procesar(cuota(c, evento), titulares)).isEqualTo(Resultado.DUPLICADO);
        assertThat(procesar(cuota(c, UUID.randomUUID()), titulares)).isEqualTo(Resultado.YA_EXISTIA);

        assertThat(expedientes(c.escenario().obligacionId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un participante que grupos no conoce · Cuando garantia pregunta su titular · Entonces grupos responde 404 sin cuerpo y garantia no sabe de quien es")
    void participanteInexistente() throws Exception {
        UUID fantasma = UUID.randomUUID();

        var crudo = HTTP.send(
                GruposReal.get(fantasma, GruposReal.token("PARTICIPANTE", "SERVICIO_GARANTIA")),
                HttpResponse.BodyHandlers.ofString());

        assertThat(crudo.statusCode()).isEqualTo(404);
        assertThat(crudo.body()).isEmpty();
        assertThat(GruposReal.adaptador().usuarioDe(fantasma)).isEmpty();
    }

    // ------------------------------------------------------------------ invalido

    @Test
    @DisplayName(
            "Dada una pregunta de titular sin la identidad de servicio de garantia · Cuando llega a grupos · Entonces grupos responde 403 o 401 y no revela el usuario")
    void autorizacionDeGrupos() throws Exception {
        var c = caso();
        UUID participante = c.escenario().participanteId();

        var otroPermiso = HTTP.send(
                GruposReal.get(participante, GruposReal.token("PARTICIPANTE", "BILLETERA_VER")),
                HttpResponse.BodyHandlers.ofString());
        var sinToken = HTTP.send(GruposReal.get(participante, null), HttpResponse.BodyHandlers.ofString());
        // Firmado con OTRA clave (no la del JWKS) y con el payload de uno bueno alterado: grupos verifica la firma.
        var otraClave = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        var tokenAjeno = HTTP.send(
                GruposReal.get(participante, GruposReal.token(otraClave, "PARTICIPANTE", "SERVICIO_GARANTIA")),
                HttpResponse.BodyHandlers.ofString());
        String[] partes = GruposReal.token("PARTICIPANTE", "BILLETERA_VER").split("\\.");
        String payloadAlterado =
                B64.encodeToString(new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8)
                        .replace("BILLETERA_VER", "SERVICIO_GARANTIA")
                        .getBytes(StandardCharsets.UTF_8));
        var payloadToqueteado = HTTP.send(
                GruposReal.get(participante, partes[0] + "." + payloadAlterado + "." + partes[2]),
                HttpResponse.BodyHandlers.ofString());

        assertThat(otroPermiso.statusCode()).isEqualTo(403);
        assertThat(sinToken.statusCode()).isEqualTo(401);
        assertThat(tokenAjeno.statusCode()).as("firmado con otra clave").isEqualTo(401);
        assertThat(payloadToqueteado.statusCode()).as("payload alterado").isEqualTo(401);
        assertThat(otroPermiso.body() + sinToken.body() + tokenAjeno.body() + payloadToqueteado.body())
                .doesNotContain(c.usuario().toString());
    }

    @Test
    @DisplayName(
            "Dado grupos caido · Cuando garantia procesa la cuota en mora · Entonces no abre ningun expediente y el aviso se reintenta, y al volver grupos abre uno solo")
    void gruposCaido() throws Exception {
        var c = caso();
        var titulares = GruposReal.adaptador();
        UUID evento = UUID.randomUUID();

        GruposReal.pararGrupos();
        assertThatThrownBy(() -> procesar(cuota(c, evento), titulares)).isInstanceOf(TitularNoResuelto.class);
        assertThat(expedientes(c.escenario().obligacionId()))
                .as("grupos caido: sin expediente")
                .isZero();

        GruposReal.arrancarGrupos();
        assertThat(procesar(cuota(c, evento), titulares)).isEqualTo(Resultado.ABIERTO);
        assertThat(procesar(cuota(c, evento), titulares)).isEqualTo(Resultado.DUPLICADO);
        assertThat(expedientes(c.escenario().obligacionId()))
                .as("sin doble expediente tras el reintento")
                .isEqualTo(1);
    }
}
