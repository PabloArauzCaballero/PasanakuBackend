package bo.aportaya.nucleofinanciero.infraestructura.clientes;

import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Le pregunta a {@code grupos} y a {@code aportes}, por sus contratos.
 *
 * <p>Las dos preguntas que frenan un cierre —¿debe algo?, ¿sigue en un pasanaku?— se
 * responden **que si** cuando el servicio no contesta. Cerrar una billetera porque
 * {@code aportes} estaba caido dejaria el aporte impago del lado de los otros del
 * grupo, y esa perdida no es de quien se va: es de los que se quedan (invariante 9).
 *
 * <p>El alias, en cambio, se responde vacio: un destino que no se pudo resolver no es
 * un destino, y mandar la plata «por las dudas» seria peor que rechazar.
 *
 * <p><b>Carril Q · el estado de pagos NO se indexa por usuario.</b> {@code aportes} publica
 * {@code /aportes/participantes/{participanteId}/estado} y su {@code participanteId} es el de {@code grupos}
 * (una persona tiene uno POR GRUPO); preguntarle con el {@code usuarioId} daba siempre «sin obligaciones» y dejaba cerrar la
 * billetera de quien debia. Ahora se resuelve en dos pasos, ambos con el token de la persona: (1) a {@code grupos} sus
 * participaciones ({@code GET /grupos/participaciones}, solo las propias), (2) a {@code aportes} el estado de CADA
 * participacion. Como el paso 1 devuelve las participaciones de QUIEN HACE LA PETICION, si la sesion no es la del titular
 * por el que se pregunta (un operador, un trabajo programado) no se sabe y se contesta lo cerrado: «tiene obligaciones».
 */
@Component
public class HechosPorHttp implements HechosDeOtrosServicios {

    private static final int REINTENTAR_EN_SEGUNDOS = 5;

    private final ClienteDeServicio grupos;
    private final ClienteDeServicio aportes;
    private final RestClient resolucion;

    /** Tope de consultas de estado simultaneas de todo el proceso: aportes tiene 20 conexiones a la base. */
    private static final int CONSULTAS_A_LA_VEZ = 8;

    private final ExecutorService aLaVez = Executors.newFixedThreadPool(
            CONSULTAS_A_LA_VEZ,
            Thread.ofPlatform().daemon().name("estado-de-pagos-", 0).factory());

