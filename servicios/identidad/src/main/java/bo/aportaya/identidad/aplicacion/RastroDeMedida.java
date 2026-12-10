package bo.aportaya.identidad.aplicacion;

import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * D9 (H7.S5.M2 fila 13): leer el expediente de medida de OTRA persona deja una fila de rastro, en la misma transaccion;
 * el titular que lee el suyo no deja rastro ajeno. Sin origen de la peticion no se lee.
 */
final class RastroDeMedida {

    private RastroDeMedida() {}

    static void siEsAjena(DSLContext dsl, ContextoSesion ctx, UUID titular, String ipOrigen, OffsetDateTime ahora) {
        if (!titular.equals(ctx.usuarioId())) {
            RastroDeLectura.registrar(
                    dsl,
                    ctx.usuarioId(),
                    titular,
                    "FICHA_PARTICIPANTE",
                    "CU-134: consulta del expediente de medida (PARTICIPANTES_LEER)",
                    ipOrigen,
                    ahora);
        }
    }
}
