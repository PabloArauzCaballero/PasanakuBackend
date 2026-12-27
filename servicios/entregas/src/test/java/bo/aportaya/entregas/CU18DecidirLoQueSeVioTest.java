package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir;
import bo.aportaya.entregas.dominio.CuentaPorDecidir;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.entregas.infraestructura.VerificacionDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-18 · un operador decide la cuenta que miro, no la que haya cuando llega su decision. Base real, rol {@code svc_entregas}. */
class CU18DecidirLoQueSeVioTest extends BaseDeCorreccion {

    private static final EntradaRegistro ORIGINAL = con("Banco", "AHORRO", "BOB");

    private RevisarCuentaPorDecidir revisar;

    @BeforeEach
    void armarLectura() {
        revisar = new RevisarCuentaPorDecidir(
                new Datos(dsl),
                new VerificacionDeCuentaRepositorio(),
                new LecturaDelBeneficiarioRepositorio(),
                Reloj.delSistema());
    }

    private CuentaPorDecidir mirar(UUID cuenta, ContextoSesion quien) {
        return comoServicio(() -> revisar.ver(cuenta, "10.0.0.9", quien));
    }

    private void rechazar(UUID cuenta) {
        var op = operador();
        decidir(cuenta, "RECHAZADA", evidencia(op, cuenta), "r-" + UUID.randomUUID(), op);
    }

    private void corregir(Cuenta c, EntradaRegistro entrada) {
        assertThat(registrar(c, entrada, confirmar(c, entrada)).estado()).isEqualTo("EN_REVISION");
    }

    private int lecturas(UUID operador, UUID titular) {
        return contar(
                """
                SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
                AND tipo_dato = 'CUENTA_BANCARIA'""",
                operador,
                titular);
    }

    @Test
    @DisplayName(
            "Dada una cuenta por decidir · Cuando un operador la mira · Entonces ve el banco, el tipo, la moneda y el"
                    + " número enmascarado · Y la lectura queda registrada · Y decide con lo que vio")
    void mirarYDecidir() {
        Cuenta c = pendiente();
        var op = operador();

        var vista = mirar(c.cuentaId(), op);

        assertThat(List.of(vista.entidad(), vista.tipo(), vista.moneda(), vista.estado()))
                .containsExactly("Banco", "AHORRO", "BOB", "PENDIENTE");
        assertThat(vista.numeroEnmascarado()).endsWith("6677").doesNotContain("4055566677");
        assertThat(vista.huella()).matches("^[0-9a-f]{64}$").isEqualTo(huella(c.cuentaId()));
        assertThat(lecturas(op.usuarioId(), c.titularId())).isEqualTo(1);
        decidirLoVisto(
                c.cuentaId(), vista.huella(), "VERIFICADA", evidencia(op, c.cuentaId()), "v-" + c.cuentaId(), op);
        assertThat(estado(c.cuentaId())).isEqualTo("VERIFICADA");
    }

