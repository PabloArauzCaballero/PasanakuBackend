package bo.aportaya.publicidad.socios;

import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio;
import bo.aportaya.publicidad.socios.dominio.KycDeIdentidad;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * DOBLES DECLARADOS (regla 65) de los colaboradores de CU-143 que no son de publicidad: identidad
 * ({@code consultarNivelKyc}), cumplimiento ({@code cribarContraparte}), nucleo ({@code consultarCuentaBancariaDeSocio})
 * y el almacen de objetos. Cada uno responde lo que la prueba fija en sus tres niveles: correcto (el valor esperado),
 * limite (el borde: nivel justo, cribado DESCARTADA, cuenta PENDIENTE) e invalido (no responde → NO_DISPONIBLE / vacio).
 * Lo verificado contra estos dobles queda pendiente de verificar contra los servicios reales (REPORTE, «No cubierto»).
 */
final class DoblesDeSocios {

    private DoblesDeSocios() {}

    static final class Identidad implements KycDeIdentidad {
        final Map<UUID, String> niveles = new HashMap<>();
        boolean caida;
        int consultas;

        @Override
        public Nivel nivelDe(UUID usuarioId) {
            consultas++;
            if (caida) {
                return Nivel.noDisponible();
            }
            String n = niveles.get(usuarioId);
            return n == null ? Nivel.inexistente() : Nivel.leido(n);
        }
    }

    static final class Cumplimiento implements CribadoDeCumplimiento {
        String resultado = "SIN_COINCIDENCIA";
        boolean caida;
        final Map<String, Cribado> porClave = new HashMap<>();
        final List<Pedido> pedidos = new ArrayList<>();

        @Override
        public Optional<Cribado> cribar(Pedido pedido, String clave) {
            if (caida) {
                return Optional.empty();
            }
            pedidos.add(pedido);
            return Optional.of(porClave.computeIfAbsent(clave, c -> new Cribado(UUID.randomUUID(), resultado)));
        }
    }

    static final class Nucleo implements CuentaDelNegocio {
        Cuenta cuenta = Cuenta.leida("****4321", "VERIFICADO");

        @Override
        public Cuenta deSocio(UUID socioId) {
            return cuenta;
        }
    }

    static final class Almacen implements AlmacenDelSocio {
        final Map<String, byte[]> objetos = new HashMap<>();
        boolean caido;

        @Override
        public String guardar(String carpeta, byte[] datos, String tipoMime) {
            if (caido) {
                throw new AlmacenNoDisponible("almacen de prueba caido", null);
            }
            String clave = carpeta + "/" + UUID.randomUUID();
            objetos.put(clave, datos.clone());
            return clave;
        }

        @Override
        public byte[] leer(String claveObjeto) {
            if (caido || !objetos.containsKey(claveObjeto)) {
                throw new AlmacenNoDisponible("almacen de prueba sin el objeto", null);
            }
            return objetos.get(claveObjeto).clone();
        }
    }
}
