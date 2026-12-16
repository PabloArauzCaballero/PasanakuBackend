package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.ConsultarOperacionDePlataforma;
import bo.aportaya.auditoria.aplicacion.FirmaRechazada;
import bo.aportaya.auditoria.aplicacion.RegistrarOperacionDePlataforma;
import bo.aportaya.auditoria.dominio.FirmaDeRegistro;
import bo.aportaya.auditoria.infraestructura.OperacionDePlataformaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * L6 · the signed receiver and the reads against real Postgres: idempotency by clave_evento, append-only seal, the
 * restore derived by sha256 and the refusals that never reach the table. Synthetic data, own service names per test.
 */
class OperacionDePlataformaRepositorioTest extends BaseDeAuditoria {

    private static final String SECRETO = "secreto-sintetico-de-prueba";
    private final OperacionDePlataformaRepositorio repositorio = new OperacionDePlataformaRepositorio();
    private final RegistrarOperacionDePlataforma registrar = new RegistrarOperacionDePlataforma(
            new Datos(dsl), repositorio, Reloj.delSistema(), new ObjectMapper(), SECRETO);
    private final ConsultarOperacionDePlataforma consultar =
            new ConsultarOperacionDePlataforma(new Datos(dsl), repositorio, Reloj.delSistema());

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private static String sufijo() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static String despliegue(String clave, String servicio, Instant emitido, String resultado) {
        return """
                {"claveEvento":"%s","emitidoEn":"%s","servicio":"%s","sha":"0123abc","entorno":"test",\
                "iniciadoEn":"%s","terminadoEn":"%s","resultado":"%s","desplegadoPor":"autodespliegue",\
                "origen":"AUTODESPLIEGUE"}"""
                .formatted(clave, emitido, servicio, emitido.minusSeconds(90), emitido, resultado);
    }

    private static String respaldo(String clave, String tipo, String sha, Instant cuando, String resultado) {
        return """
                {"claveEvento":"%s","emitidoEn":"%s","tipo":"%s","origen":"despliegue-test","archivo":"r.dump",\
                "tamanoBytes":1048576,"sha256":"%s","resultado":"%s","ocurridoEn":"%s","registradoPor":"host"}"""
                .formatted(clave, Instant.now(), tipo, sha, resultado, cuando);
    }

    private bo.aportaya.auditoria.dominio.RegistroDeOperacion enviarDespliegue(String carga) {
        return transaccion.execute(s -> registrar.despliegue(carga, FirmaDeRegistro.firmar(carga, SECRETO), sistema()));
    }

    private bo.aportaya.auditoria.dominio.RegistroDeOperacion enviarRespaldo(String carga) {
        return transaccion.execute(s -> registrar.respaldo(carga, FirmaDeRegistro.firmar(carga, SECRETO), sistema()));
    }

    private int filas(String clave) {
        return dslFixtura
                .fetchOne(
                        "select count(*)::int as n from auditoria.despliegue_registrado where clave_evento = ?", clave)
                .get("n", Integer.class);
    }

    @Test
    @DisplayName("correcto · un despliegue firmado queda una vez aunque llegue dos veces, y se lista")
    void idempotente() {
        String s = "svc-" + sufijo();
        String carga = despliegue("d-" + s, s, Instant.now(), "EXITOSO");

        var primero = enviarDespliegue(carga);
        var segundo = enviarDespliegue(carga);

        assertThat(primero.duplicado()).isFalse();
        assertThat(segundo.duplicado()).isTrue();
        assertThat(segundo.id()).isEqualTo(primero.id());
        assertThat(filas("d-" + s)).isEqualTo(1);
        var historial = transaccion.execute(x -> consultar.despliegues(30, Optional.of(s), contexto()));
        assertThat(historial.items()).singleElement().satisfies(f -> {
            assertThat(f.resultado()).isEqualTo("EXITOSO");
            assertThat(f.sha()).contains("0123abc");
            assertThat(f.iniciadoEn()).isPresent();
        });
    }

    @Test
    @DisplayName("limite · la ventana de dias deja afuera lo viejo; el orden es del mas reciente al mas viejo")
    void ventanaYOrden() {
        String s = "svc-" + sufijo();
        Instant ahora = Instant.now();
        enviarDespliegue(despliegue("a-" + s, s, ahora.minus(Duration.ofMinutes(5)), "FALLIDO"));
        enviarDespliegue(despliegue("b-" + s, s, ahora.minus(Duration.ofMinutes(1)), "EXITOSO"));
        dslFixtura.execute(
                """
                insert into auditoria.despliegue_registrado
                  (clave_evento, servicio, entorno, terminado_en, resultado, desplegado_por, origen)
                values (?, ?, 'test', now() - interval '40 days', 'EXITOSO', 'manual', 'MANUAL')
                """,
                "viejo-" + s,
                s);

        var items = transaccion
                .execute(x -> consultar.despliegues(30, Optional.of(s), contexto()))
                .items();
        assertThat(items).extracting(f -> f.resultado()).containsExactly("EXITOSO", "FALLIDO");
        var noventa = transaccion
                .execute(x -> consultar.despliegues(90, Optional.of(s), contexto()))
                .items();
        assertThat(noventa).hasSize(3);
    }

