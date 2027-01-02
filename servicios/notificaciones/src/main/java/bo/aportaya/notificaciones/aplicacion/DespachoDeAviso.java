package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.SalidaDespacho;
import bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.PlantillaRenderizada;
import bo.aportaya.notificaciones.dominio.PrioridadDelCorreo;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.PlantillaRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-80 · las puertas de un aviso y, si las pasa, todo lo que deja escrito. Molecula de {@link CU80DespacharNotificacion}
 * (separada solo por tamaño: la regla de las 300 lineas); no abre transacciones, corre en la de quien la llama.
 *
 * <p>Cinco puertas antes de escribir, en este orden: canal encendido, canal verificado, destinatario no suprimido,
 * proveedor activo para el canal y plantilla aprobada. Pasadas: la bandeja (por todo canal, una por hecho: D-15), el envio con su
 * lugar en {@code cola_envio} ({@link EncoladoDeEnvio}, CU-80 paso 5) y el evento del outbox.
 */
@Component
public class DespachoDeAviso {

    private static final String IDIOMA_POR_OMISION = "es";

    private final NotificacionRepositorio notificaciones;
    private final PlantillaRepositorio plantillas;
    private final SupresionRepositorio supresiones;
    private final EncoladoDeEnvio encolado;
    private final Outbox outbox;
    private final Set<Canal> canalesEncendidos;

