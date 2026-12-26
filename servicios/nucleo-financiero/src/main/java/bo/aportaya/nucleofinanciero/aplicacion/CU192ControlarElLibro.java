package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.ClaseDeOperacion;
import bo.aportaya.nucleofinanciero.dominio.MovimientoDelLibro;
import bo.aportaya.nucleofinanciero.dominio.MovimientoDelLibro.Asiento;
import bo.aportaya.nucleofinanciero.dominio.MovimientoDelLibro.Grupo;
import bo.aportaya.nucleofinanciero.dominio.PeriodoDeControl;
import bo.aportaya.nucleofinanciero.dominio.SituacionContable;
import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio.Rastro;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-192 · de una operacion a su asiento, y lo que se movio sin dejarlo.
 *
 * <p>Parte de los MOVIMIENTOS y no de los asientos: un asiento que falta no aparece en ningun listado de asientos. No corrige
 * nada: decir que falta es todo lo que hace.
 */
@Service
public class CU192ControlarElLibro {

    private final Datos datos;
    private final ControlContableRepositorio control;
    private final RastroDelLibro rastro;
    private final Reloj reloj;

    public CU192ControlarElLibro(Datos datos, ControlContableRepositorio control, RastroDelLibro rastro, Reloj reloj) {
        this.datos = datos;
        this.control = control;
        this.rastro = rastro;
        this.reloj = reloj;
    }

    /** @throws bo.aportaya.plataforma.dominio.ErrorDeNegocio AP-CU192-01 si va al reves o pasa el maximo */
    public PeriodoDeControl periodo(Optional<LocalDate> desde, Optional<LocalDate> hasta) {
        return PeriodoDeControl.de(
                desde, hasta, reloj.ahora().atZone(PeriodoDeControl.BOLIVIA).toLocalDate());
    }

    /** Una por cada identificador pedido, en el mismo orden. */
    @Transactional
    public List<Operacion> operaciones(ClaseDeOperacion clase, List<UUID> ids, String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var pedidas = ids.stream().distinct().toList();
            var salida = clase == ClaseDeOperacion.ENTREGA ? entregas(dsl, pedidas) : deBilletera(dsl, clase, pedidas);
            dejarRastro(
                    dsl,
                    salida.stream().flatMap(o -> o.movimientos().stream()).toList(),
                    pedidas.size() == 1
                            ? "Libro de asientos: operacion " + clase + " " + pedidas.get(0) + " (CU-192)"
                            : "Libro de asientos: cruce de operaciones " + clase + " (CU-192)",
                    pedidas.size(),
                    ip,
                    ctx);
            return salida;
        });
    }

    private List<Operacion> deBilletera(DSLContext dsl, ClaseDeOperacion clase, List<UUID> ids) {
        var movimientos = control.deOperaciones(dsl, clase, ids);
        return ids.stream()
                .map(id -> {
                    var suyos = movimientos.getOrDefault(id, List.of());
                    // El primero por secuencia es el de la operacion; despues vienen sus reversos.
                    return new Operacion(
                            clase,
                            id,
                            SituacionContable.peorDe(suyos.stream()
                                    .map(MovimientoDelLibro::situacion)
                                    .toList()),
                            suyos.stream().flatMap(m -> m.asiento().stream()).findFirst(),
                            suyos);
                })
                .toList();
    }

    /**
     * La entrega se compara con su movimiento, como las demas. La que no lo tiene es de antes: el libro solo sabe si su asiento
     * llego. Si no llego, no afirma que falte.
     */
    private List<Operacion> entregas(DSLContext dsl, List<UUID> ids) {
        var asientos = control.asientosDeOrigen(dsl, "ENTREGA", ids);
        return deBilletera(dsl, ClaseDeOperacion.ENTREGA, ids).stream()
                .map(o -> o.movimientos().isEmpty() && asientos.containsKey(o.id())
                        ? new Operacion(
                                o.clase(),
                                o.id(),
                                SituacionContable.ASENTADA,
                                Optional.of(asientos.get(o.id())),
                                List.of())
                        : o)
                .toList();
    }

    @Transactional
    public Resumen resumir(PeriodoDeControl periodo, String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            dejarRastro(dsl, List.of(), "Control contable: resumen del periodo (CU-192)", 0, ip, ctx);
            var asientos = control.contarAsientos(dsl, periodo);
            return new Resumen(
                    periodo,
                    control.movimientosDe(dsl, periodo),
                    control.resumenPorRevisar(dsl, periodo),
                    asientos.revisados(),
                    asientos.noCuadran());
        });
    }

    @Transactional
    public Pagina porRevisar(
            PeriodoDeControl periodo,
            Optional<SituacionContable> situacion,
            Optional<Long> antesDeSecuencia,
            int limite,
            String ip,
            ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var filas = control.porRevisar(dsl, periodo, situacion, antesDeSecuencia, limite + 1);
            boolean hayMas = filas.size() > limite;
            var pagina = hayMas ? filas.subList(0, limite) : filas;
            dejarRastro(dsl, pagina, "Control contable: movimientos por revisar (CU-192)", pagina.size(), ip, ctx);
            return new Pagina(
                    List.copyOf(pagina),
                    hayMas ? Optional.of(pagina.get(limite - 1).secuencia()) : Optional.empty());
        });
    }

    private void dejarRastro(
            DSLContext dsl,
            Collection<MovimientoDelLibro> movimientos,
            String motivo,
            int cantidad,
            String ip,
            ContextoSesion ctx) {
        rastro.dejar(
                dsl,
                movimientos.stream().map(MovimientoDelLibro::transaccionId).toList(),
                Rastro.lectura(motivo),
                cantidad,
                ip,
                ctx);
    }

    public record Operacion(
            ClaseDeOperacion clase,
            UUID id,
            SituacionContable situacion,
            Optional<Asiento> asiento,
            List<MovimientoDelLibro> movimientos) {}

    public record Resumen(
            PeriodoDeControl periodo,
            long movimientosRevisados,
            List<Grupo> porRevisar,
            long asientosRevisados,
            long asientosQueNoCuadran) {}

    public record Pagina(List<MovimientoDelLibro> items, Optional<Long> proximoAntesDeSecuencia) {}
}
