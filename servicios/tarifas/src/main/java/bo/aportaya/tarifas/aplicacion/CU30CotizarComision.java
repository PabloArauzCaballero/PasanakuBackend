package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.tarifas.dominio.CalculoDeComision;
import bo.aportaya.tarifas.dominio.VigenciaDeCotizacion;
import bo.aportaya.tarifas.infraestructura.CotizacionRepositorio;
import bo.aportaya.tarifas.infraestructura.TarifarioRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-30 · Cotizar la comision antes de operar.
 *
 * <p>Que el usuario vea el numero final **antes** de aceptar, y que ese numero quede
 * guardado con su desglose. El reclamo tipico no es «me cobraron de mas»: es «nadie me
 * aviso».
 *
 * <p>Una operacion sin concepto NO es gratuita: le falta su tarifa. Se rechaza (AP-CU30-01) en vez de regalarla; lo gratuito se
 * escribe en el tarifario con metodo GRATUITO, y {@code scripts/verificar_tarifas.py} comprueba que no falte ninguna.
 */
@Service
public class CU30CotizarComision {

    private final Datos datos;
    private final TarifarioRepositorio tarifarios;
    private final CotizacionRepositorio cotizaciones;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Duration vigenciaDeLaCotizacion;
    private final PrecioDeUnaOperacion precios;

    public CU30CotizarComision(
            Datos datos,
            TarifarioRepositorio tarifarios,
            CotizacionRepositorio cotizaciones,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.comisiones.vigencia-de-cotizacion}") Duration vigenciaDeLaCotizacion,
            PrecioDeUnaOperacion precios) {
        this.datos = datos;
        this.tarifarios = tarifarios;
        this.cotizaciones = cotizaciones;
        this.outbox = outbox;
        this.reloj = reloj;
        this.vigenciaDeLaCotizacion = vigenciaDeLaCotizacion;
        this.precios = precios;
    }

    @Transactional
    public SalidaCotizacion cotizar(EntradaCotizacion entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            // Invariante 7: la clave se valida ANTES de escribir.
            var repetida =
                    cotizaciones.porClave(dsl, ctx.usuarioId(), entrada.referenciaId(), entrada.claveIdempotencia());
            if (repetida.isPresent()) {
                return laDeAntes(repetida.get(), entrada);
            }

            // R-TAR-07: si el grupo tiene tarifa congelada manda el snapshot. Perder el
            // precio pactado a mitad del pasanaku es cambiarle las reglas a alguien que
            // ya no se puede ir sin perder lo que puso.
            UUID tarifarioId = entrada.grupoId()
                    .flatMap(grupo -> tarifarios.tarifarioCongelado(dsl, grupo))
                    .or(() -> tarifarios.vigente(dsl, entrada.codigoTarifario(), ahora))
                    // AP-CU30-02 · R-CON-07: sin tarifario publicado no se cobra nada.
                    // Denegar por omision (invariante 9).
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(30, 2), "No hay tarifario vigente para " + entrada.codigoTarifario() + "."));

            var precio = precios.calcular(dsl, tarifarioId, entrada.hechoGenerador(), entrada.montoBase(), ahora);
            var calculo = precio.calculo();

            var vigencia = VigenciaDeCotizacion.desde(ahora, vigenciaDeLaCotizacion);
            var guardada = cotizaciones.guardar(
                    dsl,
                    precio.conceptoId(),
                    tarifarioId,
                    entrada.referenciaTipo(),
                    entrada.referenciaId(),
                    calculo,
                    aJson(precio.desglose()),
                    vigencia.validaHasta(),
                    ahora,
                    entrada.claveIdempotencia(),
                    ctx.usuarioId(),
                    HuellaDeCotizacion.de(entrada));
            if (guardada.isEmpty()) {
                // Otra igual a la vez: la operacion es retomable, asi que puede pasar. Vale la que entro primero.
                return laDeAntes(
                        cotizaciones
                                .porClave(dsl, ctx.usuarioId(), entrada.referenciaId(), entrada.claveIdempotencia())
                                .orElseThrow(),
                        entrada);
            }
            UUID cotizacionId = guardada.get();

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "tarifas.comision_cotizada",
                            "cotizacion_comision",
                            cotizacionId,
                            Map.of(
                                    "conceptoCodigo", precio.conceptoCodigo(),
                                    "montoTotal", calculo.montoTotal().toString(),
                                    "validaHasta", vigencia.validaHasta().toString()),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaCotizacion(
                    cotizacionId,
                    calculo.montoComision(),
                    calculo.montoImpuesto(),
                    calculo.montoTotal(),
                    precio.desglose(),
                    vigencia.validaHasta(),
                    true);
        });
    }

    private static SalidaCotizacion laDeAntes(CotizacionRepositorio.Cotizacion previa, EntradaCotizacion entrada) {
        exigirElMismoPedido(previa, entrada);
        return new SalidaCotizacion(
                previa.id(),
                previa.montoComision(),
                previa.montoImpuesto(),
                previa.montoTotal(),
                List.of(),
                previa.validaHasta(),
                false);
    }

    /** R-TAR-23: nunca se devuelve el precio de otro importe, otro hecho u otro tarifario porque la clave se repitio. */
    private static void exigirElMismoPedido(CotizacionRepositorio.Cotizacion previa, EntradaCotizacion entrada) {
        if (!HuellaDeCotizacion.de(entrada).equals(previa.huellaPedido())) {
            throw new ConflictoDeEstado(
                    CodigoError.de(30, 7), "Esa clave de idempotencia ya cotizo otra operacion o otro importe.");
        }
    }

    /** El usuario acepto el numero que se le mostro. Sin esto no hay consentimiento. */
    @Transactional
    public boolean aceptar(UUID cotizacionId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var cotizacion = cotizaciones
                    .ver(dsl, cotizacionId)
                    // La de otra cuenta no existe para quien pregunta: ni se acepta ni se cuenta que esta (R-TAR-23).
                    .filter(c -> ctx.usuarioId().equals(c.cotizadaPor()))
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(30, 2), "Esa cotizacion no existe."));
            // AP-CU30-03: nunca se acepta una cotizacion vencida. El precio que se
            // acepta tiene que ser el que se vio, y el que se vio ya caduco.
            if (new VigenciaDeCotizacion(cotizacion.validaHasta()).vencidaEn(ahora)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(30, 3), "Esa cotizacion vencio: hay que recalcular antes de cobrar.");
            }
            return cotizaciones.aceptar(dsl, cotizacionId, ahora);
        });
    }

    private String aJson(List<CalculoDeComision.LineaDesglose> desglose) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < desglose.size(); i++) {
            var linea = desglose.get(i);
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"concepto\":\"")
                    .append(escapar(linea.concepto()))
                    .append("\",\"detalle\":\"")
                    .append(escapar(linea.detalle()))
                    .append("\",\"monto\":\"")
                    .append(linea.monto())
                    .append("\"}");
        }
        return json.append(']').toString();
    }

    private String escapar(String texto) {
        return texto.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    public record EntradaCotizacion(
            String claveIdempotencia,
            String codigoTarifario,
            String hechoGenerador,
            String referenciaTipo,
            UUID referenciaId,
            Dinero montoBase,
            Optional<UUID> grupoId) {}

    public record SalidaCotizacion(
            UUID cotizacionId,
            Dinero montoComision,
            Dinero montoImpuesto,
            Dinero montoTotal,
            List<CalculoDeComision.LineaDesglose> desglose,
            OffsetDateTime validaHasta,
            boolean esNueva) {}
}
