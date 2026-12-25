package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.EnrolarTotp;
import bo.aportaya.identidad.aplicacion.IntentosDeRotacionTotp;
import bo.aportaya.identidad.aplicacion.RotarTotp;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.identidad.infraestructura.LlavesDeFactor;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.identidad.infraestructura.VerificadorTotp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.web.clientes.CodigoTotp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * L2 · TOTP rotation end to end against real PostgreSQL: the current factor keeps working until the new one is
 * confirmed, then exactly one TOTP is active; a replayed code, a missing factor and the ADR-038 §5 cooldown are
 * refused. SYNTHETIC data and key (rule 97.6). Runs in {@code integrationTest}.
 */
class CU04RotacionTotpTest extends BaseDeCU04 {

    private static final String LLAVE = "llave-sintetica-de-integracion-32-caracteres";

    private EnrolarTotp enrolar;
    private RotarTotp rotar;

    @BeforeEach
    void armarTotp() {
        var datos = new Datos(dsl);
        var factores = new FactorTotpRepositorio();
        var llaves = new LlavesDeFactor("1:" + LLAVE, "1");
        var verificador =
                new VerificadorTotp(datos, factores, llaves, Reloj.delSistema(), transaccion.getTransactionManager());
        enrolar = new EnrolarTotp(
                datos,
                factores,
                llaves,
                verificador,
                new Outbox("identidad"),
                Reloj.delSistema(),
                PiezasDeOperador.respaldos());
        rotar = new RotarTotp(
                datos,
                factores,
                new AccesoRepositorio(),
                new IntentosDeRotacionTotp(
                        datos,
                        new AccesoRepositorio(),
                        new UsuarioRepositorio(),
                        verificador,
                        Reloj.delSistema(),
                        new Outbox("identidad"),
                        PiezasDeOperador.respaldos(),
                        transaccion.getTransactionManager(),
                        5,
                        Duration.ofMinutes(30)),
                enrolar,
                Reloj.delSistema(),
                Duration.ofHours(24));
    }

    @Test
    @DisplayName(
            "Dado un TOTP confirmado · Cuando rota con un código vigente y confirma el nuevo · Entonces el anterior sigue activo hasta confirmar y después queda un solo TOTP activo, el nuevo")
    void rotacionCompleta() {
        UUID usuario = participanteConCredencial(telefonoUnico());
        assertThat(estado(usuario)).isFalse();
        String semillaVieja = enrolarYConfirmar(usuario);
        UUID viejo = activoDe(usuario);
        assertThat(estado(usuario)).isTrue();

        var nuevo = transaccion.execute(e -> rotar.iniciar(CodigoTotp.de(semillaVieja, Instant.now()), ctx(usuario)));

        assertThat(nuevo.semillaBase32()).isNotEqualTo(semillaVieja);
        assertThat(activoDe(usuario))
                .as("an abandoned rotation never locks the holder out")
                .isEqualTo(viejo);
        assertThat(activos(usuario)).isEqualTo(1);

        transaccion.execute(e ->
                enrolar.confirmar(nuevo.factorId(), CodigoTotp.de(nuevo.semillaBase32(), Instant.now()), ctx(usuario)));

        assertThat(activoDe(usuario)).isEqualTo(nuevo.factorId());
        assertThat(activos(usuario)).isEqualTo(1);
        assertThat(dsl.fetchValue("SELECT activo FROM identidad.factor_mfa WHERE id = ?", viejo))
                .isEqualTo(false);
    }

    @Test
    @DisplayName(
            "Dado una rotación ya iniciada con un código · Cuando se reusa ese mismo código · Entonces se rechaza con AP-CU04-04")
    void codigoReusado() {
        UUID usuario = participanteConCredencial(telefonoUnico());
        String semilla = enrolarYConfirmar(usuario);
        String vigente = CodigoTotp.de(semilla, Instant.now());
        transaccion.execute(e -> rotar.iniciar(vigente, ctx(usuario)));

        assertThatThrownBy(() -> transaccion.execute(e -> rotar.iniciar(vigente, ctx(usuario))))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-04");
    }

    @Test
    @DisplayName("Dado un titular sin TOTP · Cuando intenta rotar · Entonces se rechaza con AP-CU04-06")
    void sinFactor() {
        UUID usuario = participanteConCredencial(telefonoUnico());

        assertThatThrownBy(() -> transaccion.execute(e -> rotar.iniciar("123456", ctx(usuario))))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-06");
    }

