package bo.aportaya.conversaciones.aplicacion.soporte;

/** Si quien hace la peticion tiene la cuenta suspendida (CU-134). Lo dice su sesion; el motivo no se sabe ni se pregunta. */
@FunctionalInterface
public interface CuentaSuspendida {

    boolean ahora();
}