    public HechosPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String urlGrupos,
            @Value("${aportaya.servicios.aportes}") String urlAportes) {
        this.resolucion = constructor.clone().baseUrl(urlGrupos).build();
        this.grupos = new ClienteDeServicio(constructor, urlGrupos, "grupos");
        this.aportes = new ClienteDeServicio(constructor, urlAportes, "aportes");
    }

    @Override
    public Optional<UUID> usuarioDelAlias(String alias) {
        // El alias viaja en el cuerpo, no en el path. «No es de una sola persona» (404, 422) es una respuesta; que
        // grupos no
        // conteste no lo es: quien reintenta no puede leer un corte de red como un rechazo.
        try {
            return Optional.ofNullable(resolucion
                            .post()
                            .uri("/grupos/participantes/resolver-alias")
                            .headers(ClienteDeServicio::propagarElToken)
                            .body(java.util.Map.of("alias", alias))
                            .retrieve()
                            .body(Alias.class))
                    .filter(Alias::existe)
                    .map(Alias::usuarioId);
        } catch (RestClientResponseException respondio) {
            int estado = respondio.getStatusCode().value();
            if (estado == 400 || estado == 404 || estado == 422) {
                return Optional.empty();
            }
            throw sinRespuesta();
        } catch (RestClientException corte) {
            throw sinRespuesta();
        }
    }

    private static ServicioNoDisponible sinRespuesta() {
        return new ServicioNoDisponible(
                CodigoError.de(12, 19),
                "No pudimos confirmar a quien le estas mandando. Espera un momento y volve a intentar: no se va a repetir.",
                REINTENTAR_EN_SEGUNDOS);
    }

    @Override
    public boolean tieneObligacionesAbiertas(UUID usuarioId) {
        try {
            var estados = estadosDe(usuarioId);
            return estados.isEmpty() || estados.get().stream().anyMatch(e -> e.obligacionesAbiertas() > 0);
        } catch (RuntimeException ilegible) {
            // 5xx de aportes o cuerpo ilegible: no se sabe, y no saber es «si debe» (invariante 9).
            return true;
        }
    }

    @Override
    public Optional<Dinero> comprometidoEnPozos(UUID usuarioId, Moneda moneda) {
        try {
            var estados = estadosDe(usuarioId);
            if (estados.isEmpty()) {
                return Optional.empty();
            }
            Dinero total = Dinero.cero(moneda);
            for (Estado e : estados.get()) {
                if (e.deudaVigente() == null || e.porAportar() == null || e.moneda() == null) {
                    return Optional.empty();
                }
                Moneda deEste = Moneda.valueOf(e.moneda());
                Dinero comprometido = Dinero.de(e.deudaVigente(), deEste).mas(Dinero.de(e.porAportar(), deEste));
                if (deEste == moneda) {
                    total = total.mas(comprometido);
                } else if (!comprometido.esCero()) {
                    // Hay plata comprometida en OTRA moneda: este numero no la puede contar ni inventar su cambio.
                    return Optional.empty();
                }
            }
            return Optional.of(total);
        } catch (RuntimeException ilegible) {
            // 5xx, cuerpo ilegible, importe o moneda mal formados: no se sabe. Omitir, nunca inventar un cero.
            return Optional.empty();
        }
    }

    /**
     * El estado de pagos de CADA participacion de la persona, o vacio si no se pudo saber: la sesion no es la del titular,
     * {@code grupos} no contesto, o {@code aportes} no contesto por alguna participacion. Una persona sin participaciones
     * devuelve la lista vacia (no debe nada porque no se le pidio nada).
     */
    private Optional<List<Estado>> estadosDe(UUID usuarioId) {
        boolean esLaSesionDelTitular = ClienteDeServicio.usuarioDeLaSesion()
                .map(usuarioId.toString()::equals)
                .orElse(false);
        if (!esLaSesionDelTitular) {
            return Optional.empty();
        }
        var participaciones = grupos.consultar("/grupos/participaciones", Participacion[].class);
        if (participaciones.isEmpty()) {
            return Optional.empty();
        }
        // De a varias: una detras de otra, con 14 grupos la pantalla de saldo tardaba de 4 a 6 s (TEST, 2026-12-25).
        List<CompletableFuture<Optional<Estado>>> consultas = Stream.of(participaciones.get())
                .map(p -> CompletableFuture.supplyAsync(conLaSesionDeQuienPregunta(() -> estadoDe(p)), aLaVez))
                .toList();
        List<Estado> estados = new ArrayList<>();
        for (var consulta : consultas) {
            var estado = consulta.join();
            // Un 200 sin el conteo es un cuerpo ilegible, no «cero obligaciones».
            if (estado.isEmpty() || estado.get().obligacionesAbiertas() == null) {
                return Optional.empty();
            }
            estados.add(estado.get());
        }
        return Optional.of(estados);
    }

    private Optional<Estado> estadoDe(Participacion p) {
        return aportes.consultar("/aportes/participantes/" + p.participanteId() + "/estado", Estado.class);
    }

    /** El token y la traza viven en el hilo de la peticion: se llevan al del grupo y se quitan al terminar. */
    private static <T> Supplier<T> conLaSesionDeQuienPregunta(Supplier<T> consulta) {
        var sesion = SecurityContextHolder.createEmptyContext();
        sesion.setAuthentication(SecurityContextHolder.getContext().getAuthentication());
        var registro = MDC.getCopyOfContextMap();
        return () -> {
            SecurityContextHolder.setContext(sesion);
            if (registro != null) {
                MDC.setContextMap(registro);
            }
            try {
                return consulta.get();
            } finally {
                SecurityContextHolder.clearContext();
                MDC.clear();
            }
        };
    }

    @PreDestroy
    void cerrar() {
        aLaVez.shutdownNow();
    }

    @Override
    public boolean participaEnGrupoActivo(UUID usuarioId) {
        return grupos.consultar("/grupos/participantes/" + usuarioId + "/actividad", Actividad.class)
                .map(a -> a.gruposActivos() > 0)
                .orElse(true);
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record Alias(boolean existe, UUID usuarioId) {}

    /** Lo unico que se lee de una participacion de {@code grupos}: el identificador con el que {@code aportes} la conoce. */
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record Participacion(UUID participanteId) {}

    /**
     * Lo que este servicio lee del estado de pagos. {@code aportes} publica mas campos: se ignoran a
     * proposito, porque con {@code fail-on-unknown-properties} un campo nuevo del otro lado romperia la lectura.
     */
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record Estado(Integer obligacionesAbiertas, String deudaVigente, String porAportar, String moneda) {}

    private record Actividad(int gruposActivos) {}
}
