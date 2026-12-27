package bo.aportaya.nucleofinanciero.infraestructura.clientes;

import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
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
 * <p><b>Lo que la persona debe y tiene comprometido</b> se pregunta una vez, con su token: {@code aportes} contesta por todas
 * sus participaciones juntas (condicion 228). Antes era una llamada por grupo, y otra de {@code aportes} a {@code grupos} por
 * cada una: con 16 grupos, 33. Como contesta por QUIEN HACE LA PETICION, si la sesion no es la del titular por el que se
 * pregunta (un operador, un trabajo programado) no se sabe y se contesta lo cerrado: «tiene obligaciones». Un {@code aportes}
 * anterior no conoce esa pregunta: ahi, y solo ahi, {@link EstadoGrupoPorGrupo}.
 */
@Component
public class HechosPorHttp implements HechosDeOtrosServicios {

    private static final Logger BITACORA = LoggerFactory.getLogger(HechosPorHttp.class);
    private static final int REINTENTAR_EN_SEGUNDOS = 5;

    private final ClienteDeServicio grupos;
    private final RestClient resolucion;
    private final RestClient juntos;
    private final EstadoGrupoPorGrupo grupoPorGrupo;

    public HechosPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String urlGrupos,
            @Value("${aportaya.servicios.aportes}") String urlAportes) {
        this.resolucion = constructor.clone().baseUrl(urlGrupos).build();
        this.grupos = new ClienteDeServicio(constructor, urlGrupos, "grupos");
        this.juntos = constructor.clone().baseUrl(urlAportes).build();
        this.grupoPorGrupo = new EstadoGrupoPorGrupo(grupos, new ClienteDeServicio(constructor, urlAportes, "aportes"));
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
    public Companero companero(ComoSeLoElige como, String valor) {
        var pregunta = java.util.Map.of(como == ComoSeLoElige.ALIAS ? "alias" : "participanteId", valor);
        try {
            var r = resolucion
                    .post()
                    .uri("/grupos/participantes/companero")
                    .headers(ClienteDeServicio::propagarElToken)
                    .body(pregunta)
                    .retrieve()
                    .body(Identificado.class);
            if (r == null || r.resultado() == null || (r.resultado() == Cuantas.UNA && r.usuarioId() == null)) {
                throw sinRespuesta();
            }
            return new Companero(
                    r.resultado(),
                    r.resultado() == Cuantas.UNA ? Optional.of(r.usuarioId()) : Optional.empty(),
                    Optional.ofNullable(r.nombreEnElGrupo()),
                    Optional.ofNullable(r.grupoNombre()));
        } catch (RestClientResponseException respondio) {
            int estado = respondio.getStatusCode().value();
            if (estado == 400 || estado == 422) {
                return Companero.ninguna();
            }
            if (estado != 404) {
                throw sinRespuesta();
            }
        } catch (RestClientException corte) {
            throw sinRespuesta();
        }
        // Un `grupos` de antes de la condicion 159 no tiene esa ruta: por el nombre se resuelve como hasta ahora.
        return como == ComoSeLoElige.ALIAS
                ? usuarioDelAlias(valor)
                        .map(u -> new Companero(Cuantas.UNA, Optional.of(u), Optional.empty(), Optional.empty()))
                        .orElseGet(Companero::ninguna)
                : Companero.ninguna();
    }

    @Override
    public boolean tieneObligacionesAbiertas(UUID usuarioId) {
        try {
            return compromisosDe(usuarioId)
                    .map(c -> c.obligacionesAbiertas() > 0)
                    // No saber es «si debe» (invariante 9).
                    .orElse(true);
        } catch (RuntimeException ilegible) {
            return true;
        }
    }

    @Override
    public Optional<Dinero> comprometidoEnPozos(UUID usuarioId, Moneda moneda) {
        try {
            var suyos = compromisosDe(usuarioId);
            if (suyos.isEmpty()) {
                return Optional.empty();
            }
            Dinero total = Dinero.cero(moneda);
            for (DeUnaMoneda c : suyos.get().porMoneda()) {
                if (c.deudaVigente() == null || c.porAportar() == null || c.moneda() == null) {
                    return Optional.empty();
                }
                Moneda deEste = Moneda.valueOf(c.moneda());
                Dinero comprometido = Dinero.de(c.deudaVigente(), deEste).mas(Dinero.de(c.porAportar(), deEste));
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

    /** Vacio si no se pudo saber: la sesion no es la del titular, o {@code aportes} no contesto algo completo. */
    private Optional<Compromisos> compromisosDe(UUID usuarioId) {
        boolean esLaSesionDelTitular = ClienteDeServicio.usuarioDeLaSesion()
                .map(usuarioId.toString()::equals)
                .orElse(false);
        if (!esLaSesionDelTitular) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(juntos.get()
                            .uri("/aportes/mis-compromisos")
                            .headers(ClienteDeServicio::propagarElToken)
                            .retrieve()
                            .body(Compromisos.class))
                    // Un 200 sin el conteo o sin la lista es un cuerpo ilegible, no «cero obligaciones».
                    .filter(c -> c.obligacionesAbiertas() != null && c.porMoneda() != null);
        } catch (HttpClientErrorException.NotFound aportesAnterior) {
            // Solo el 404: ante un 5xx o sin respuesta no se sabe, y preguntar grupo por grupo le insistiria a quien no
            // da mas.
            return grupoPorGrupo.deQuienPregunta().map(HechosPorHttp::sumados);
        } catch (RestClientException noContesto) {
            BITACORA.warn(
                    "aportes no contesto lo comprometido: {}",
                    noContesto.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static Compromisos sumados(List<EstadoGrupoPorGrupo.Estado> estados) {
        return new Compromisos(
                estados.stream()
                        .mapToInt(EstadoGrupoPorGrupo.Estado::obligacionesAbiertas)
                        .sum(),
                estados.stream()
                        .map(e -> new DeUnaMoneda(e.moneda(), e.deudaVigente(), e.porAportar()))
                        .toList());
    }

    @PreDestroy
    void cerrar() {
        grupoPorGrupo.cerrar();
    }

    @Override
    public boolean participaEnGrupoActivo(UUID usuarioId) {
        return grupos.consultar("/grupos/participantes/" + usuarioId + "/actividad", Actividad.class)
                .map(a -> a.gruposActivos() > 0)
                .orElse(true);
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record Identificado(Cuantas resultado, UUID usuarioId, String nombreEnElGrupo, String grupoNombre) {}

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record Alias(boolean existe, UUID usuarioId) {}

    /** Lo que este servicio lee de {@code consultarMisCompromisos}. Un campo nuevo del otro lado no rompe la lectura. */
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record Compromisos(Integer obligacionesAbiertas, List<DeUnaMoneda> porMoneda) {}

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record DeUnaMoneda(String moneda, String deudaVigente, String porAportar) {}

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record Actividad(int gruposActivos) {}
}