    public DespachoDeAviso(
            NotificacionRepositorio notificaciones,
            PlantillaRepositorio plantillas,
            SupresionRepositorio supresiones,
            EncoladoDeEnvio encolado,
            Outbox outbox,
            Set<Canal> canalesEncendidos) {
        this.notificaciones = notificaciones;
        this.plantillas = plantillas;
        this.supresiones = supresiones;
        this.encolado = encolado;
        this.outbox = outbox;
        // Interseccion con el piso: la configuracion puede APAGAR un canal encendido,
        // nunca encender uno que el contrato dejo apagado.
        this.canalesEncendidos = canalesEncendidos.stream()
                .filter(c -> !c.apagadoPorOmision())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    Paso puertas(DSLContext dsl, EntradaDespacho entrada, ContextoSesion ctx, OffsetDateTime ahora) {
        return puertas(dsl, entrada, ctx, ahora, Optional.empty());
    }

    /** @param casilla un destino que no es el canal vigente: el correo de antes, al avisar que se cambio */
    Paso puertas(
            DSLContext dsl,
            EntradaDespacho entrada,
            ContextoSesion ctx,
            OffsetDateTime ahora,
            Optional<NotificacionRepositorio.CanalDestino> casilla) {
        Canal canal = Canal.valueOf(entrada.canal());
        var evento = eventoDe(dsl, entrada);
        boolean obligatorio = entrada.esObligatorio() || evento.esObligatorio();

        if (!canalesEncendidos.contains(canal)) {
            return Paso.noSale(noSale(dsl, entrada, ctx, "El canal " + canal + " esta apagado en este entorno."));
        }
        if (canal == Canal.CORREO
                && PrioridadDelCorreo.de(evento.tipo(), evento.categoria(), obligatorio)
                        == PrioridadDelCorreo.SOLO_EN_LA_APP) {
            return Paso.noSale(
                    noSale(dsl, entrada, ctx, "Ese aviso queda en la app: por correo sale solo lo obligatorio."));
        }
        var verificado = casilla.or(() -> notificaciones.canalVerificado(dsl, entrada.destinatarioId(), canal));
        if (verificado.isEmpty() && canal != Canal.IN_APP) {
            // AP-CU80-02. No es una falla del sistema: no tenemos por donde hablarle.
            return Paso.noSale(noSale(dsl, entrada, ctx, "El " + canal + " del destinatario no esta verificado."));
        }
        var destino = verificado.orElse(new NotificacionRepositorio.CanalDestino(
                null, entrada.destinatarioId().toString()));
        // AP-CU80-03. La supresion NUNCA se fuerza; lo obligatorio no se suprime (lo mismo decide la base).
        if (!obligatorio
                && (supresiones.estaSuprimido(dsl, destino.identificador(), canal, evento.categoria())
                        || supresiones.estaSuprimido(dsl, destino.identificador(), canal, "TODAS")
                        || supresiones.estaSuprimidoElUsuario(dsl, entrada.destinatarioId(), evento.categoria()))) {
            return Paso.noSale(noSale(dsl, entrada, ctx, "El destinatario pidio no recibir esta categoria."));
        }
        var ruta = encolado.ruta(dsl, canal);
        if (ruta.isEmpty()) {
            return Paso.noSale(noSale(dsl, entrada, ctx, "No hay proveedor activo para el canal " + canal + "."));
        }
        // AP-CU80-01. Sin plantilla aprobada no se improvisa el texto.
        var version = plantillas
                .vigentePara(dsl, entrada.plantillaCodigo(), canal, IDIOMA_POR_OMISION, ahora)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(80, 1),
                        "No hay plantilla aprobada y vigente para " + entrada.plantillaCodigo() + " por " + canal
                                + "."));
        String cuerpo;
        try {
            cuerpo = PlantillaRenderizada.render(version.cuerpo(), entrada.variables());
        } catch (PlantillaRenderizada.VariableFaltante faltante) {
            throw new ErrorDeNegocio(CodigoError.de(80, 1), faltante.getMessage());
        }
        return new Paso(null, evento, obligatorio, canal, destino, ruta.get(), version, cuerpo);
    }

    SalidaDespacho materializar(
            DSLContext dsl,
            UUID notificacionId,
            EntradaDespacho entrada,
            Paso paso,
            VentanaDeEnvio.Decision cuando,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        OffsetDateTime disponible = cuando.ahora() ? ahora : cuando.reprogramadaPara();
        // D-15 (Pablo, 2026-12-03, «siempre en bandeja»): todo aviso que sale deja su fila en la bandeja, por CUALQUIER
        // canal: la bandeja es el expediente aunque el telefono este apagado o el correo no se lea. Una por hecho: si
        // otro canal del mismo hecho (IN_APP primero, o el externo antes de un respaldo) ya la dejo, no se repite. El
        // reintento del mismo aviso ni llega aca (AP-CU80-04 / `pasar` desde CREADA) y la base sostiene una fila por
        // notificacion (`uq_bandeja_entrada_notificacion_id`).
        boolean yaEnBandeja = hechoDe(entrada.claveDeduplicacion(), paso.canal())
                .map(prefijo -> notificaciones.hayBandejaDelHecho(dsl, entrada.destinatarioId(), prefijo))
                .orElse(false);
        if (!yaEnBandeja) {
            notificaciones.guardarEnBandeja(
                    dsl,
                    entrada.destinatarioId(),
                    notificacionId,
                    paso.version().asunto() == null
                            ? entrada.plantillaCodigo()
                            : paso.version().asunto(),
                    paso.cuerpo(),
                    // La misma pantalla que abre el push del hecho; la bandeja no se enlaza a si misma.
                    AvisoEnPantallaBloqueada.de(paso.evento().tipo())
                            .map(AvisoEnPantallaBloqueada::ruta)
                            .filter(ruta -> !AvisoEnPantallaBloqueada.BANDEJA.equals(ruta))
                            .orElse(null));
        }
        UUID envioId = encolado.encolar(
                dsl,
                paso.ruta(),
                notificacionId,
                paso.version().id(),
                Optional.ofNullable(paso.destino().id()),
                paso.canal(),
                paso.destino().identificador(),
                entrada.claveDeduplicacion(),
                paso.cuerpo(),
                paso.evento().categoria(),
                disponible,
                ahora);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        cuando.ahora()
                                ? "notificaciones.notificacion_encolada"
                                : "notificaciones.notificacion_reprogramada",
                        "notificacion",
                        notificacionId,
                        Map.of(
                                "usuarioId", entrada.destinatarioId().toString(),
                                "canal", paso.canal().name(),
                                "envioId", envioId.toString(),
                                "versionPlantillaId", paso.version().id().toString()),
                        UUID.fromString(ctx.traza().id())));
        return new SalidaDespacho(
                notificacionId, envioId, cuando.ahora() ? "ENCOLADA" : "REPROGRAMADA", null, cuando.reprogramadaPara());
    }

    /**
     * El hecho de un aviso multicanal: los que despachan un hecho por varios canales arman la clave como
     * {@code <hecho><CANAL>} (AvisosDelCiclo, AvisoPorTodosSusCanales, RecordatoriosDeAportes). Una clave que no termina en
     * su canal es un aviso suelto: su unica fila de bandeja la sostiene la notificacion misma.
     */
    static Optional<String> hechoDe(String clave, Canal canal) {
        if (clave == null
                || !clave.endsWith(canal.name())
                || clave.length() == canal.name().length()) {
            return Optional.empty();
        }
        return Optional.of(clave.substring(0, clave.length() - canal.name().length()));
    }

    NotificacionRepositorio.Evento eventoDe(DSLContext dsl, EntradaDespacho entrada) {
        return notificaciones
                .evento(dsl, entrada.eventoDominioId())
                .orElseThrow(() ->
                        new ErrorDeNegocio(CodigoError.de(80, 1), "Ese evento no esta registrado como notificable."));
    }

    /**
     * El aviso que no sale deja rastro en el outbox, **no** en {@code notificacion} ({@code tg_notificacion_supresion}
     * rechaza el INSERT de un suprimido): un solo rastro, con el mismo formato, para todos los motivos.
     */
    SalidaDespacho noSale(DSLContext dsl, EntradaDespacho entrada, ContextoSesion ctx, String motivo) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "notificaciones.notificacion_suprimida",
                        "notificacion",
                        entrada.eventoDominioId(),
                        Map.of(
                                "usuarioId", entrada.destinatarioId().toString(),
                                "canal", entrada.canal(),
                                "motivo", motivo),
                        UUID.fromString(ctx.traza().id())));
        return new SalidaDespacho(null, null, "SUPRIMIDA", motivo, null);
    }

    /** Lo que dejaron las puertas: o una salida «no sale», o todo lo necesario para materializar. */
    record Paso(
            SalidaDespacho salida,
            NotificacionRepositorio.Evento evento,
            boolean obligatorio,
            Canal canal,
            NotificacionRepositorio.CanalDestino destino,
            EncoladoDeEnvio.Ruta ruta,
            PlantillaRepositorio.Version version,
            String cuerpo) {
        static Paso noSale(SalidaDespacho salida) {
            return new Paso(salida, null, false, null, null, null, null, null);
        }

        /** A cualquier hora sale lo obligatorio, salvo lo de prioridad BAJA: no se puede apagar, pero espera a las 8. */
        boolean saleYa() {
            return obligatorio && !"BAJA".equals(evento.prioridad());
        }
    }
}
