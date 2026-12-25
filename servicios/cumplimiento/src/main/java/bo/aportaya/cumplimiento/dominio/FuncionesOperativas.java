package bo.aportaya.cumplimiento.dominio;

import java.util.Set;

/** Lo que hace quien opera el negocio y no puede hacer quien lo controla (CU-49, R-SEG-04), por permiso. */
public final class FuncionesOperativas {

    public static final Set<String> QUE_NO_EJERCE_EL_OFICIAL = Set.of(
            // Mover, acreditar o conciliar fondos.
            "ENTREGA_EJECUTAR",
            "RECARGA_ACREDITAR",
            "CUSTODIA_CONCILIAR",
            "CONTABILIDAD_ERP_PAGAR",
            "CONTABILIDAD_ERP_COBRAR",
            "CONTABILIDAD_ERP_CUENTAS_POR_PAGAR",
            "PROVEEDOR_PAGO_REGISTRAR",
            "PROVEEDOR_PAGO_ACTIVAR",
            "INVERSIONES_PROCESAR",
            "INVERSIONES_APROBAR",
            "REVERSO_AUTORIZAR",
            "LIQUIDACION_COMISIONES_CERRAR",
            "PUBLICIDAD_LIQUIDAR",
            // Fijar precios y vender.
            "TARIFARIO_ADMINISTRAR",
            "TARIFARIO_PUBLICAR",
            "PUBLICIDAD_ANUNCIANTES",
            "PUBLICIDAD_APROBAR_CAMPANA",
            // Operar los grupos.
            "ORGANIZADORES_ADMINISTRAR",
            "GRUPO_ADMINISTRADOR_SUSTITUIR",
            "GRUPO_SUSTITUCION_APROBAR");

    private FuncionesOperativas() {}
}
