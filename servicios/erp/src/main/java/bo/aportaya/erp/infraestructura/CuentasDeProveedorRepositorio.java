package bo.aportaya.erp.infraestructura;

import bo.aportaya.erp.dominio.CuentaBancaria;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** {@code cuenta_de_proveedor} y su resolucion: solo se agrega. Las reglas son R-CTB-60, en la base. */
@Repository
public class CuentasDeProveedorRepositorio {

    /** Las ultimas, de la mas nueva a la mas vieja. El numero cifrado no sale del servicio. */
    public List<CuentaBancaria> ultimas(DSLContext dsl, UUID terceroId, UUID sesion) {
        return dsl.fetch(
                        """
                SELECT c.id, c.entidad_financiera, c.tipo_cuenta, c.numero_enmascarado, c.moneda, c.motivo, c.propuesta_en,
                       c.propuesta_por = ? AS propuesta_por_la_sesion, r.pagable_desde,
                       CASE WHEN r.resultado IS NULL THEN 'PENDIENTE' WHEN r.resultado = 'DESCARTADA' THEN 'DESCARTADA'
                            WHEN c.id <> erp.fn_ctb_cuenta_vigente(c.tercero_comercial_id) THEN 'REEMPLAZADA'
                            WHEN r.pagable_desde > clock_timestamp() THEN 'EN_ESPERA' ELSE 'VIGENTE' END AS estado
                  FROM erp.cuenta_de_proveedor c
                  LEFT JOIN erp.resolucion_de_cuenta_de_proveedor r ON r.cuenta_de_proveedor_id = c.id
                 WHERE c.tercero_comercial_id = ?
                 ORDER BY c.propuesta_en DESC, c.id DESC LIMIT 20
                """,
                        sesion,
                        terceroId)
                .map(f -> new CuentaBancaria(
                        f.get("id", UUID.class),
                        new CuentaBancaria.Datos(
                                f.get("entidad_financiera", String.class),
                                f.get("tipo_cuenta", String.class),
                                f.get("moneda", String.class),
                                f.get("motivo", String.class)),
                        f.get("numero_enmascarado", String.class),
                        f.get("estado", String.class),
                        f.get("propuesta_en", OffsetDateTime.class),
                        f.get("propuesta_por_la_sesion", Boolean.class),
                        Optional.ofNullable(f.get("pagable_desde", OffsetDateTime.class))));
    }

    public void proponer(
            DSLContext dsl,
            UUID id,
            UUID terceroId,
            CuentaBancaria.Datos datos,
            CuentaBancaria.Protegido numero,
            UUID propuestaPor,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO erp.cuenta_de_proveedor
                    (id, tercero_comercial_id, entidad_financiera, tipo_cuenta, numero_cuenta_cifrado, version_llave,
                     numero_enmascarado, moneda, motivo, propuesta_por, propuesta_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::timestamptz)
                """,
                id,
                terceroId,
                datos.entidad(),
                datos.tipo(),
                numero.cifrado(),
                (short) numero.versionLlave(),
                numero.enmascarado(),
                datos.moneda(),
                datos.motivo(),
                propuestaPor,
                ahora);
    }

    /** El numero cifrado, solo para cotejarlo dentro del servicio. */
    public Optional<String> cifrado(DSLContext dsl, UUID terceroId, UUID cuentaId) {
        return dsl
                .fetch(
                        "SELECT numero_cuenta_cifrado FROM erp.cuenta_de_proveedor WHERE id = ? AND tercero_comercial_id = ?",
                        cuentaId,
                        terceroId)
                .stream()
                .findFirst()
                .map(f -> f.get(0, String.class));
    }

    /** Falso si no es de ese proveedor, no existe o ya se respondio. */
    public boolean resolver(
            DSLContext dsl,
            UUID terceroId,
            UUID cuentaId,
            Optional<OffsetDateTime> pagableDesde,
            UUID resueltaPor,
            OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO erp.resolucion_de_cuenta_de_proveedor
                               (id, cuenta_de_proveedor_id, resultado, resuelta_por, resuelta_en, pagable_desde)
                        SELECT ?, c.id, ?, ?, ?::timestamptz, ?::timestamptz
                          FROM erp.cuenta_de_proveedor c WHERE c.id = ? AND c.tercero_comercial_id = ?
                        ON CONFLICT (cuenta_de_proveedor_id) DO NOTHING
                        """,
                        UUID.randomUUID(),
                        pagableDesde.isPresent() ? "CONFIRMADA" : "DESCARTADA",
                        resueltaPor,
                        ahora,
                        pagableDesde.orElse(null),
                        cuentaId,
                        terceroId)
                == 1;
    }
}
