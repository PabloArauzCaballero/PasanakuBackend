package bo.aportaya.publicidad.socios;

import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio;
import bo.aportaya.publicidad.socios.dominio.DocumentosEnKyc;
import bo.aportaya.publicidad.socios.dominio.KycDeIdentidad;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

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
        /** Corre dentro de {@code cribar}, en la ventana de la llamada remota (para intercalar otra operacion). */
        Runnable durante = () -> {};

        /** Como la clave foranea del real: el representante tiene que ser una cuenta de identidad (P1 de T2). */
        Predicate<UUID> esUnaCuenta = id -> true;

        final Map<String, Cribado> porClave = new HashMap<>();
        final List<Pedido> pedidos = new ArrayList<>();
        /** El resultado de una persona puntual, por su documento (los beneficiarios finales). */
        final Map<String, String> porDocumento = new HashMap<>();

        /** Si cumplimiento avisa que cotejo contra listas inventadas. */
        boolean simuladas = false;

        @Override
        public Optional<Cribado> cribar(Pedido pedido, String clave) {
            if (caida) {
                return Optional.empty();
            }
            pedidos.add(pedido);
            durante.run();
            var representante = pedido.representante();
            if (representante != null
                    && (representante.nombre() == null || representante.nombre().isBlank())) {
                return Optional.empty(); // como el real: sin nombre, 422 AP-CU143-12 (E7, C3)
            }
            if (representante != null && !esUnaCuenta.test(representante.usuarioId())) {
                return Optional.empty();
            }
            String r = pedido.beneficiario() == null
                    ? resultado
                    : porDocumento.getOrDefault(pedido.beneficiario().documento(), "SIN_COINCIDENCIA");
            return Optional.of(porClave.computeIfAbsent(clave, c -> new Cribado(UUID.randomUUID(), r, simuladas)));
        }
    }

    static final class Nucleo implements CuentaDelNegocio {
        Cuenta cuenta = Cuenta.leida("****4321", "VERIFICADO");

        @Override
        public Cuenta deSocio(UUID socioId) {
            return cuenta;
        }
    }

    /**
     * kyc {@code compararDocumento}: correcto (los documentos de cada persona, comparados enteros), limite (la persona sin
     * documento comparable: SIN_COMPARAR) e invalido (no responde, o tarda lo que diga {@link #demora}).
     */
    static final class DocumentosDeKyc implements DocumentosEnKyc {
        final Map<UUID, String> documentos = new HashMap<>();
        final List<List<String>> pedidos = java.util.Collections.synchronizedList(new ArrayList<>());
        volatile boolean caido;
        volatile Runnable demora = () -> {};

        @Override
        public Optional<Comparacion> comparar(UUID usuarioId, List<String> declarados) {
            pedidos.add(List.copyOf(declarados));
            demora.run();
            if (caido) {
                return Optional.empty();
            }
            String suyo = documentos.get(usuarioId);
            if (suyo == null) {
                return Optional.of(Comparacion.SIN_COMPARAR);
            }
            return Optional.of(declarados.contains(suyo) ? Comparacion.IGUAL : Comparacion.DISTINTO);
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
        public String guardarEscribiendo(String carpeta, Escritura contenido, String tipoMime) {
            var salida = new java.io.ByteArrayOutputStream();
            try {
                contenido.en(salida);
            } catch (java.io.IOException imposible) {
                throw new java.io.UncheckedIOException(imposible);
            }
            return guardar(carpeta, salida.toByteArray(), tipoMime);
        }

        @Override
        public byte[] leer(String claveObjeto) {
            if (caido) {
                throw new AlmacenNoDisponible("almacen de prueba caido", null);
            }
            if (!objetos.containsKey(claveObjeto)) {
                throw new ArchivoInexistente(null);
            }
            return objetos.get(claveObjeto).clone();
        }
    }

    /**
     * identidad {@code /usuarios-de-socio}: correcto (la misma clave devuelve el mismo usuario y NO manda otro correo; el
     * invitado queda con la invitacion pendiente), limite (el correo ya tenia cuenta; ya activo su acceso) e invalido
     * (caida → NO_DISPONIBLE; rechazo con su codigo; persona que no existe). El KYC sale de {@link Identidad#niveles}.
     */
    static final class Accesos implements AccesosDeIdentidad {
        final Identidad kyc;
        final Map<String, UUID> porClave = new java.util.concurrent.ConcurrentHashMap<>();
        final Map<String, UUID> porCorreo = new java.util.concurrent.ConcurrentHashMap<>();
        final Map<UUID, EstadoDeAcceso> estados = new java.util.concurrent.ConcurrentHashMap<>();
        final List<String> correosEnviados = java.util.Collections.synchronizedList(new ArrayList<>());
        final List<UUID> revocados = java.util.Collections.synchronizedList(new ArrayList<>());
        boolean caida;
        String rechazo;
        /** El nombre y el apellido de una persona puntual; las demas se llaman todas igual. */
        final Map<UUID, List<String>> nombres = new java.util.concurrent.ConcurrentHashMap<>();
        /** Corre justo antes de contestar una invitacion: para que dos lleguen juntas a la segunda mitad. */
        volatile Runnable antesDeContestar = () -> {};

        Accesos(Identidad kyc) {
            this.kyc = kyc;
        }

        @Override
        public Invitacion invitar(Invitado invitado, UUID socioId, String clave) {
            if (caida) {
                return Invitacion.noDisponible();
            }
            if (rechazo != null) {
                return Invitacion.rechazada(rechazo);
            }
            if (porClave.containsKey(clave)) {
                return Invitacion.hecha(porClave.get(clave), true);
            }
            UUID u = porCorreo.computeIfAbsent(invitado.correo(), c -> {
                UUID nuevo = BaseDeSocios.usuario();
                estados.put(nuevo, EstadoDeAcceso.INVITACION_PENDIENTE);
                return nuevo;
            });
            porClave.put(clave, u);
            boolean enviada = estados.getOrDefault(u, EstadoDeAcceso.ACTIVO) != EstadoDeAcceso.ACTIVO;
            if (enviada) {
                correosEnviados.add(clave);
            }
            antesDeContestar.run();
            return Invitacion.hecha(u, enviada);
        }

        @Override
        public Invitacion reenviar(UUID usuarioId, UUID socioId, String clave) {
            if (caida) {
                return Invitacion.noDisponible();
            }
            boolean enviada = estados.getOrDefault(usuarioId, EstadoDeAcceso.ACTIVO) != EstadoDeAcceso.ACTIVO;
            if (enviada && porClave.putIfAbsent(clave, usuarioId) == null) {
                correosEnviados.add(clave);
            }
            return Invitacion.hecha(usuarioId, enviada);
        }

        @Override
        public boolean revocar(UUID usuarioId, String clave) {
            if (caida) {
                return false;
            }
            revocados.add(usuarioId);
            return true;
        }

        @Override
        public Optional<List<Persona>> consultar(java.util.Collection<UUID> ids) {
            if (caida || kyc.caida) {
                return Optional.empty();
            }
            return Optional.of(
                    ids.stream().filter(BaseDeSocios::existe).map(this::persona).toList());
        }

        @Override
        public Busqueda buscar(String correo) {
            if (caida || kyc.caida) {
                return new Busqueda(Desenlace.NO_DISPONIBLE, null);
            }
            UUID u = porCorreo.get(correo);
            return u == null ? new Busqueda(Desenlace.RECHAZADO, null) : new Busqueda(Desenlace.HECHO, persona(u));
        }

        private Persona persona(UUID u) {
            var nombre = nombres.getOrDefault(u, List.of("Prueba Sintetica", "Socios"));
            return new Persona(
                    u,
                    nombre.get(0),
                    nombre.get(1),
                    "p***@ejemplo.bo",
                    kyc.niveles.getOrDefault(u, "NINGUNO"),
                    estados.getOrDefault(u, EstadoDeAcceso.ACTIVO),
                    null);
        }
    }
}
