package bo.aportaya.tarifas.infraestructura;

import java.util.UUID;
import org.jooq.DSLContext;

/** Copies exact prices and tier rules into a draft; historical charges remain attached to the original concepts. */
final class ClonarPreciosDeTarifario {

    void copiar(DSLContext dsl, UUID anterior, UUID nuevo) {
        dsl.execute(
                """
                WITH copiados AS (
                    INSERT INTO tarifas.concepto_tarifa (
                        id, tarifario_id, hecho_generador_id, politica_redondeo_id, cuenta_ingreso_id,
                        codigo, nombre_comercial, descripcion_usuario, metodo_calculo, base_calculo,
                        valor_porcentual, valor_fijo, monto_minimo, monto_maximo, sujeto_obligado,
                        forma_cobro, momento_cobro, gravado_iva, gravado_it, precio_incluye_impuesto,
                        orden_aplicacion, activo)
                    SELECT gen_random_uuid(), ?, hecho_generador_id, politica_redondeo_id, cuenta_ingreso_id,
                        codigo, nombre_comercial, descripcion_usuario, metodo_calculo, base_calculo,
                        valor_porcentual, valor_fijo, monto_minimo, monto_maximo, sujeto_obligado,
                        forma_cobro, momento_cobro, gravado_iva, gravado_it, precio_incluye_impuesto OR gravado_iva,
                        orden_aplicacion, activo
                    FROM tarifas.concepto_tarifa WHERE tarifario_id = ?
                    RETURNING id, codigo
                )
                INSERT INTO tarifas.regla_tarifa (
                    id, concepto_tarifa_id, orden, condicion, monto_base_desde, monto_base_hasta,
                    valor_porcentual, valor_fijo, monto_minimo, monto_maximo, vigente_desde, vigente_hasta)
                SELECT gen_random_uuid(), n.id, r.orden, r.condicion, r.monto_base_desde, r.monto_base_hasta,
                    r.valor_porcentual, r.valor_fijo, r.monto_minimo, r.monto_maximo, r.vigente_desde, r.vigente_hasta
                FROM tarifas.regla_tarifa r
                JOIN tarifas.concepto_tarifa a ON a.id = r.concepto_tarifa_id
                JOIN copiados n ON n.codigo = a.codigo
                WHERE a.tarifario_id = ?
                """,
                nuevo,
                anterior,
                anterior);
    }
}
