# Guion del recorrido del extracto

Copia de lo que se corrió el 2026-12-25 sobre `75197db70`; acá solo se cambiaron las rutas fijas por `RAIZ` y `TRABAJO`, y **con ese
cambio no se volvió a correr**. Usa `recorridos_t2.py` de T2. `TRABAJO` va fuera del repositorio: ahí se generan secretos descartables.

    export RAIZ=<raíz del repositorio> TRABAJO=<carpeta de trabajo>
    bash levantar_17.sh && python3 recorrido_extracto.py && node pagina.js