    @Test
    @DisplayName(
            "correcto · el respaldo muestra su ultima restauracion probada exitosa por sha256; sin prueba, ausente")
    void restauracionDerivada() {
        String sha = (sufijo() + "0".repeat(64)).substring(0, 64);
        String otro = (sufijo() + "f".repeat(64)).substring(0, 64);
        Instant t = Instant.now().minus(Duration.ofHours(2));
        enviarRespaldo(respaldo("r-" + sha, "RESPALDO", sha, t, "EXITOSO"));
        enviarRespaldo(respaldo("r-" + otro, "RESPALDO", otro, t.plusSeconds(1), "EXITOSO"));
        enviarRespaldo(respaldo("p1-" + sha, "RESTAURACION_PROBADA", sha, t.plusSeconds(60), "EXITOSO"));
        enviarRespaldo(respaldo("p2-" + sha, "RESTAURACION_PROBADA", sha, t.plusSeconds(120), "FALLIDO"));

        var propios = transaccion.execute(x -> consultar.respaldos(200, contexto())).stream()
                .filter(f -> f.sha256().equals(sha) || f.sha256().equals(otro))
                .toList();
        assertThat(propios).hasSize(2);
        var conPrueba =
                propios.stream().filter(f -> f.sha256().equals(sha)).findFirst().orElseThrow();
        assertThat(conPrueba.ultimaRestauracionProbadaEn().map(o -> o.toInstant()))
                .contains(t.plusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.MICROS));
        assertThat(propios.stream()
                        .filter(f -> f.sha256().equals(otro))
                        .findFirst()
                        .orElseThrow()
                        .ultimaRestauracionProbadaEn())
                .isEmpty();
    }

    @Test
    @DisplayName("invalido · firma ajena, carga alterada o emitidoEn fuera de ventana no escriben nada")
    void rechazosSinEfecto() {
        String s = "svc-" + sufijo();
        String carga = despliegue("x-" + s, s, Instant.now(), "EXITOSO");
        String vieja = despliegue("v-" + s, s, Instant.now().minus(Duration.ofMinutes(11)), "EXITOSO");

        assertThatThrownBy(() -> transaccion.execute(
                        x -> registrar.despliegue(carga, FirmaDeRegistro.firmar(carga, "otro"), sistema())))
                .isInstanceOf(FirmaRechazada.class);
        assertThatThrownBy(() -> transaccion.execute(x -> registrar.despliegue(
                        carga.replace("EXITOSO", "FALLIDO"), FirmaDeRegistro.firmar(carga, SECRETO), sistema())))
                .isInstanceOf(FirmaRechazada.class);
        assertThatThrownBy(() -> enviarDespliegue(vieja)).isInstanceOf(FirmaRechazada.class);
        assertThat(filas("x-" + s)).isZero();
        assertThat(filas("v-" + s)).isZero();
    }

    @Test
    @DisplayName("invalido · firmada pero con un campo no declarado o un resultado fuera de dominio: error de dominio")
    void cargaFueraDeDominio() {
        String s = "svc-" + sufijo();
        String extra = despliegue("e-" + s, s, Instant.now(), "EXITOSO").replace("}", ",\"rol\":\"admin\"}");
        String malo = despliegue("m-" + s, s, Instant.now(), "QUIZAS");
        assertThatThrownBy(() -> enviarDespliegue(extra)).isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> enviarDespliegue(malo)).isInstanceOf(ErrorDeDominio.class);
    }

    @Test
    @DisplayName("invalido · la tabla es append-only: UPDATE y DELETE los rechaza la base")
    void selladas() {
        String s = "svc-" + sufijo();
        enviarDespliegue(despliegue("s-" + s, s, Instant.now(), "EXITOSO"));
        assertThatThrownBy(() -> dslFixtura.execute(
                        "update auditoria.despliegue_registrado set resultado = 'FALLIDO' where clave_evento = ?",
                        "s-" + s))
                .hasMessageContaining("append");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "delete from auditoria.despliegue_registrado where clave_evento = ?", "s-" + s))
                .hasMessageContaining("append");
    }
}
