package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.Entrada;
import bo.aportaya.entregas.aplicacion.ExigenciaDeStepUp;
import bo.aportaya.entregas.dominio.CuentaPorDecidir;
import bo.aportaya.entregas.dominio.LigaduraDeCuenta;
import bo.aportaya.entregas.infraestructura.EvidenciaDeStepUpJwt;
import bo.aportaya.entregas.infraestructura.EvidenciaStepUpRepositorio;
import bo.aportaya.entregas.infraestructura.VerificacionDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * P-25 · ayudantes compartidos de las pruebas de la verificacion de cuentas por operador (rol real, base real,
 * validador de produccion; el emisor de la evidencia es un DOBLE declarado, regla 65).
 */
abstract class BaseDeVerificacionPorOperador extends BaseDeStepUp {

    protected static final String MOTIVO = "Comprobante bancario revisado: el titular coincide con el registro";
    protected CU18VerificarPorOperador verificacionCU;

    @BeforeEach
    void armarVerificacion() {
        var validador = new EvidenciaDeStepUpJwt(
                NimbusJwtDecoder.withJwkSetUri(emisor.jwksUri().toString()).build(), EmisorDeEvidenciaDeOperador.AUD);
        verificacionCU = new CU18VerificarPorOperador(
                new Datos(dsl),
                new VerificacionDeCuentaRepositorio(),
                new ExigenciaDeStepUp(validador, new EvidenciaStepUpRepositorio(), "2020-01-01T00:00:00Z"),
                new Outbox("entregas"),
                Reloj.delSistema(),
                Duration.ofHours(24));
    }

    record Cuenta(UUID cuentaId, UUID titularId) {}

    /** Una cuenta PENDIENTE registrada por su titular (participante). */
    Cuenta pendiente() {
        UUID titular = fixtura.usuario();
        var salida = comoServicio(() -> cuentaCU.registrar(
                new EntradaRegistro(
                        "AHORRO",
                        "Banco",
                        "4055566677",
                        "Titular Sintetico",
                        "6100200",
                        "Titular Sintetico",
                        "6100200",
                        "BOB"),
                contextoDe(titular)));
        return new Cuenta(salida.cuentaId(), titular);
    }

    /** P-25b · el titular vuelve a registrar la MISMA cuenta real (mismo numero): su pedido de revision. */
    String reRegistrar(Cuenta c) {
        return comoServicio(() -> cuentaCU.registrar(
                        new EntradaRegistro(
                                "AHORRO",
                                "Banco",
                                "4055566677",
                                "Titular Sintetico",
                                "6100200",
                                "Titular Sintetico",
                                "6100200",
                                "BOB"),
                        LigaduraDeCuenta.claveDeRevision(ultimaDecision(c.cuentaId())),
                        contextoDe(c.titularId())))
                .estado();
    }

    /** Corre el acto y devuelve "OK:<estado>:<esNueva>" o "ERR:<codigo>" (para las carreras). */
    static String resultado(Supplier<CU18VerificarPorOperador.Salida> acto) {
        try {
            var s = acto.get();
            return "OK:" + s.estado() + ":" + s.esNueva();
        } catch (ErrorDeNegocio e) {
            return "ERR:" + e.codigo().valor();
        }
    }

