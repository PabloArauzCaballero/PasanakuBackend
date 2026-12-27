package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.EntradaCierre;
import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.SalidaCierre;
import bo.aportaya.erp.dominio.CuadreContable;
import bo.aportaya.erp.infraestructura.CierreDelPeriodoRepositorio;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio.Periodo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/** Las reglas de los dos pasos de CU-100 que escriben: tomar el mes y sellarlo (R-CTB-17). */
final class SelloDelPeriodo {

    private final PeriodoRepositorio periodos;
    private final CierreDelPeriodoRepositorio cierre = new CierreDelPeriodoRepositorio();
    private final Outbox outbox;
    private final Reloj reloj;

    SelloDelPeriodo(PeriodoRepositorio periodos, Outbox outbox, Reloj reloj) {
        this.periodos = periodos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    Void tomar(DSLContext dsl, Periodo periodo, UUID intento, LocalDate hoy) {
        // AP-CU100-11 · un mes que no termino todavia puede tener operaciones de sus ultimos dias.
        if (!hoy.isAfter(periodo.hasta())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(100, 11), "El periodo " + periodo.mes() + " termina el " + periodo.hasta() + ".");
        }
        // AP-CU100-01 · la precondicion va en la escritura: si otro lo cerro recien, esto no toca ninguna fila.
        if (!cierre.tomar(dsl, periodo.id(), intento)) {
            throw new ErrorDeNegocio(CodigoError.de(100, 1), "El periodo " + periodo.mes() + " ya esta cerrado.");
        }
        // AP-CU100-02 · los periodos se cierran en orden. Cerrar marzo con febrero abierto deja un hueco que despues
        // nadie puede explicar: el balance de marzo incluiria asientos que febrero todavia puede recibir.
        var primero = periodos.primerPeriodoSinCerrar(dsl, periodo.ejercicioId());
        if (primero.isPresent() && primero.get().mes() < periodo.mes()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(100, 2),
                    "El periodo %d sigue abierto: los periodos se cierran en orden."
                            .formatted(primero.get().mes()));
        }
        return null;
    }

    void soltar(DSLContext dsl, UUID periodoId, UUID intento) {
        cierre.soltar(dsl, periodoId, intento);
    }

    SalidaCierre sellar(
            DSLContext dsl,
            EntradaCierre entrada,
            UUID intento,
            PeriodoRepositorio.Totales totales,
            ContextoSesion ctx) {
        // AP-CU100-09 · otro cierre tomo el mes mientras se leia el libro: estos totales pueden estar vencidos.
        if (!cierre.sigueTomado(dsl, entrada.periodoId(), intento)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(100, 9), "Otro cierre del mismo periodo se adelanto. Mira como quedo el mes.");
        }
        var periodo = periodos.periodoPorId(dsl, entrada.periodoId()).orElseThrow();
        var cuadre = CuadreContable.verificar(totales.debe(), totales.haber());
        // AP-CU100-03. Se dice POR CUANTO y de que lado: un «no cuadra» a secas obliga a buscar la diferencia a mano
        // entre miles de asientos.
        if (!cuadre.cuadra()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(100, 3),
                    "El periodo no cuadra: debe %s, haber %s, diferencia %s."
                            .formatted(
                                    cuadre.totalDebe().toPlainString(),
                                    cuadre.totalHaber().toPlainString(),
                                    cuadre.diferencia().toPlainString()));
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        UUID cierreId = cierre.sellar(
                dsl,
                entrada.periodoId(),
                ctx.usuarioId(),
                cuadre.totalDebe(),
                cuadre.totalHaber(),
                entrada.observaciones(),
                ahora);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "erp.periodo_cerrado",
                        "periodo_contable",
                        entrada.periodoId(),
                        Map.of(
                                "mes", Integer.toString(periodo.mes()),
                                "totalDebe", cuadre.totalDebe().toPlainString(),
                                "totalHaber", cuadre.totalHaber().toPlainString()),
                        UUID.fromString(ctx.traza().id())));
        return new SalidaCierre(cierreId, entrada.periodoId(), cuadre.totalDebe(), cuadre.totalHaber(), true, ahora);
    }
}
