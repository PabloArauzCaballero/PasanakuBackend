package bo.aportaya.publicidad.dominio.anuncios;

import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import java.util.UUID;

/** Un lugar de la app con su espacio y cuantos anuncios se turnan ahora. */
public record LugarConCupo(LugarDeAnuncio lugar, UUID espacioId, int capacidad, int ocupados) {}
