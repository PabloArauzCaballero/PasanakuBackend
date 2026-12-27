package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;

/**
 * Lo común de las pruebas del recargo por mora en el mayor (tableros, H1 y H8): el mapeo de {@code FONDO_DE_GARANTIA},
 * la billetera del fondo de cada grupo (D34) y el evento de un recargo cobrado.
 */
abstract class BaseDeRecargo extends BaseDeAportes {

    protected static String reservaRespaldo;

    @BeforeAll
    static void mapeoDelFondo() {
        reservaRespaldo = "RR.BOB." + SufijoUnico.nuevo();
        contable.cuentaDeMovimiento(reservaRespaldo, "PASIVO", "ACREEDORA", "BOB");
        MAPEO.put("FONDO_DE_GARANTIA.BOB", reservaRespaldo);
    }

    /** D34 · la billetera del fondo DE ESE GRUPO en BOB (la abre el consumo si falta; esta la crea la fixtura). */
    protected UUID fondoDe(UUID grupo) {
        var existente = dsl.fetchOptional(
                """
                SELECT id FROM nucleo_financiero.cuenta_billetera
                 WHERE tipo = 'FONDO_GRUPO' AND grupo_id = ? AND moneda = 'BOB' AND estado <> 'CERRADA'
                """,
                grupo);
        if (existente.isPresent()) {
            return existente.get().get(0, UUID.class);
        }
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, grupo_id, moneda, estado, nivel_debida_diligencia,
                     saldo_disponible, saldo_retenido, permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, 'FONDO_GRUPO', ?, 'BOB', 'ACTIVA', 'ESTANDAR', 0, 0, false, now(), 0)
                """,
                id,
                "FGR-" + SufijoUnico.nuevo(),
                grupo);
        return id;
    }

    protected AporteCobrado recargo(Aporte a, String monto) {
        return new AporteCobrado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                a.obligacion(),
                a.grupo(),
                a.usuario(),
                Dinero.de(monto, Moneda.BOB),
                "BILLETERA_MOVIL",
                Optional.of("RECARGO_MORA"));
    }
}
