package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que una persona le debe al fondo de garantia de su grupo (H3.S1.M6), segun {@code garantia} (H3.S3.M3).
 *
 * <p>Contrato: {@code deudaConElFondo(participanteId, grupoId, moneda) -> Dinero >= 0}. {@code aportes} no lee la base de
 * {@code garantia} (regla 98.1.1). Vacio significa «no se sabe» (el dueno no respondio o todavia no publica el dato): quien
 * pregunta NO imputa nada al fondo, y el pago sigue su camino (cuota, y lo que sobre a la billetera de la persona), asi que no
 * queda dinero sin aplicar; la imputacion al fondo se corrige cuando el dato exista. Hoy el unico implementador es
 * {@link DeudaConElFondoSinGarantia}: {@code garantia} todavia no expone la deuda.
 */
public interface DeudaConElFondo {

    Optional<Dinero> de(UUID participanteId, UUID grupoId, Moneda moneda);
}