    @Test
    @DisplayName(
            "rechaza · mirar es de operador, no de la cuenta propia ni de una decidida, y no deja rastro si no la muestra")
    void quienPuedeMirar() {
        Cuenta c = pendiente();
        falla(() -> mirar(c.cuentaId(), contextoDe(c.titularId())), "AP-CU18-11");
        falla(() -> mirar(c.cuentaId(), contextoDe(fixtura.usuario())), "AP-CU18-11");
        var titularOperador =
                ContextoSesion.de(c.titularId(), "BACKOFFICE", operador().traza());
        falla(() -> mirar(c.cuentaId(), titularOperador), "AP-CU18-10");
        falla(() -> mirar(UUID.randomUUID(), operador()), "AP-CU18-04");
        rechazar(c.cuentaId());
        var op = operador();
        falla(() -> mirar(c.cuentaId(), op), "AP-CU18-12");
        assertThat(lecturas(op.usuarioId(), c.titularId())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza · la cuenta se corrigió después de mirarla: AP-CU18-20, no se decide nada y la misma evidencia"
                    + " sirve para decidir lo que hay ahora")
    void datosCambiados() {
        Cuenta c = rechazada();
        UUID id = c.cuentaId();
        corregir(c, ORIGINAL);
        var op = operador();
        String vista = mirar(id, op).huella();
        rechazar(id);
        corregir(c, CORREGIDA);
        String suEvidencia = evidencia(op, id);
        int bitacora = bitacora(id);

        falla(() -> decidirLoVisto(id, vista, "VERIFICADA", suEvidencia, "a-" + id, op), "AP-CU18-20");
        falla(() -> decidirLoVisto(id, vista, "RECHAZADA", suEvidencia, "b-" + id, op), "AP-CU18-20");
        falla(() -> decidirLoVisto(id, null, "VERIFICADA", suEvidencia, "c-" + id, op), "AP-CU18-13");
        assertThat(datos(id)).isEqualTo("Otro banco/CORRIENTE/USD/t/EN_REVISION");
        assertThat(decisiones(id)).isEqualTo(2);
        assertThat(bitacora(id)).isEqualTo(bitacora);
        assertThat(eventos(id, "entregas.cuenta_destino_verificada")).isZero();

        decidirLoVisto(id, mirar(id, op).huella(), "VERIFICADA", suEvidencia, "a-" + id, op);
        assertThat(datos(id)).isEqualTo("Otro banco/CORRIENTE/USD/t/VERIFICADA");
    }

    @Test
    @DisplayName(
            "rechaza · corregida y vuelta a los datos del principio después de otro rechazo: tampoco es la que se miró")
    void vueltaALosMismosDatos() {
        Cuenta c = rechazada();
        UUID id = c.cuentaId();
        corregir(c, ORIGINAL);
        var op = operador();
        String vista = mirar(id, op).huella();
        rechazar(id);
        corregir(c, ORIGINAL);
        falla(() -> decidirLoVisto(id, vista, "VERIFICADA", evidencia(op, id), "a-" + id, op), "AP-CU18-20");
        assertThat(estado(id)).isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName(
            "concurrencia · la corrección se está guardando cuando llega la decisión: la decisión espera y ve la cuenta"
                    + " cambiada")
    void correccionYDecisionALaVez() throws Exception {
        Cuenta c = rechazada();
        UUID id = c.cuentaId();
        corregir(c, ORIGINAL);
        var op = operador();
        String vista = mirar(id, op).huella();
        String suEvidencia = evidencia(op, id);
        rechazar(id);
        String codigo = confirmar(c, CORREGIDA);

        String salio = mientras(
                () -> registrar(c, CORREGIDA, codigo),
                () -> resultado(() -> decidirLoVisto(id, vista, "VERIFICADA", suEvidencia, "a-" + id, op)));

        assertThat(salio).isEqualTo("ERR:AP-CU18-20");
        assertThat(datos(id)).isEqualTo("Otro banco/CORRIENTE/USD/t/EN_REVISION");
        assertThat(decisiones(id)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "concurrencia · la decisión y la corrección esperan la misma fila: nunca queda verificada con datos no mirados")
    void lasDosEsperan() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            Cuenta c = rechazada();
            UUID id = c.cuentaId();
            corregir(c, ORIGINAL);
            var op = operador();
            String vista = mirar(id, op).huella();
            String suEvidencia = evidencia(op, id);
            rechazar(id);
            String codigo = confirmar(c, CORREGIDA);
            var salieron = carrera(
                    id,
                    () -> intento(c, CORREGIDA, codigo),
                    () -> resultado(() -> decidirLoVisto(id, vista, "VERIFICADA", suEvidencia, "a-" + id, op)));
            assertThat(salieron.get(0)).isEqualTo("Otro banco");
            assertThat(salieron.get(1)).isIn("ERR:AP-CU18-20", "ERR:AP-CU18-12");
            assertThat(datos(id)).isEqualTo("Otro banco/CORRIENTE/USD/t/EN_REVISION");
        }
    }

    /** Corre {@code primero} y, sin confirmar su transaccion, larga {@code segundo}; confirma cuando este espera la fila. */
    private String mientras(Runnable primero, Supplier<String> segundo) throws Exception {
        var otro = transaccion.execute(t -> {
            primero.run();
            var corre = CompletableFuture.supplyAsync(segundo);
            long limite = System.currentTimeMillis() + 20_000;
            int esperando = 0;
            while (esperando == 0 && !corre.isDone() && System.currentTimeMillis() < limite) {
                esperando = contar("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'");
                Thread.onSpinWait();
            }
            assertThat(esperando).as("el segundo espera la fila").isPositive();
            return corre;
        });
        return otro.get(30, TimeUnit.SECONDS);
    }
}
