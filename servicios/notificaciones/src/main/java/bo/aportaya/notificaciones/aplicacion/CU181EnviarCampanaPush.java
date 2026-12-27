package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.PermisosDeAvisosComerciales;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush.AvisoPush;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import bo.aportaya.notificaciones.infraestructura.CampanaPushRepositorio;
import bo.aportaya.notificaciones.infraestructura.DestinatarioDeCampanaRepositorio;
import bo.aportaya.notificaciones.infraestructura.DestinatarioDeCampanaRepositorio.Envio;
import bo.aportaya.notificaciones.infraestructura.DestinatarioDeCampanaRepositorio.Reservado;
import bo.aportaya.notificaciones.infraestructura.push.CanalesDePush;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-181 · mandar una campana aprobada: reanudable y una vez por persona.
 *
 * <p>La lista de personas se fija al empezar y vive en la base, con unicidad por campana y persona. Cada vuelta reserva un
 * lote ({@code SKIP LOCKED}), le pregunta a {@code identidad} quienes de ese lote lo permiten hoy —sin respuesta no se
 * manda nada— y, por persona: (1) en una transaccion, con un candado de esa persona, vuelve a mirar el permiso, el telefono
 * y el tope, y cuenta el intento; (2) llama al proveedor fuera de la transaccion; (3) anota el resultado. Si el proceso
 * muere antes de (2), la reserva vence y otro lo retoma.
 *
 * <p><b>Ante la duda, un aviso de menos (ADR-086):</b> si muere entre (2) y (3), o el proveedor no contesta, no se sabe si
 * sono: queda «sin confirmar», no se repite y cuenta para el tope. El aviso vence cuando empieza el proximo descanso.
 */
@Service
public class CU181EnviarCampanaPush {

    private static final Logger LOG = LoggerFactory.getLogger(CU181EnviarCampanaPush.class);
    private static final String SIN_CONFIRMAR = "SIN_CONFIRMAR";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a1c");

    /** Cuanto vale lo que contesto identidad: es el atraso maximo entre retirar el permiso y dejar de recibir. */
    static final Duration VIGENCIA_DE_LA_CONSULTA = Duration.ofMinutes(1);

    private static final Duration ESPERA_SIN_RESPUESTA_DEL_DUENO = Duration.ofMinutes(1);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CampanaPushRepositorio campanas;
    private final DestinatarioDeCampanaRepositorio destinatarios;
    private final PermisosDeAvisosComerciales permisos;
    private final ProveedorDePush proveedor;
    private final CanalesDePush canales;
    private final CampanaEnBandeja bandeja;
    private final Reloj reloj;
    private final Duration reserva;
    private final int maxIntentos;

