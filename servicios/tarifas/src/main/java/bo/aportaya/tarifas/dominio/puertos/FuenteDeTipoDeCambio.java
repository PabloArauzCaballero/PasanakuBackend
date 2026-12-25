package bo.aportaya.tarifas.dominio.puertos;

import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import java.time.LocalDate;
import java.util.Optional;

/**
 * De donde sale el tipo de cambio oficial (D14). Es un puerto porque la fuente se CONFIGURA (hoy el BCB, cargado en
 * {@code catalogo.tipo_cambio} con su procedencia): si manana cambia, cambia el adaptador, no el calculo.
 *
 * <p>Responde la ultima cotizacion de la fuente con {@code fecha <= hasta}, o vacio si no hay ninguna. NO inventa un
 * valor por omision: quien lo consume falla cerrado.
 */
@FunctionalInterface
public interface FuenteDeTipoDeCambio {

    Optional<TipoDeCambioOficial> oficial(Moneda origen, Moneda destino, LocalDate hasta);
}
