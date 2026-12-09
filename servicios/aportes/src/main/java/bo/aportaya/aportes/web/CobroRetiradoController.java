package bo.aportaya.aportes.web;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * La ruta de {@code cobrarAporte}, retirada por decision del dueno (D28). Ya no esta en el OpenAPI ni en los clientes
 * generados: solo queda montada para que una app vieja reciba un {@code 410} que dice que actualice, en vez de un
 * {@code 404} mudo. No lee el cuerpo, no mira la obligacion y no acredita nada (regla 91.3): cobrar es
 * {@code pagarCuotaConSaldo}.
 *
 * <p>Pide la misma sesion que la operacion que reemplaza: sin token es 401 y sin permiso 403, como siempre; el 410 es
 * para quien podia cobrar y todavia llama a la ruta vieja.
 */
@RestController
@RequestMapping("/aportes/obligaciones/{obligacionId}/pagos")
class CobroRetiradoController {

    @PostMapping
    @Permiso("BILLETERA_OPERAR")
    void cobrarAporteRetirada() {
        throw new OperacionRetirada(
                CodigoError.de(21, 11),
                "Esta version de la app ya no puede pagar cuotas: actualizala para pagar con tu saldo.");
    }
}
