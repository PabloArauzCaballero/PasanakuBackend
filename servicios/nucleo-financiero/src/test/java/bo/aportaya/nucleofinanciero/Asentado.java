package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.ClaseDeOperacion;
import bo.aportaya.nucleofinanciero.dominio.MovimientoDelLibro;
import bo.aportaya.nucleofinanciero.dominio.SituacionContable;
import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;

/** Un movimiento que acaba de escribir el servicio, mirado con el mismo control que usa Contabilidad (CU-192). */
public final class Asentado {

    private Asentado() {}

    /** Ese movimiento, y su reverso si lo tiene, estan en el mayor por el mismo importe y en la misma moneda. */
    public static void exigir(DSLContext dsl, UUID transaccionId) {
        assertThat(de(dsl, transaccionId))
                .isNotEmpty()
                .allSatisfy(m -> assertThat(m.situacion()).as(m.tipo()).isEqualTo(SituacionContable.ASENTADA));
    }

    /** Lo contrario, para los que estan apagados porque Contabilidad no definio sus cuentas. */
    public static void exigirQueFalte(DSLContext dsl, UUID transaccionId, SituacionContable situacion) {
        assertThat(de(dsl, transaccionId))
                .isNotEmpty()
                .allSatisfy(m -> assertThat(m.situacion()).as(m.tipo()).isEqualTo(situacion));
    }

    private static List<MovimientoDelLibro> de(DSLContext dsl, UUID transaccionId) {
        return new ControlContableRepositorio()
                .deOperaciones(dsl, ClaseDeOperacion.MOVIMIENTO, List.of(transaccionId))
                .getOrDefault(transaccionId, List.of());
    }
}
