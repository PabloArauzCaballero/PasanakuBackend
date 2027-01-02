package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-80 · Despachar una notificacion.
 *
 * <p>**Sin endpoint**: lo llama el consumidor de los eventos del ciclo ({@link AvisosDelCiclo}). Que un aviso se pueda
 * disparar por API seria una puerta para mandar mensajes a nombre de la entidad sin que ningun evento lo respalde.
 *
 * <p>Las puertas (canal encendido, verificado, no suprimido, con proveedor y con plantilla aprobada) y lo que se
 * escribe al pasarlas viven en {@link DespachoDeAviso}. Aca se decide CUANDO: todo en UNA transaccion — la
 * {@code notificacion}, la bandeja (por todo canal, una por hecho: D-15), el envio en {@code cola_envio} (paso 5) y el evento del
 * outbox — o nada.
 *
 * <p>{@code IN_APP} no exige {@code canal_vinculado}: la bandeja es la cuenta misma (decision D-3 de EJEC-12). La baja
 * igual se respeta: se mira sobre todos los canales del usuario, como hace {@code tg_notificacion_supresion}.
 *
 * <p>Un aviso que depende de que OTRO servicio confirme el hecho (el aporte «acreditado» que el mayor todavia no
 * aplico, regla 91.3) se {@link #prepararEn prepara} en {@code CREADA} y recien se {@link #confirmarEn confirma} —con
 * las puertas evaluadas en ese momento— o se {@link #cancelarEn cancela}.
 */
@Service
public class CU80DespacharNotificacion {

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();
    // B-06 (EJEC-2) + B-42 (EJEC-12), fusion 2026-12-02: el idioma de la plantilla ya no se elige aca. Lo pide
    // DespachoDeAviso con el idioma BASE ("es") y PlantillaRepositorio acepta la variante regional sembrada ("es-BO",
    // infra/seeders/minimos/15-eventos-y-plantillas.json); la exacta gana. Cubre lo que B-06 resolvia con "es-BO" aca.

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final SupresionRepositorio supresiones;
    private final DespachoDeAviso despacho;
    private final Reloj reloj;
    private final VentanaDeEnvio ventana;

    public CU80DespacharNotificacion(
            Datos datos,
            NotificacionRepositorio notificaciones,
            SupresionRepositorio supresiones,
            DespachoDeAviso despacho,
            Reloj reloj,
            VentanaDeEnvio ventana) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.supresiones = supresiones;
        this.despacho = despacho;
        this.reloj = reloj;
        this.ventana = ventana;
    }

    @Transactional
    public SalidaDespacho ejecutar(EntradaDespacho entrada, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> despacharEn(dsl, entrada, ctx));
    }

    /** CU-80 dentro de la transaccion y el contexto de quien llama (el consumidor ya los abrio). */
    public SalidaDespacho despacharEn(DSLContext dsl, EntradaDespacho entrada, ContextoSesion ctx) {
        return despachar(dsl, entrada, ctx, Optional.empty());
    }

    /**
     * Como {@link #despacharEn}, a una casilla que ya no es la vigente (el correo de antes). Sale por la misma cola, con
     * sus reintentos.
     */
    SalidaDespacho despacharACasillaEn(DSLContext dsl, EntradaDespacho entrada, String casilla, ContextoSesion ctx) {
        return despachar(
                dsl, entrada, ctx, Optional.of(new NotificacionRepositorio.CanalDestino(null, casilla)));
    }

    private SalidaDespacho despachar(
            DSLContext dsl,
            EntradaDespacho entrada,
            ContextoSesion ctx,
            Optional<NotificacionRepositorio.CanalDestino> casilla) {
        OffsetDateTime ahora = reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
        DespachoDeAviso.Paso paso = despacho.puertas(dsl, entrada, ctx, ahora, casilla);
        if (paso.salida() != null) {
            return paso.salida();
        }
        VentanaDeEnvio.Decision cuando = ventana.decidir(ahora, paso.saleYa());
        var registro = notificaciones.registrar(
                dsl,
                entrada.destinatarioId(),
                entrada.eventoDominioId(),
                paso.evento().prioridad(),
                "{}",
                entrada.claveDeduplicacion(),
                cuando.ahora() ? "EN_COLA" : "PROGRAMADA",
                cuando.ahora() ? ahora : cuando.reprogramadaPara(),
                UUID.fromString(ctx.traza().id()),
                ahora);
        // AP-CU80-04: otra replica (o el mismo evento otra vez) ya lo registro. No es falla.
        if (!registro.esNueva()) {
            return new SalidaDespacho(registro.id(), null, "SUPRIMIDA", "Ese aviso ya estaba despachado.", null);
        }
        return despacho.materializar(dsl, registro.id(), entrada, paso, cuando, ctx, ahora);
    }

    /**
     * Deja el aviso en {@code CREADA}, sin bandeja ni envio, a la espera de que otro servicio confirme el hecho.
     * Idempotente por {@code claveDeduplicacion}. Las puertas se evaluan al confirmar, no aca.
     */
    public Optional<UUID> prepararEn(DSLContext dsl, EntradaDespacho entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
        var evento = despacho.eventoDe(dsl, entrada);
        // Un no obligatorio de alguien dado de baja ni se prepara: la base rechazaria el INSERT (R-NOT-03).
        if (!entrada.esObligatorio()
                && !evento.esObligatorio()
                && supresiones.estaSuprimidoElUsuario(dsl, entrada.destinatarioId(), evento.categoria())) {
            return Optional.empty();
        }
        Map<String, Object> contexto = new HashMap<>();
        contexto.put("canal", entrada.canal());
        contexto.put("plantillaCodigo", entrada.plantillaCodigo());
        contexto.put("variables", entrada.variables());
        contexto.put("esObligatorio", entrada.esObligatorio());
        return Optional.of(notificaciones
                .registrar(
                        dsl,
                        entrada.destinatarioId(),
                        entrada.eventoDominioId(),
                        evento.prioridad(),
                        aJson(contexto),
                        entrada.claveDeduplicacion(),
                        "CREADA",
                        ahora,
                        UUID.fromString(ctx.traza().id()),
                        ahora)
                .id());
    }

    /**
     * Confirma las notificaciones {@code CREADA} de un hecho: cada una pasa por las puertas y, si las pasa, se
     * materializa (bandeja, envio, cola). Las ya confirmadas no se tocan: confirmar dos veces deja un solo envio.
     */
    public List<SalidaDespacho> confirmarEn(DSLContext dsl, String prefijoDelHecho, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
        List<SalidaDespacho> salidas = new ArrayList<>();
        List<EntradaYPendiente> pendientes = new ArrayList<>();
        for (var p : notificaciones.pendientesDe(dsl, prefijoDelHecho)) {
            EntradaDespacho e = entradaDe(p);
            pendientes.add(new EntradaYPendiente(e, p, despacho.eventoDe(dsl, e).cadenaRespaldo()));
        }
        // R12-08: la bandeja (IN_APP) primero; despues los canales externos en el orden de `cadena_respaldo`. Sale
        // por el PRIMERO que pase las puertas: los demas son respaldo, no un segundo mensaje del mismo hecho.
        // R12-15: el respaldo se decide al ENTREGAR, no al encolar. Mientras el externo elegido este en curso, los
        // demas
        // quedan en CREADA; CU-83 los suprime si ese envio sale, o confirma el siguiente si va a la cola muerta
        // (`RespaldoDeCanales`). Un externo ya en curso de una confirmacion anterior cuenta igual.
        pendientes.sort(java.util.Comparator.comparingInt(EntradaYPendiente::orden));
        String externoQueSalio =
                notificaciones.externoEnCurso(dsl, prefijoDelHecho).orElse(null);
        for (var item : pendientes) {
            EntradaDespacho entrada = item.entrada();
            UUID id = item.pendiente().id();
            boolean externo = !"IN_APP".equals(entrada.canal());
            if (externo && externoQueSalio != null) {
                salidas.add(new SalidaDespacho(
                        id, null, "CREADA", "Respaldo en espera de la entrega por " + externoQueSalio + ".", null));
                continue;
            }
            DespachoDeAviso.Paso paso;
            try {
                paso = despacho.puertas(dsl, entrada, ctx, ahora);
            } catch (ErrorDeNegocio sinPlantilla) {
                // R12-05: un canal sin plantilla aprobada (o con una variable que no llego) no sale, con su motivo;
                // no tumba la confirmacion de los otros canales del mismo hecho. Las puertas no escribieron nada.
                notificaciones.pasar(dsl, id, "CREADA", "SUPRIMIDA", ahora);
                salidas.add(despacho.noSale(dsl, entrada, ctx, sinPlantilla.getMessage()));
                continue;
            }
            if (paso.salida() != null) {
                notificaciones.pasar(dsl, id, "CREADA", "SUPRIMIDA", ahora);
                salidas.add(paso.salida());
                continue;
            }
            VentanaDeEnvio.Decision cuando = ventana.decidir(ahora, paso.saleYa());
            if (notificaciones.pasar(
                    dsl,
                    id,
                    "CREADA",
                    cuando.ahora() ? "EN_COLA" : "PROGRAMADA",
                    cuando.ahora() ? ahora : cuando.reprogramadaPara())) {
                salidas.add(despacho.materializar(dsl, id, entrada, paso, cuando, ctx, ahora));
                if (externo) {
                    externoQueSalio = entrada.canal();
                }
            }
        }
        return salidas;
    }

    /** R12-15: el externo elegido se entrego; los respaldos que esperaban en {@code CREADA} ya no hacen falta. */
    public int suprimirRespaldosEn(DSLContext dsl, String prefijoDelHecho, String canalQueSalio, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
        int suprimidos = 0;
        for (var p : notificaciones.pendientesDe(dsl, prefijoDelHecho)) {
            EntradaDespacho e = entradaDe(p);
            if (!"IN_APP".equals(e.canal()) && notificaciones.pasar(dsl, p.id(), "CREADA", "SUPRIMIDA", ahora)) {
                despacho.noSale(dsl, e, ctx, "Respaldo no necesario: el aviso ya salio por " + canalQueSalio + ".");
                suprimidos++;
            }
        }
        return suprimidos;
    }

    /** Un aviso pendiente con su posicion: IN_APP primero, despues el orden de la cadena, y al final lo que no figura. */
    private record EntradaYPendiente(
            EntradaDespacho entrada, NotificacionRepositorio.Pendiente pendiente, List<String> cadena) {
        int orden() {
            if ("IN_APP".equals(entrada.canal())) {
                return -1;
            }
            int i = cadena.indexOf(entrada.canal());
            return i < 0 ? cadena.size() : i;
        }
    }

    /** El hecho no se confirmo (el mayor no aplico el aporte): sus avisos pendientes no salen. */
    public int cancelarEn(DSLContext dsl, String prefijoDelHecho) {
        OffsetDateTime ahora = reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
        int canceladas = 0;
        for (var pendiente : notificaciones.pendientesDe(dsl, prefijoDelHecho)) {
            if (notificaciones.pasar(dsl, pendiente.id(), "CREADA", "CANCELADA", ahora)) {
                canceladas++;
            }
        }
        return canceladas;
    }

    @SuppressWarnings("unchecked")
    private static EntradaDespacho entradaDe(NotificacionRepositorio.Pendiente p) {
        try {
            Map<String, Object> c = JSON.readValue(p.contextoJson(), Map.class);
            return new EntradaDespacho(
                    p.eventoId(),
                    p.usuarioId(),
                    (String) c.get("canal"),
                    (String) c.get("plantillaCodigo"),
                    (Map<String, String>) c.get("variables"),
                    Boolean.TRUE.equals(c.get("esObligatorio")),
                    p.clave());
        } catch (com.fasterxml.jackson.core.JsonProcessingException ilegible) {
            throw new IllegalStateException("contexto ilegible en la notificacion " + p.id(), ilegible);
        }
    }

    private static String aJson(Map<String, Object> contexto) {
        try {
            return JSON.writeValueAsString(contexto);
        } catch (com.fasterxml.jackson.core.JsonProcessingException imposible) {
            throw new IllegalStateException(imposible);
        }
    }

    public record EntradaDespacho(
            UUID eventoDominioId,
            UUID destinatarioId,
            String canal,
            String plantillaCodigo,
            Map<String, String> variables,
            boolean esObligatorio,
            String claveDeduplicacion) {}

    public record SalidaDespacho(
            UUID notificacionId, UUID envioId, String estado, String motivoNoEnvio, OffsetDateTime reprogramadaPara) {}
}
