package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.SalidaRegistro;
import bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba;
import bo.aportaya.entregas.dominio.puertos.VerificadorDeCuentaDePrueba;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.VerificadorDeCuentaLocal;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * CU-18 · una rechazada sin la decision de un operador detras (la rechazo el verificador de prueba, o es anterior a guardarla) tiene
 * salida. Base real, rol {@code svc_entregas}.
 */
class CU18RechazadaSinDecisionTest extends BaseDeCorreccion {

    private static final EntradaRegistro ORIGINAL = con("Banco", "AHORRO", "BOB");

    /** El verificador que se despliega en TEST; rechaza las cuentas que terminan en {@code rechaza}. */
    private String verificarDePrueba(Cuenta c, String rechaza) {
        var beans = new StaticListableBeanFactory();
        beans.addBean("verificador", new VerificadorDeCuentaLocal(rechaza));
        var prueba = new VerificacionDeCuentaDePrueba(
                new Datos(dsl),
                new CuentaDestinoRepositorio(),
                Reloj.delSistema(),
                ENFRIAMIENTO,
                beans.getBeanProvider(VerificadorDeCuentaDePrueba.class));
        return comoServicio(() -> prueba.verificar(c.cuentaId(), contextoDe(c.titularId())))
                .estado();
    }

    private void dejar(UUID cuenta, String estado, String referencia) {
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = ?, verificacion_ref = ? WHERE id = ?",
                estado,
                referencia,
                cuenta);
    }

    private int limpias(UUID cuenta) {
        return contar(
                """
                SELECT count(*) FROM entregas.cuenta_bancaria_beneficiario WHERE id = ? AND verificacion_ref IS NULL
                AND metodo_verificacion IS NULL""",
                cuenta);
    }

    private int primeras(UUID cuenta) {
        return contar(
                "SELECT count(*) FROM entregas.verificacion_cuenta_destino WHERE cuenta_destino_id = ? AND revisa_a_id IS NULL",
                cuenta);
    }

    @Test
    @DisplayName(
            "Dada una cuenta que rechazó el verificador de prueba · Cuando su titular la corrige con su código · Entonces"
                    + " vuelve a PENDIENTE y el verificador de prueba la toma de nuevo")
    void laTomaElVerificadorDePrueba() {
        Cuenta c = pendiente();
        UUID id = c.cuentaId();
        assertThat(verificarDePrueba(c, "6677")).isEqualTo("RECHAZADA");

        var salida = registrar(c, CORREGIDA, confirmar(c, CORREGIDA));

        assertThat(salida.estado()).isEqualTo("PENDIENTE");
        assertThat(datos(id)).isEqualTo("Otro banco/CORRIENTE/USD/t/PENDIENTE");
        assertThat(limpias(id)).isEqualTo(1);
        assertThat(eventos(id, "entregas.cuenta_destino_revision_pedida")).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id = ?
                        AND valor_nuevo ->> 'estado_verificacion' = 'PENDIENTE' AND valor_anterior ->> 'entidad_financiera' = 'Banco'""",
                        id))
                .isEqualTo(1);
        assertThat(verificarDePrueba(c, "0000")).isEqualTo("VERIFICADA");
    }

    @ParameterizedTest(name = "referencia {0}")
    @ValueSource(strings = {"PRUEBA:c1800000-0000-4000-8000-000000000009", ""})
    @DisplayName("rechazada sin decisión detrás: corregida, un operador la ve y la decide como la primera vez")
    void laDecideUnOperador(String referencia) {
        Cuenta c = pendiente();
        UUID id = c.cuentaId();
        dejar(id, "RECHAZADA", referencia.isEmpty() ? null : referencia);
        assertThat(registrar(c, CORREGIDA, confirmar(c, CORREGIDA)).estado()).isEqualTo("PENDIENTE");
        var op = operador();

        var vista = ver(id, op);
        assertThat(vista.rechazo()).isEmpty();
        decidirLoVisto(id, vista.cuenta().huella(), "VERIFICADA", evidencia(op, id), "v-" + id, op);

        assertThat(datos(id)).isEqualTo("Otro banco/CORRIENTE/USD/t/VERIFICADA");
        assertThat(primeras(id)).isEqualTo(1);
    }

    @ParameterizedTest(name = "referencia {0}")
    @ValueSource(strings = {"PRUEBA:c1800000-0000-4000-8000-000000000009", ""})
    @DisplayName(
            "Dada una cuenta EN_REVISION sin decisión detrás · Cuando un operador la decide · Entonces es su primera"
                    + " decisión y, si la rechaza, el titular puede volver a pedirla")
    void laQueYaEstabaEnRevision(String referencia) {
        Cuenta c = pendiente();
        UUID id = c.cuentaId();
        dejar(id, "EN_REVISION", referencia.isEmpty() ? null : referencia);
        var op = operador();
        var vista = ver(id, op);
        assertThat(vista.cuenta().estado()).isEqualTo("EN_REVISION");

        decidirLoVisto(id, vista.cuenta().huella(), "RECHAZADA", evidencia(op, id), "r-" + id, op);

        assertThat(estado(id)).isEqualTo("RECHAZADA");
        assertThat(primeras(id)).isEqualTo(1);
        assertThat(registrar(c, ORIGINAL, confirmar(c, ORIGINAL)).estado()).isEqualTo("EN_REVISION");
        var otro = operador();
        decidirLoVisto(id, ver(id, otro).cuenta().huella(), "VERIFICADA", evidencia(otro, id), "v-" + id, otro);
        assertThat(estado(id)).isEqualTo("VERIFICADA");
    }

    @ParameterizedTest(name = "referencia {0}")
    @ValueSource(strings = {"PRUEBA:c1800000-0000-4000-8000-000000000009", "c1800000-0000-4000-8000-000000000009", ""})
    @DisplayName(
            "rechaza · si tiene decisiones y ninguna es la de su referencia, no vuelve a PENDIENTE: queda RECHAZADA, como estaba")
    void conDecisionesQueNoCoinciden(String referencia) {
        Cuenta c = pendiente();
        UUID id = c.cuentaId();
        var op = operador();
        decidir(id, "RECHAZADA", evidencia(op, id), "r-" + id, op);
        dejar(id, "RECHAZADA", referencia.isEmpty() ? null : referencia);
        String antes = datos(id);

        var confirmada = confirmar(c, CORREGIDA);
        var escucha = new ListAppender<ILoggingEvent>();
        var bitacora = (Logger) LoggerFactory.getLogger("bo.aportaya.entregas");
        escucha.start();
        bitacora.addAppender(escucha);
        SalidaRegistro salida;
        try {
            salida = registrar(c, CORREGIDA, confirmada);
        } finally {
            bitacora.detachAppender(escucha);
        }

        // Alguien tiene que mirarla a mano: queda dicho, y del titular solo se sabe que cuenta es.
        assertThat(escucha.list).hasSize(1).allSatisfy(e -> {
            assertThat(e.getLevel()).isEqualTo(Level.WARN);
            assertThat(e.getArgumentArray()).containsExactly(id);
        });
        assertThat(salida.estado()).isEqualTo("RECHAZADA");
        assertThat(salida.entidad()).isEqualTo("Banco");
        assertThat(datos(id)).isEqualTo(antes);
        assertThat(eventos(id, "entregas.cuenta_destino_revision_pedida")).isZero();
        assertThat(decisiones(id)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · lo que la decisión no admite tampoco se muestra por decidir: quien la rechazó, y la que ya tiene decisión")
    void loQueNoSeDecideNoSeMuestra() {
        Cuenta c = pendiente();
        UUID id = c.cuentaId();
        var op = operador();
        decidir(id, "RECHAZADA", evidencia(op, id), "r-" + id, op);
        registrar(c, CORREGIDA, confirmar(c, CORREGIDA));
        falla(() -> ver(id, op), "AP-CU18-15");
        falla(() -> decidir(id, "VERIFICADA", evidencia(op, id), "a-" + id, op), "AP-CU18-15");

        var otro = operador();
        for (String[] caso : new String[][] {{"EN_REVISION", null}, {"PENDIENTE", null}, {"EN_REVISION", "PRUEBA:x"}}) {
            dejar(id, caso[0], caso[1]);
            falla(() -> ver(id, otro), "AP-CU18-12");
            falla(() -> decidir(id, "VERIFICADA", evidencia(otro, id), "b-" + id, otro), "AP-CU18-12");
            assertThat(estado(id)).isEqualTo(caso[0]);
        }
        assertThat(lecturas(op.usuarioId(), c.titularId())).isZero();
        assertThat(lecturas(otro.usuarioId(), c.titularId())).isZero();
        assertThat(decisiones(id)).isEqualTo(1);
    }
}
