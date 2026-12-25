package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.BancoPagador;
import bo.aportaya.plataforma.pruebas.ContratoDelBancoPagador;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** El doble de los ambientes de prueba cumple el contrato de un banco. En memoria: no hay respuesta que perder. */
class DesembolsosProveedorLocalContratoTest implements ContratoDelBancoPagador {

    private final DesembolsosProveedorLocal local = new DesembolsosProveedorLocal();
    private final Set<UUID> claves = new HashSet<>();

    /** Anota cada clave que se le pide, para contar de su lado las que conoce. */
    private final BancoPagador banco = new BancoPagador() {
        @Override
        public void pedir(Salida salida) {
            claves.add(salida.clave());
            local.pedir(salida);
        }

        @Override
        public Optional<Respuesta> consultar(UUID clave) {
            return local.consultar(clave);
        }
    };

    @Override
    public BancoPagador banco() {
        return banco;
    }

    @Override
    public void termina(UUID clave, boolean pagada) {
        local.terminar(clave, pagada);
    }

    @Override
    public boolean pierdeLaProximaRespuesta() {
        return false;
    }

    @Override
    public int operaciones() {
        return (int) claves.stream().filter(c -> local.consultar(c).isPresent()).count();
    }
}
