package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.ConceptoRog;
import bo.aportaya.cumplimiento.dominio.CotizacionDelDolar.EnDolares;
import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.Operacion;
import bo.aportaya.cumplimiento.infraestructura.CotizacionDelDolarRepositorio;
import bo.aportaya.cumplimiento.infraestructura.MedicionCorregidaRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio.Medida;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio.Resultado;
import bo.aportaya.cumplimiento.infraestructura.OperacionRelevanteRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionRelevanteRepositorio.Umbral;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El motor de umbrales: mide una operacion confirmada y dispara CU-41 y CU-42 cuando corresponde.
 *
 * <p>Repetir es inocuo: la fila de {@code operacion_evaluada_uif} es unica por transaccion y el registro lo es por
 * transaccion y umbral (R-UIF-13). El orden de llegada no importa: al entrar una operacion tardia se vuelven a medir las
 * posteriores cuya ventana la incluye. Dos simultaneas de la misma persona se evaluan de a una.
 *
 * <p>Lo que no se puede medir (falta la cotizacion o no rige ningun umbral) queda pendiente, con su motivo, y se reintenta:
 * nunca se da por no alcanzado. **Reserva:** nada de esto emite un aviso ni responde a la persona.
 */
@Service
public class EvaluarOperacionUif {

    public enum Salida {
        EVALUADA,
        YA_ESTABA,
        SIN_TITULAR,
        PENDIENTE
    }

    private final Datos datos;
    private final OperacionEvaluadaRepositorio evaluadas;
    private final CotizacionDelDolarRepositorio cotizaciones;
    private final OperacionRelevanteRepositorio umbrales;
    private final MedicionCorregidaRepositorio correcciones;
    private final MedirVentanasUif ventanas;
    private final Reloj reloj;

    public EvaluarOperacionUif(
            Datos datos,
            OperacionEvaluadaRepositorio evaluadas,
            CotizacionDelDolarRepositorio cotizaciones,
            OperacionRelevanteRepositorio umbrales,
            MedicionCorregidaRepositorio correcciones,
            MedirVentanasUif ventanas,
            Reloj reloj) {
        this.datos = datos;
        this.evaluadas = evaluadas;
        this.cotizaciones = cotizaciones;
        this.umbrales = umbrales;
        this.correcciones = correcciones;
        this.ventanas = ventanas;
        this.reloj = reloj;
    }

    @Transactional
    public Salida evaluar(Operacion operacion, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> evaluar(dsl, operacion, ctx));
    }

    private Salida evaluar(DSLContext dsl, Operacion operacion, ContextoSesion ctx) {
        operacion.titularId().ifPresent(titular -> evaluadas.bloquearPersona(dsl, titular));
        Optional<String> anterior = evaluadas.estadoDe(dsl, operacion.transaccionId());
        if (anterior.filter(e -> !e.startsWith("PENDIENTE")).isPresent()) {
            return Salida.YA_ESTABA;
        }
        // El dia que cuenta es el de La Paz: es el que define la ventana y el mes que se remite.
        LocalDate fecha = operacion.ocurridaEn().atZoneSameInstant(Reloj.ZONA).toLocalDate();
        String concepto = ConceptoRog.de(operacion.tipo());

        if (operacion.titularId().isEmpty()) {
            guardar(dsl, operacion, concepto, fecha, OperacionEvaluadaRepositorio.SIN_TITULAR);
            return Salida.SIN_TITULAR;
        }
        List<Umbral> vigentes = umbrales.umbralesVigentes(dsl, concepto, fecha);
        if (vigentes.isEmpty()) {
            guardar(dsl, operacion, concepto, fecha, OperacionEvaluadaRepositorio.PENDIENTE_UMBRAL);
            return Salida.PENDIENTE;
        }
        Optional<EnDolares> medido = cotizaciones.convertir(dsl, operacion.monto(), operacion.moneda(), fecha);
        if (medido.isEmpty()) {
            guardar(dsl, operacion, concepto, fecha, OperacionEvaluadaRepositorio.PENDIENTE_TIPO_CAMBIO);
            return Salida.PENDIENTE;
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        evaluadas.guardar(
                dsl,
                operacion,
                concepto,
                fecha,
                new Resultado(OperacionEvaluadaRepositorio.EVALUADA, medido.get(), ahora));

        var nueva = new Medida(
                operacion.transaccionId(),
                concepto,
                operacion.monto(),
                operacion.moneda(),
                medido.get(),
                fecha,
                operacion.ocurridaEn());
        ventanas.alEntrar(dsl, operacion.titularId().get(), nueva, ctx);
        return Salida.EVALUADA;
    }

    /**
     * R-UIF-23 · vuelve a medir lo que esa persona tenia medido con una cotizacion que ya no es la de su dia, todo junto: primero cada
     * operacion y despues las ventanas, para no mezclar medidas viejas con nuevas.
     *
     * @return cuantas operaciones corrigio
     */
    @Transactional
    public int corregir(UUID titular, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            evaluadas.bloquearPersona(dsl, titular);
            List<Medida> corregidas = new ArrayList<>();
            for (Medida vieja : correcciones.porCorregir(dsl, titular, cotizaciones.vigenciaEnDias())) {
                EnDolares ahora = cotizaciones
                        .convertir(dsl, vieja.monto(), vieja.moneda(), vieja.fecha())
                        .orElseThrow(() -> new IllegalStateException("No rige ninguna cotizacion: se reintenta"));
                correcciones.corregir(dsl, titular, vieja, ahora);
                corregidas.add(vieja.con(ahora));
            }
            if (!corregidas.isEmpty()) {
                ventanas.alCorregir(dsl, titular, corregidas, ctx);
            }
            return corregidas.size();
        });
    }

    private void guardar(DSLContext dsl, Operacion operacion, String concepto, LocalDate fecha, String estado) {
        evaluadas.guardar(dsl, operacion, concepto, fecha, new Resultado(estado, null, null));
    }
}
