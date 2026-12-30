package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.BorradoDeDatos;
import bo.aportaya.identidad.dominio.BorradoDeDatos.Constancia;
import bo.aportaya.identidad.dominio.BorradoDeDatos.Estado;
import bo.aportaya.identidad.dominio.BorradoDeDatos.Modo;
import bo.aportaya.identidad.dominio.BorradoDeDatos.Orden;
import bo.aportaya.identidad.dominio.BorradoDeDatos.Respuesta;
import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.dominio.puertos.BorradoDeArchivos;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.dominio.puertos.ImpedimentosDeBorrado;
import bo.aportaya.identidad.infraestructura.BorradoDeDatosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-07 · la parte de {@code identidad} en un borrado aprobado. <b>Nace apagado</b> ({@code BORRADO_DE_DATOS_HABILITADO}) y
 * todavia no lo llama nadie: falta la orden de {@code auditoria} (diseño de la condicion 248).
 *
 * <p>Una transaccion: comprueba, borra, borra el archivo y deja la constancia. Si se corta, no queda nada a medias en la
 * base; el archivo se borra antes de soltar su clave y borrarlo dos veces no falla, asi que se puede repetir.
 */
@Service
public class EjecutarBorradoDeIdentidad {

    private static final UUID PROCESO = UUID.nameUUIDFromBytes("identidad:borrado-de-datos".getBytes());

    private final Datos datos;
    private final BorradoDeDatosRepositorio repositorio;
    private final ImpedimentosDeBorrado otros;
    private final BorradoDeArchivos archivos;
    private final HasheadorDeCredencial hasheador;
    private final Outbox outbox;
    private final Reloj reloj;
    private final boolean habilitado;

    public EjecutarBorradoDeIdentidad(
            Datos datos,
            BorradoDeDatosRepositorio repositorio,
            ImpedimentosDeBorrado otros,
            BorradoDeArchivos archivos,
            HasheadorDeCredencial hasheador,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.identidad.borrado-habilitado:false}") boolean habilitado) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.otros = otros;
        this.archivos = archivos;
        this.hasheador = hasheador;
        this.outbox = outbox;
        this.reloj = reloj;
        this.habilitado = habilitado;
    }

    @ConTurno
    @Transactional
    public Constancia ejecutar(Orden orden, Traza traza) {
        if (!habilitado) {
            return Constancia.sinTocar(Estado.APAGADO, List.of());
        }
        if (!orden.dosPersonas()) {
            return Constancia.sinTocar(Estado.BLOQUEADO, List.of("faltan_dos_personas"));
        }
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, traza);
        return datos.conContexto(ctx, dsl -> {
            if (!repositorio.bloquear(dsl, orden.usuarioId())) {
                return Constancia.sinTocar(Estado.SIN_DATOS, List.of());
            }
            boolean repetida =
                    repositorio.yaConstaba(dsl, orden.procesoId(), orden.modo().name());
            List<String> motivos = new ArrayList<>(repositorio.impedimentosPropios(dsl, orden.usuarioId()));
            motivos.addAll(deLosDemas(orden.usuarioId()));
            if (!motivos.isEmpty()) {
                return Constancia.sinTocar(Estado.BLOQUEADO, motivos);
            }
            Constancia hecha;
            if (orden.modo() == Modo.SIMULACION) {
                hecha = new Constancia(Estado.SIMULADO, List.of(), repositorio.contar(dsl, orden.usuarioId()));
            } else if (repetida) {
                return Constancia.sinTocar(Estado.HECHO, List.of());
            } else {
                var foto = repositorio.fotoDePerfil(dsl, orden.usuarioId());
                var conteos = repositorio.borrar(
                        dsl,
                        orden.usuarioId(),
                        hasheador.hashear(UUID.randomUUID().toString().toCharArray()));
                foto.ifPresent(archivos::borrarTodasLasVersiones);
                boolean nada = conteos.values().stream().allMatch(n -> n == 0);
                hecha = new Constancia(nada ? Estado.SIN_DATOS : Estado.HECHO, List.of(), conteos);
            }
            if (!repetida) {
                constar(dsl, orden, hecha, traza);
            }
            return hecha;
        });
    }

    /** Un servicio que no contesta, o que falla, cuenta igual que uno que dice que no. */
    private List<String> deLosDemas(UUID usuarioId) {
        Map<String, Respuesta> respuestas;
        try {
            respuestas = otros.consultar(usuarioId);
        } catch (RuntimeException sinRespuesta) {
            return List.of("sin_respuesta_de_los_servicios");
        }
        return BorradoDeDatos.SERVICIOS_QUE_CONTESTAN.stream()
                .sorted()
                .filter(servicio -> respuestas.get(servicio) != Respuesta.PUEDE)
                .toList();
    }

    /** Constancia sin datos personales: ni quien es ni que habia. Los conteos solo salen en la simulacion. */
    private void constar(org.jooq.DSLContext dsl, Orden orden, Constancia c, Traza traza) {
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("procesoId", orden.procesoId().toString());
        carga.put("modo", orden.modo().name());
        carga.put("resultado", c.estado().name());
        carga.put("ejecutadoEn", reloj.ahora().toString());
        if (orden.modo() == Modo.SIMULACION) {
            carga.put("conteos", c.conteos());
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "identidad.borrado_ejecutado",
                        "proceso_anonimizacion",
                        orden.procesoId(),
                        carga,
                        UUID.fromString(traza.id())));
    }
}
