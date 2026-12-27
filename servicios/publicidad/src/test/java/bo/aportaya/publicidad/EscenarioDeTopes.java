package bo.aportaya.publicidad;

import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Entrada;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Salida;
import java.math.BigDecimal;
import java.util.UUID;

/** Lo que comparten las pruebas de los topes de quien anuncia: mostrar, y leer lo que quedo gastado. */
abstract class EscenarioDeTopes extends EscenarioDeCampana {

    protected Salida mostrar() {
        return transaccion.execute(t -> entregaCU.entregar(new Entrada(espacioId, null), operaciones));
    }

    protected void limiteMensual(String monto) {
        dsl.execute(
                "UPDATE publicidad.cuenta_publicitaria SET limite_gasto_mensual = ? WHERE id = ?",
                new BigDecimal(monto),
                cuentaId);
    }

    protected BigDecimal consumido(UUID campanaId) {
        return dsl.fetchOne("SELECT presupuesto_consumido FROM publicidad.campana_publicitaria WHERE id = ?", campanaId)
                .get(0, BigDecimal.class);
    }

    protected BigDecimal consumidoDelMes() {
        return dsl.fetchOne("SELECT saldo_consumido_mes FROM publicidad.cuenta_publicitaria WHERE id = ?", cuentaId)
                .get(0, BigDecimal.class);
    }

    protected String estado(UUID campanaId) {
        return dsl.fetchOne("SELECT estado FROM publicidad.campana_publicitaria WHERE id = ?", campanaId)
                .get(0, String.class);
    }
}