    public CU181EnviarCampanaPush(
            Datos datos,
            PlatformTransactionManager transacciones,
            CampanaPushRepositorio campanas,
            DestinatarioDeCampanaRepositorio destinatarios,
            PermisosDeAvisosComerciales permisos,
            ProveedorDePush proveedor,
            CanalesDePush canales,
            CampanaEnBandeja bandeja,
            Reloj reloj,
            @Value("${aportaya.notificaciones.campanas.reserva}") Duration reserva,
            @Value("${aportaya.notificaciones.campanas.max-intentos}") int maxIntentos) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.campanas = campanas;
        this.destinatarios = destinatarios;
        this.permisos = permisos;
        this.proveedor = proveedor;
        this.canales = canales;
        this.bandeja = bandeja;
        this.reloj = reloj;
        this.reserva = reserva;
        this.maxIntentos = maxIntentos;
    }

    /** Las aprobadas a las que les llego la hora pasan a enviarse, con su lista de personas fija. */
    public int prepararLasQueTocan() {
        return en(dsl -> {
            var tocan = campanas.porPreparar(dsl, ahora());
            for (var c : tocan) {
                int personas = destinatarios.preparar(dsl, c.id(), c.publico());
                campanas.empezar(dsl, c.id(), ahora());
                LOG.info("campana {}: empieza con {} personas", c.id(), personas);
            }
            return tocan.size();
        });
    }

    /** Una vuelta. Devuelve cuantas personas proceso; cero si no hay nadie o es horario de descanso. */
    public int enviarLote(int cuantos) {
        if (enDescanso()) {
            return 0;
        }
        OffsetDateTime marca = ahora().plus(reserva);
        int tope = Math.min(cuantos, PermisosDeAvisosComerciales.PERSONAS_POR_CONSULTA);
        List<Reservado> lote = en(dsl -> destinatarios.reservar(dsl, tope, ahora(), marca));
        int hechos = 0;
        Consulta consulta = null;
        for (int i = 0; i < lote.size(); i++) {
            if (consulta == null || consulta.vencio(reloj.ahora())) {
                consulta = preguntar(lote.subList(i, lote.size()));
                if (consulta == null) {
                    break;
                }
            }
            UUID id = lote.get(i).id();
            boolean permite = consulta.permiten().contains(lote.get(i).usuarioId());
            try {
                if (enviarUno(id, marca, permite)) {
                    hechos++;
                }
            } catch (RuntimeException fallo) {
                // Uno que falla no corta el lote: su reserva vence y se retoma.
                LOG.warn("campana: el envio {} fallo y se retoma despues", id, fallo);
            }
        }
        en(dsl -> campanas.finalizarCompletas(dsl, ahora()));
        return hechos;
    }

    /** Nulo si identidad no contesto: esas personas vuelven a la fila. Un retiro demorado no puede terminar en un aviso. */
    private Consulta preguntar(List<Reservado> faltan) {
        Instant hora = reloj.ahora();
        try {
            var personas = faltan.stream().map(Reservado::usuarioId).collect(Collectors.toSet());
            return new Consulta(permisos.vigentes(personas, UUID.randomUUID()), hora);
        } catch (DuenoNoDisponible | RespuestaFueraDeContrato sinRespuesta) {
            LOG.warn("campana: {} personas esperan, no se pudo confirmar su permiso", faltan.size(), sinRespuesta);
            OffsetDateTime despues = ahora().plus(ESPERA_SIN_RESPUESTA_DEL_DUENO);
            hacer(dsl -> faltan.forEach(f -> destinatarios.esperar(dsl, f.id(), despues)));
            return null;
        }
    }

    private record Consulta(Set<UUID> permiten, Instant hora) {
        boolean vencio(Instant ahora) {
            return !ahora.isBefore(hora.plus(VIGENCIA_DE_LA_CONSULTA));
        }
    }

    private boolean enviarUno(UUID id, OffsetDateTime marca, boolean permite) {
        Optional<Listo> listo = en(dsl -> decidir(dsl, id, marca, permite));
        if (listo.isEmpty()) {
            return false;
        }
        Envio envio = listo.get().envio();
        var entrega = proveedor.entregar(
                listo.get().telefono(),
                "campana:" + envio.id(),
                new AvisoPush(
                        envio.titulo(),
                        envio.cuerpo(),
                        Map.of("envioId", envio.id().toString(), "ruta", envio.ruta(), "tipo", "campana"),
                        Optional.of(listo.get().vence())));
        switch (entrega.estado()) {
            case ENTREGADO -> hacer(dsl -> destinatarios.aceptado(dsl, id, ahora()));
            case TOKEN_INVALIDO -> {
                canales.marcarNoAlcanzable(listo.get().telefono());
                hacer(dsl -> {
                    destinatarios.noSalio(dsl, id);
                    destinatarios.cerrar(dsl, id, "FALLIDO", "TELEFONO_INVALIDO");
                });
            }
            case SIN_RESPUESTA -> hacer(dsl -> destinatarios.cerrar(dsl, id, "FALLIDO", SIN_CONFIRMAR));
            case NO_DISPONIBLE, CON_ERROR -> {
                int intento = envio.intentos() + 1;
                boolean seguroQueNo = entrega.estado() == ProveedorDePush.Estado.NO_DISPONIBLE;
                hacer(dsl -> {
                    if (seguroQueNo) {
                        destinatarios.noSalio(dsl, id);
                    }
                    if (intento >= maxIntentos) {
                        destinatarios.cerrar(dsl, id, "FALLIDO", "PROVEEDOR_NO_DISPONIBLE");
                    } else {
                        destinatarios.devolver(dsl, id, ahora().plusMinutes(1L << intento));
                    }
                });
            }
        }
        return true;
    }

    /** Las puertas, en el momento de mandar. Vacio si no sale (y ya quedo anotado por que). */
    private Optional<Listo> decidir(DSLContext dsl, UUID id, OffsetDateTime marca, boolean permite) {
        var reclamado = destinatarios.reclamado(dsl, id, marca);
        if (reclamado.isEmpty()) {
            return Optional.empty();
        }
        Envio e = reclamado.get();
        if (e.enCamino()) {
            destinatarios.cerrar(dsl, id, "FALLIDO", SIN_CONFIRMAR);
            return Optional.empty();
        }
        if (!"ENVIANDO".equals(e.estadoDeLaCampana()) || enDescanso()) {
            // La pausaron o empezo el descanso con el lote en la mano: vuelve a la fila.
            destinatarios.esperar(dsl, id, null);
            return Optional.empty();
        }
        destinatarios.bloquearPersona(dsl, e.usuarioId());
        Optional<String> telefono =
                permite ? destinatarios.telefonoSiSigueDeAcuerdo(dsl, e.usuarioId()) : Optional.empty();
        if (telefono.isEmpty()) {
            destinatarios.cerrar(dsl, id, "OMITIDO", "SIN_PERMISO_O_TELEFONO");
            return Optional.empty();
        }
        var politica = campanas.politica(dsl, ahora());
        if (destinatarios.enviadosDesde(dsl, e.usuarioId(), id, politica.inicioDeVentana(ahora()))
                >= politica.maximoEnvios()) {
            destinatarios.cerrar(dsl, id, "OMITIDO", "TOPE_DE_FRECUENCIA");
            return Optional.empty();
        }
        destinatarios.contarIntento(dsl, id, ahora());
        bandeja.guardar(dsl, e, ahora());
        return Optional.of(new Listo(e, telefono.get(), politica.proximoDescanso(reloj.ahora())));
    }

    private record Listo(Envio envio, String telefono, Instant vence) {}

    private boolean enDescanso() {
        return en(dsl -> campanas.politica(dsl, ahora())).enDescanso(reloj.ahora());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }

    private void hacer(java.util.function.Consumer<DSLContext> paso) {
        en(dsl -> {
            paso.accept(dsl);
            return true;
        });
    }

    private <R> R en(Function<DSLContext, R> paso) {
        ContextoSesion sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> datos.conContexto(sistema, paso::apply));
    }
}
