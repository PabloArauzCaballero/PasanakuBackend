package bo.aportaya.auditoria.dominio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** CU-190 · Un error agrupado, como lo ve quien lo atiende. No trae nada de una sesion en particular. */
public record GrupoDeErrores(
        UUID id,
        String superficie,
        String tipo,
        Optional<String> codigo,
        String pantalla,
        String estado,
        long veces,
        long sesiones,
        String ultimaVersion,
        OffsetDateTime primeraVezEn,
        OffsetDateTime ultimaVezEn,
        Optional<OffsetDateTime> resueltoEn) {

    /** Cuanto se vio en una version. */
    public record EnVersion(String version, long veces, long sesiones, OffsetDateTime ultimaVezEn) {}

    /** La ficha: el grupo, sus pasos de codigo, las versiones y los ultimos pedidos del servidor que fallaron. */
    public record Ficha(GrupoDeErrores grupo, List<String> pasos, List<EnVersion> versiones, List<String> trazas) {}

    public record Pagina(List<GrupoDeErrores> items, long total) {}
}
