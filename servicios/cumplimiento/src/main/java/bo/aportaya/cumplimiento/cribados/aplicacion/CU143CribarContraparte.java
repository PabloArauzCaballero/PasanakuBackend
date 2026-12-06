package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-143 (lado cumplimiento) · cribar una contraparte contra las listas restrictivas vigentes.
 *
 * <p>Lo pide SOLO publicidad, al abrir el expediente KYB de un socio. Idempotente por clave: la repetida devuelve el
 * mismo cribado sin volver a cotejar (el indice unico decide la carrera). Los nombres y el NIT viajan en el cuerpo, se
 * normalizan y se cotejan en memoria, y NO se persisten: la fila guarda resultado, cantidad y versiones de las listas.
 *
 * <p>Si las listas no estan disponibles el cribado falla cerrado ({@link FuenteDeListas.ListasNoDisponibles}) y no se
 * registra nada: nunca se da por limpia una contraparte que no se pudo cotejar.
 *
 * <p>Una coincidencia deja el cribado en {@code COINCIDENCIA_POTENCIAL}: esa fila es el pendiente del oficial
 * ({@link CU143ResolverCribado}). No se levanta una alerta de monitoreo porque {@code alerta_monitoreo_lft} exige una
 * persona y una regla y la contraparte es una empresa (brecha L3-A3 del plan del lote).
 */
@Service
public class CU143CribarContraparte {

    static final String SOLICITANTE = "SERVICIO_PUBLICIDAD";
    private static final String PREFIJO_CLAVE = "CRIBADO:";

    private final Datos datos;
    private final CribadosRepositorio cribados;
    private final FuenteDeListas listas;
    private final Reloj reloj;
    private final double umbralDeSimilitud;

    public CU143CribarContraparte(
            Datos datos,
            CribadosRepositorio cribados,
            FuenteDeListas listas,
            Reloj reloj,
            @Value("${cumplimiento.cribado.umbral-similitud:0.9}") double umbralDeSimilitud) {
        this.datos = datos;
        this.cribados = cribados;
        this.listas = listas;
        this.reloj = reloj;
        this.umbralDeSimilitud = umbralDeSimilitud;
    }

    public record Entrada(UUID referenciaId, String razonSocial, String nit, UUID representanteUsuarioId) {
        @Override
        public String toString() {
            return "Entrada[referenciaId=" + referenciaId + ", razonSocial=REDACTADA, nit=REDACTADO]";
        }
    }

    @Transactional
    public FichaDeCribado ejecutar(UUID clave, Entrada entrada, ContextoSesion ctx) {
        String claveGuardada = PREFIJO_CLAVE + clave;
        Optional<FichaDeCribado> previo = datos.conContexto(ctx, dsl -> cribados.porClave(dsl, claveGuardada));
        if (previo.isPresent()) {
            return previo.get();
        }
        // Fuera de la escritura y antes de ella: si las listas no responden, no queda fila a medias.
        Cotejo.Instantanea vigentes = listas.vigentes();
        Cotejo.Veredicto veredicto =
                Cotejo.cotejar(NombreNormalizado.de(entrada.razonSocial()), entrada.nit(), vigentes, umbralDeSimilitud);
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            cribados.insertar(
                    dsl,
                    new CribadosRepositorio.Nuevo(
                            entrada.referenciaId(),
                            entrada.representanteUsuarioId(),
                            veredicto.resultado().name(),
                            veredicto.coincidencias(),
                            vigentes.versiones(),
                            SOLICITANTE,
                            claveGuardada,
                            ahora));
            return cribados.porClave(dsl, claveGuardada).orElseThrow();
        });
    }
}