    /**
     * Fuerza la carrera de dos pedidos de forma determinista (arnes de REV-10, 6.a pasada): retiene la fila de la cuenta
     * con FOR UPDATE en otra transaccion hasta que los dos pedidos esperan el lock (ya leyeron la clave), y la suelta.
     */
    List<String> carrera(UUID cuenta, Supplier<String> a, Supplier<String> b) throws Exception {
        var tomada = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        var bloqueador = CompletableFuture.runAsync(() -> transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SELECT 1 FROM entregas.cuenta_bancaria_beneficiario WHERE id = ? FOR UPDATE", cuenta);
            tomada.countDown();
            try {
                soltar.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }));
        assertThat(tomada.await(10, TimeUnit.SECONDS)).isTrue();
        var fa = CompletableFuture.supplyAsync(a);
        var fb = CompletableFuture.supplyAsync(b);
        long limite = System.currentTimeMillis() + 20_000;
        int esperando = 0;
        while (esperando < 2 && System.currentTimeMillis() < limite) {
            esperando = contar("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'");
            Thread.onSpinWait();
        }
        assertThat(esperando).as("los dos pedidos esperan el lock de la cuenta").isGreaterThanOrEqualTo(2);
        soltar.countDown();
        bloqueador.get(30, TimeUnit.SECONDS);
        var r = new ArrayList<String>();
        r.add(fa.get(30, TimeUnit.SECONDS));
        r.add(fb.get(30, TimeUnit.SECONDS));
        return r;
    }

    static EmisorDeEvidenciaDeOperador.Firma verificar(UUID cuenta) {
        return new EmisorDeEvidenciaDeOperador.Firma("VERIFICAR_CUENTA_DESTINO", cuenta, null, null);
    }

    String evidencia(ContextoSesion quien, UUID cuenta) {
        return emisor.correcta(quien.usuarioId(), verificar(cuenta));
    }

    CU18VerificarPorOperador.Salida decidir(
            UUID cuenta, String decision, String evidencia, String clave, ContextoSesion quien) {
        return decidirLoVisto(cuenta, huella(cuenta), decision, evidencia, clave, quien);
    }

    /** Decide con la huella de lo que el operador miro, que puede no ser lo que hay ahora. */
    CU18VerificarPorOperador.Salida decidirLoVisto(
            UUID cuenta, String huella, String decision, String evidencia, String clave, ContextoSesion quien) {
        return comoServicio(
                () -> verificacionCU.decidir(cuenta, new Entrada(decision, MOTIVO, evidencia, huella), clave, quien));
    }

    /** La huella de la cuenta como esta ahora; una inexistente no tiene, y se manda una bien formada. */
    String huella(UUID cuenta) {
        return new VerificacionDeCuentaRepositorio()
                .ver(dslFixtura, cuenta)
                .map(CuentaPorDecidir::huella)
                .orElse("0".repeat(64));
    }

    String ultimaDecision(UUID cuenta) {
        return dslFixtura
                .fetchOne("SELECT verificacion_ref FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?", cuenta)
                .get(0, String.class);
    }

    void falla(Runnable acto, String codigo) {
        assertThatThrownBy(acto::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    String estado(UUID cuenta) {
        return dslFixtura
                .fetchOne("SELECT estado_verificacion FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?", cuenta)
                .get(0, String.class);
    }

    int decisiones(UUID cuenta) {
        return contar("SELECT count(*) FROM entregas.verificacion_cuenta_destino WHERE cuenta_destino_id = ?", cuenta);
    }

    int bitacora(UUID cuenta) {
        return contar(
                """
                SELECT count(*) FROM comun.bitacora_evento WHERE entidad = 'cuenta_bancaria_beneficiario'
                AND entidad_id = ?""",
                cuenta);
    }

    int eventos(UUID cuenta, String tipo) {
        return contar("SELECT count(*) FROM entregas.evento_dominio WHERE tipo = ? AND agregado_id = ?", tipo, cuenta);
    }

    /**
     * Valores del payload del evento que llevan un dato de la cuenta (numero, sus ultimos 4, documento o titular).
     * Se busca valor por valor y se excluyen los UUID y las fechas ISO-8601: el payload lleva identificadores
     * aleatorios, y un UUID cuyo ultimo grupo sale con solo digitos puede contener "6677" o "6100200" sin ser un dato
     * de la cuenta (REG-H6d: falso rojo de {@code LIKE '%6677%'} sobre {@code payload::text}).
     */
    int eventosConDatosDeLaCuenta(UUID cuenta, String tipo) {
        return contar(
                """
                SELECT count(*) FROM entregas.evento_dominio ev, jsonb_each_text(ev.payload) AS v
                WHERE ev.agregado_id = ? AND ev.tipo = ?
                AND v.value !~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND v.value !~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9:.]+(Z|[+-][0-9]{2}:[0-9]{2})$'
                AND (v.value LIKE '%6677%' OR v.value LIKE '%6100200%' OR v.value LIKE '%Sintetico%')""",
                cuenta, tipo);
    }

    void nadaCambio(UUID cuenta) {
        assertThat(estado(cuenta)).isEqualTo("PENDIENTE");
        assertThat(decisiones(cuenta)).isZero();
        assertThat(bitacora(cuenta)).isZero();
    }
}
