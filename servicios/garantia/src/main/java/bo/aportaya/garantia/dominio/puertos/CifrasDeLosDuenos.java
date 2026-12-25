package bo.aportaya.garantia.dominio.puertos;

import bo.aportaya.garantia.dominio.CuadreDeDisolucion.Posicion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Las cifras con las que se disuelve un grupo, dadas por quienes las tienen y no por quien pide la disolucion
 * (F1.L2.M04): lo aportado y la posicion de cada participante son de {@code aportes}, lo entregado de {@code entregas}
 * y la masa disponible del mayor ({@code nucleo-financiero}, regla 91.1.5).
 *
 * <p>Vacio = algun dueno no respondio o respondio algo incoherente: quien disuelve falla cerrado y no calcula nada.
 * Los endpoints de los duenos todavia no existen: hoy lo unico que hay es el doble de las pruebas (regla 65).
 */
@FunctionalInterface
public interface CifrasDeLosDuenos {

    Optional<CifrasDelGrupo> de(UUID grupoId);

    record CifrasDelGrupo(
            Dinero totalAportado, Dinero totalEntregado, Dinero masaDisponible, List<Posicion> posiciones) {}
}