    @Test
    @DisplayName(
            "Dado un factor reinscrito por recuperación asistida hace una hora · Cuando intenta rotar con un código vigente · Entonces se rechaza con AP-CU04-11 y no se crea pendiente")
    void enEnfriamiento() {
        UUID usuario = participanteConCredencial(telefonoUnico());
        UUID aprobador = participanteConCredencial(telefonoUnico());
        String semilla = enrolarYConfirmar(usuario);
        dsl.execute(
                """
                INSERT INTO identidad.solicitud_recuperacion_acceso (usuario_id, alcance, estado, motivo, decidida_por,
                    decidida_en, motivo_decision, enfriamiento_hasta, completada_en, clave_idempotencia)
                VALUES (?, 'FACTOR', 'COMPLETADA', 'sintetico', ?, now() - interval '2 hours', 'sintetico',
                    now() + interval '23 hours', now() - interval '1 hour', ?)
                """,
                usuario,
                aprobador,
                "l2-" + UUID.randomUUID());
        int antes = factoresDe(usuario);

        assertThatThrownBy(() ->
                        transaccion.execute(e -> rotar.iniciar(CodigoTotp.de(semilla, Instant.now()), ctx(usuario))))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-11");
        assertThat(factoresDe(usuario)).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dado un TOTP confirmado · Cuando cinco rotaciones presentan códigos incorrectos y revierten · Entonces los intentos persisten y la cuenta queda bloqueada sin crear factores")
    void fallosPersistenAunqueLaRotacionRevierte() {
        UUID usuario = participanteConCredencial(telefonoUnico());
        String semilla = enrolarYConfirmar(usuario);
        int antes = factoresDe(usuario);
        for (int i = 0; i < 5; i++) {
            String incorrecto = codigoIncorrecto(semilla);
            assertThatThrownBy(() -> transaccion.execute(e -> rotar.iniciar(incorrecto, ctx(usuario))))
                    .isInstanceOf(ErrorDeNegocio.class);
        }
        assertThat(tieneBloqueoVigente(usuario)).isTrue();
        assertThat(factoresDe(usuario)).isEqualTo(antes);
        assertThat(dsl.fetchValue(
                        "SELECT count(*)::int FROM identidad.intento_autenticacion WHERE usuario_id=? AND identificador_usado='ROTACION_TOTP'",
                        usuario))
                .isEqualTo(5);
        assertThatThrownBy(() ->
                        transaccion.execute(e -> rotar.iniciar(CodigoTotp.de(semilla, Instant.now()), ctx(usuario))))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-02");
    }

    private static String codigoIncorrecto(String semilla) {
        var ahora = Instant.now();
        var vigentes = java.util.stream.LongStream.rangeClosed(-1, 1)
                .mapToObj(paso -> CodigoTotp.de(semilla, ahora.plusSeconds(paso * 30)))
                .toList();
        for (int n = 0; n < 10; n++) {
            String candidato = "%06d".formatted(n);
            if (!vigentes.contains(candidato)) return candidato;
        }
        throw new AssertionError("No se encontró código incorrecto de prueba");
    }

    private String enrolarYConfirmar(UUID usuario) {
        var inicio = transaccion.execute(e -> enrolar.iniciar(ctx(usuario)));
        // Confirm with the PREVIOUS step (inside the window) so the test can still use the current one.
        transaccion.execute(e -> enrolar.confirmar(
                inicio.factorId(),
                CodigoTotp.de(inicio.semillaBase32(), Instant.now().minusSeconds(30)),
                ctx(usuario)));
        return inicio.semillaBase32();
    }

    private boolean estado(UUID usuario) {
        return Boolean.TRUE.equals(transaccion.execute(e -> enrolar.confirmado(ctx(usuario))));
    }

    private UUID activoDe(UUID usuario) {
        return dsl.fetchValue(
                                """
                SELECT id FROM identidad.factor_mfa WHERE usuario_id = ? AND tipo = 'TOTP' AND activo
                    AND confirmado_en IS NOT NULL ORDER BY es_principal DESC, confirmado_en DESC LIMIT 1
                """,
                                usuario)
                        instanceof UUID id
                ? id
                : null;
    }

    private int activos(UUID usuario) {
        return dsl.fetchValue(
                                "SELECT count(*) FROM identidad.factor_mfa WHERE usuario_id = ? AND tipo = 'TOTP' AND activo",
                                usuario)
                        instanceof Number n
                ? n.intValue()
                : -1;
    }

    private static ContextoSesion ctx(UUID usuario) {
        return ContextoSesion.de(
                usuario, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private static String telefonoUnico() {
        return "+5917%07d".formatted(Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 10_000_000L));
    }
}
