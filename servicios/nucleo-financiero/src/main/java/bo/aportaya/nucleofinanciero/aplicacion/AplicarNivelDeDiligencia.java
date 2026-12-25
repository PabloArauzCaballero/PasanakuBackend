package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.NivelDeDiligenciaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-02, paso 5 · cuando {@code cumplimiento} aprueba la diligencia de una persona, su billetera pasa a ese nivel. Los topes no se
 * copian: se resuelven al evaluar (CU-40), por el nivel.
 *
 * <p>El nivel es el del evento, tal cual. No sale de la verificacion de identidad: una persona verificada nace SIMPLIFICADA
 * (CU-01) y sube recien cuando un analista aprueba sus papeles.
 *
 * <p>Una vez por evento (la marca va en la misma transaccion) y en orden: una decision anterior a la ultima aplicada no cambia nada,
 * aunque llegue despues.
 */
@Service
public class AplicarNivelDeDiligencia {

    public static final String CONSUMIDOR = "nucleo-financiero.diligencias-elevadas";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e4");

    private static final Set<String> NIVELES = Set.of("SIMPLIFICADA", "ESTANDAR", "AMPLIADA", "REFORZADA");

    public enum Resultado {
        CAMBIADO,
        SIN_CAMBIO,
        DUPLICADO
    }

    public record DiligenciaElevada(
            UUID eventoId, UUID correlationId, UUID usuarioId, String nivel, OffsetDateTime decididaEn) {

        public DiligenciaElevada {
            if (!NIVELES.contains(nivel)) {
                throw new IllegalArgumentException("nivel de diligencia desconocido para una billetera: " + nivel);
            }
        }
    }

    private final Datos datos;
    private final NivelDeDiligenciaRepositorio niveles;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("nucleo_financiero");

    public AplicarNivelDeDiligencia(Datos datos, NivelDeDiligenciaRepositorio niveles, Reloj reloj) {
        this.datos = datos;
        this.niveles = niveles;
        this.reloj = reloj;
    }

    @Transactional
    public Resultado aplicar(DiligenciaElevada e) {
        var sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            if (!niveles.tieneBilletera(dsl, e.usuarioId())) {
                // La billetera se abre con el alta. Si todavia no esta, falta procesar ese aviso: se reintenta.
                throw new IllegalStateException("La persona todavia no tiene billetera: no se puede aplicar su nivel.");
            }
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            var resultado = Resultado.SIN_CAMBIO;
            for (var c : niveles.cambiar(dsl, e.usuarioId(), e.nivel(), e.decididaEn())) {
                if (!c.anterior().equals(e.nivel())) {
                    niveles.pasarLoConsumido(dsl, c.cuentaId(), c.anterior(), e.nivel(), ahora);
                    niveles.anotar(dsl, c.cuentaId(), c.anterior(), e.nivel(), e.correlationId(), ahora);
                    resultado = Resultado.CAMBIADO;
                }
            }
            return resultado;
        });
    }
}
