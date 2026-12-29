package bo.aportaya.publicidad.dominio;

import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import java.util.UUID;

/**
 * CU-162 · lo que un reclamo de entrega le pide a {@code nucleo-financiero} sobre la retencion de la compra (su contrato
 * congelar/resolver): dejarla quieta y, con la decision de dos personas, pagarla al negocio o devolverla. La plata no pasa por aca.
 */
public interface RetencionEnReclamo {

    /** Con el reclamo abierto la retencion no vence ni se cancela. Repetirlo con el mismo reclamo responde igual. */
    Respuesta congelar(UUID retencionId, UUID reclamoId, String clave);

    /** {@code aFavorDe}: NEGOCIO o CLIENTE. Ocurre una sola vez; la decision contraria se rechaza. */
    Respuesta resolver(UUID retencionId, UUID reclamoId, String aFavorDe, String clave);
}
