package bo.aportaya.nucleofinanciero.infraestructura;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * La masa de un grupo SUMADA DESDE EL MAYOR (regla 91.1.5; dec8, decision de Pablo 2026-12-10): haber menos debe de los
 * movimientos de los asientos NO borrador del grupo, en las cuentas dadas. Nunca el saldo de la billetera. Solo lectura:
 * el mayor lo escribe este servicio y nadie mas (invariante 12). Los contra-asientos de reversa son asientos propios con
 * el signo contrario, asi que la suma simple ya los resta (regla 91.1.3).
 */
@Component
public class MasaDelGrupoRepositorio {

    /** La suma exacta (NUMERIC, nunca coma flotante) de una moneda; 0.00 si el grupo no tiene movimientos ahi. */
    public BigDecimal masa(DSLContext dsl, UUID grupoId, String moneda, List<String> codigosDeCuenta) {
        var suma = dsl.fetchOne(
                        """
                        SELECT COALESCE(sum(m.haber) - sum(m.debe), 0) AS masa
                          FROM nucleo_financiero.asiento_contable a
                          JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE a.grupo_id = ?
                           AND a.estado <> 'BORRADOR'
                           AND m.moneda = ?
                           AND c.codigo = ANY (?::text[])""",
                        grupoId,
                        moneda,
                        codigosDeCuenta.toArray(String[]::new))
                .get("masa", BigDecimal.class);
        return suma.setScale(2, java.math.RoundingMode.UNNECESSARY);
    }
}
