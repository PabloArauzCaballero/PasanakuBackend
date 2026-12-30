package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.puertos.NivelDelParticipante;
import bo.aportaya.garantia.infraestructura.AporteDelFondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ADR-056 A1 · con cada cuota, cada persona aporta un poco mas al fondo del grupo: aca se calcula cuanto (porcentaje por
 * nivel de puntualidad, sin valor por defecto) y se le pide a {@code aportes} que lo cobre como concepto aparte. La cuota
 * del pozo no cambia.
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class PedirElAporteAlFondo {

    public static final String CALCULADO = "garantia.aporte_al_fondo_calculado";
    static final String CONSUMIDOR = "garantia.aportes-al-fondo-pedidos";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f3");

    public record Cupo(UUID cupoId, UUID participanteId, UUID usuarioId, Dinero cuota) {}

    public record Periodo(
            UUID eventoId,
            UUID correlationId,
            UUID grupoId,
            UUID periodoId,
            LocalDate fechaLimitePago,
            LocalDate fechaFinGracia,
            OffsetDateTime abiertoEn,
            List<Cupo> cupos) {}

    private final Datos datos;
    private final AporteAlFondoDelModeloA aporte;
    private final AporteDelFondoRepositorio repositorio;
    private final ObjectProvider<NivelDelParticipante> niveles;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("garantia");

    public PedirElAporteAlFondo(
            Datos datos,
            AporteAlFondoDelModeloA aporte,
            AporteDelFondoRepositorio repositorio,
            ObjectProvider<NivelDelParticipante> niveles,
            Outbox outbox,
            Reloj reloj) {
        this.reloj = reloj;
        this.datos = datos;
        this.aporte = aporte;
        this.repositorio = repositorio;
        this.niveles = niveles;
        this.outbox = outbox;
    }

    /** Cuantos aportes se pidieron. Sin el nivel de alguien no se pide ninguno: se reintenta entero. */
    @Transactional
    public int pedir(Periodo p) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(p.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            // Un periodo ya vencido (historia releida al encender) no genera cobros.
            if (p.fechaFinGracia().isBefore(reloj.hoy()) || !consumidos.registrar(dsl, p.eventoId(), CONSUMIDOR)) {
                return 0;
            }
            var inicio = repositorio.primerCalculo(dsl, p.grupoId(), CALCULADO).orElse(p.abiertoEn());
            var dueno = niveles.getIfAvailable();
            if (dueno == null) {
                throw new IllegalStateException("No hay de donde leer el nivel de puntualidad: no se calcula.");
            }
            int pedidos = 0;
            for (Cupo cupo : p.cupos()) {
                String nivel = dueno.nivelAl(cupo.usuarioId(), inicio)
                        .orElseThrow(() -> new PorcentajeDelFondoDelCiclo.NivelDesconocido(cupo.usuarioId(), inicio));
                Dinero alFondo = aporte.calcular(nivel, cupo.cuota()).alFondo();
                if (alFondo.esCero()) {
                    continue;
                }
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                CALCULADO,
                                "cupo",
                                cupo.cupoId(),
                                Map.of(
                                        "grupoId", p.grupoId().toString(),
                                        "periodoId", p.periodoId().toString(),
                                        "cupoId", cupo.cupoId().toString(),
                                        "participanteId", cupo.participanteId().toString(),
                                        "monto", alFondo.toString(),
                                        "moneda", alFondo.moneda().name(),
                                        "fechaLimitePago", p.fechaLimitePago().toString(),
                                        "fechaFinGracia", p.fechaFinGracia().toString()),
                                p.correlationId()));
                pedidos++;
            }
            return pedidos;
        });
    }
}
