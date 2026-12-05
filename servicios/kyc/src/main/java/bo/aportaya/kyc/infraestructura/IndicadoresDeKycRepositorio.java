package bo.aportaya.kyc.infraestructura;

import java.time.LocalDate;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * Tableros · KYC aprobados por dia de La Paz. Solo conteos: ningun dato de la persona sale de aca (regla 90.2).
 *
 * <p>H4.S3.M4 (inventario §4.7): es el {@code kycAprobados} de {@code IndicadoresDeIdentidadRepositorio}, con el mismo
 * SQL sobre {@code kyc.verificacion_kyc}, que ahora es de kyc.
 */
@Repository
public class IndicadoresDeKycRepositorio {

    public long kycAprobados(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return dsl.fetchOne(
                        """
                        SELECT count(*) FROM kyc.verificacion_kyc
                         WHERE estado = 'APROBADA' AND resuelta_en IS NOT NULL
                           AND (resuelta_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        desde,
                        hasta)
                .get(0, Long.class);
    }
}
