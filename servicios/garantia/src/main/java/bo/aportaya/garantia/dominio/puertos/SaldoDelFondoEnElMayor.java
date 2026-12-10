package bo.aportaya.garantia.dominio.puertos;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;

/**
 * F3.S3.M7 · el saldo del fondo de un grupo, LEIDO DEL MAYOR (regla 91.1.5): el dueño es {@code nucleo-financiero}
 * (regla 98.1.1, garantia no lee su base). Contrato: {@code saldoDelFondo(grupoId, moneda) → Dinero}, o vacio si el dueño
 * no pudo responder (caido, tiempo agotado, respuesta ilegible): vacio NUNCA se lee como cero ni como solvente.
 *
 * <p>Hoy solo existe un doble en las pruebas; el adaptador HTTP real queda pendiente de verificar contra el dueño.
 */
public interface SaldoDelFondoEnElMayor {

    Optional<Dinero> saldoDelFondo(UUID grupoId, Moneda moneda);
}
