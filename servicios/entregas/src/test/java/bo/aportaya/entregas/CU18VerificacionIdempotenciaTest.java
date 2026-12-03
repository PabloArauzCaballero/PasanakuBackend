package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-29 y R10-30 (REV-10, 6.ª pasada) · la {@code Idempotency-Key} de la verificacion por operador. R10-29: el mismo
 * pedido duplicado que espero el lock del primero recibia 409 en vez de la decision (la clave se leia antes del
 * {@code FOR UPDATE}). R10-30: el replay no estaba atado al actor ni al cuerpo: otro operador, o el mismo con otra
 * decision, recibia «200 VERIFICADA». Rol real, base real; el emisor de la evidencia es un DOBLE declarado (regla 65).
 * Tres niveles: correcto (reintento secuencial y concurrente del mismo pedido → la misma decision), limite (dos
 * operadores a la vez con claves distintas → uno gana) e invalido (misma clave de otro operador o con otra decision →
 * 409 AP-CU18-16 sin efecto).
 */
class CU18VerificacionIdempotenciaTest extends BaseDeVerificacionPorOperador {

    @Test
    @DisplayName("reintento · R10-29 · el mismo pedido con la misma clave, dos veces a la vez, recibe la decision las"
            + " dos veces (una nueva, una repetida) y queda una sola decision, una bitacora y un evento")
    void mismaClaveConcurrente() throws Exception {
        Cuenta c = pendiente();
        ContextoSesion op = operador();
        String clave = "conc-" + c.cuentaId();
        String ev1 = evidencia(op, c.cuentaId());
        String ev2 = evidencia(op, c.cuentaId());

        var r = carrera(
                c.cuentaId(),
                () -> resultado(() -> decidir(c.cuentaId(), "VERIFICADA", ev1, clave, op)),
                () -> resultado(() -> decidir(c.cuentaId(), "VERIFICADA", ev2, clave, op)));

        assertThat(r).containsExactlyInAnyOrder("OK:VERIFICADA:true", "OK:VERIFICADA:false");
        assertThat(decisiones(c.cuentaId())).isEqualTo(1);
        assertThat(bitacora(c.cuentaId())).isEqualTo(1);
        assertThat(eventos(c.cuentaId(), "entregas.cuenta_destino_verificada")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · R10-30 · la misma clave usada por OTRO operador (aun sin evidencia) es 409 AP-CU18-16 y no"
            + " le devuelve la decision ajena")
    void claveDeOtroOperador() {
        Cuenta c = pendiente();
        ContextoSesion op = operador();
        String clave = "ajena-" + c.cuentaId();
        decidir(c.cuentaId(), "VERIFICADA", evidencia(op, c.cuentaId()), clave, op);
        ContextoSesion otro = operador();

        falla(() -> decidir(c.cuentaId(), "VERIFICADA", null, clave, otro), "AP-CU18-16");
        falla(() -> decidir(c.cuentaId(), "VERIFICADA", null, clave, contextoDe(c.titularId())), "AP-CU18-11");
        assertThat(decisiones(c.cuentaId())).isEqualTo(1);
        assertThat(bitacora(c.cuentaId())).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · R10-30 · la misma clave del mismo operador con OTRA decision es 409 AP-CU18-16: no se"
            + " contesta «VERIFICADA» a quien pidio RECHAZADA")
    void claveConOtraDecision() {
        Cuenta c = pendiente();
        ContextoSesion op = operador();
        String clave = "cuerpo-" + c.cuentaId();
        decidir(c.cuentaId(), "VERIFICADA", evidencia(op, c.cuentaId()), clave, op);

        falla(() -> decidir(c.cuentaId(), "RECHAZADA", null, clave, op), "AP-CU18-16");
        assertThat(estado(c.cuentaId())).isEqualTo("VERIFICADA");
        assertThat(decisiones(c.cuentaId())).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia · P-25 · LIMITE · dos operadores con claves distintas sobre una PENDIENTE a la"
            + " vez: una decision, el otro 409 AP-CU18-12")
    void dosOperadoresConcurrentes() throws Exception {
        Cuenta c = pendiente();
        ContextoSesion op1 = operador();
        ContextoSesion op2 = operador();
        String e1 = evidencia(op1, c.cuentaId());
        String e2 = evidencia(op2, c.cuentaId());
        UUID id = c.cuentaId();

        var r = carrera(
                id,
                () -> resultado(() -> decidir(id, "VERIFICADA", e1, "k1-" + id, op1)),
                () -> resultado(() -> decidir(id, "RECHAZADA", e2, "k2-" + id, op2)));

        assertThat(r).filteredOn(x -> x.startsWith("OK:")).hasSize(1);
        assertThat(r).filteredOn(x -> x.equals("ERR:AP-CU18-12")).hasSize(1);
        assertThat(decisiones(id)).isEqualTo(1);
        assertThat(bitacora(id)).isEqualTo(1);
    }
}
