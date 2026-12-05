#!/usr/bin/env bash
# Genera la evidencia literal de H2.S1.M1. Correr desde la raiz del worktree.
set -u
echo "# H2.S1.M1 — mapa de carpetas de la raiz: salida literal (2026-12-03, EJEC-E1)"
echo "# Base: origin/dev. Solo lectura: ningun archivo se movio."
echo; echo '$ git log -1 --format="%H %s" origin/dev'; git log -1 --format="%H %s" origin/dev
echo; echo '$ git ls-files | cut -d/ -f1 | sed "s/^\"//" | sort | uniq -c   # entradas versionadas de la raiz (el " inicial es de rutas con acentos citadas)'
git ls-files | cut -d/ -f1 | sed 's/^"//' | sort | uniq -c
echo; echo '$ git ls-files | cut -d/ -f1 | sed "s/^\"//" | sort -u | wc -l'
git ls-files | cut -d/ -f1 | sed 's/^"//' | sort -u | wc -l
echo; echo '$ ls -A   # worktree: .git es un archivo de worktree; .agents/.claude son config de agentes'
ls -A
echo; echo '$ ls -d infra docs/planes docs/entregables docs/evidencia docs/PROGRESO.md docs/PENDIENTES.md herramientas/extraer_anexos.py   # choques de destino'
ls -d infra docs/planes docs/entregables docs/evidencia docs/PROGRESO.md docs/PENDIENTES.md herramientas/extraer_anexos.py 2>&1; echo "exit=$?"
echo; echo '$ ls docs   # destino del grupo docs'; ls docs
echo; echo '$ ls tools herramientas herramientas/*'; ls tools herramientas herramientas/*
echo; echo '$ ls bd despliegue sql seeders carga carga/k6'; ls bd despliegue sql seeders carga carga/k6
echo; echo '$ git ls-tree --name-only HEAD evidencia/ entregables/'; git ls-tree --name-only HEAD evidencia/ entregables/
echo; echo '$ git ls-tree --name-only HEAD planes/ | wc -l'; git ls-tree --name-only HEAD planes/ | wc -l
echo; echo '$ grep -nE "include|raiz|despliegue/|sql/|seeders/" bd/build.gradle.kts settings.gradle.kts'
grep -nE 'include|raiz|despliegue/|sql/|seeders/' bd/build.gradle.kts settings.gradle.kts | head -20
echo; echo '$ grep -nE "^(planes|seeders|docs|scripts|landing|!scripts)" .dockerignore'
grep -nE '^(planes|seeders|docs|scripts|landing|!scripts)' .dockerignore
echo; echo '$ grep -nE "COPY (bd|sql|scripts|despliegue)" despliegue/Dockerfile despliegue/Dockerfile.esquema'
grep -nE 'COPY (bd|sql|scripts|despliegue)' despliegue/Dockerfile despliegue/Dockerfile.esquema
echo; echo '$ grep -nE "^/(sql|despliegue|seeders|planes|bd|carga|tools)/" .github/CODEOWNERS'
grep -nE '^/(sql|despliegue|seeders|planes|bd|carga|tools)/' .github/CODEOWNERS
echo; echo '$ grep -nE "resolve\(\"sql\"\)" plataforma/comun-pruebas/src/main/java/bo/aportaya/plataforma/pruebas/BaseDePrueba.java   # la raiz se detecta por sql/'
grep -nE 'resolve\("sql"\)' plataforma/comun-pruebas/src/main/java/bo/aportaya/plataforma/pruebas/BaseDePrueba.java
echo; echo '$ grep -n "despliegue/\|sql/\|bd/\|seeders/" "docs/Arquitectura/Estructura del repositorio.md" docs/Arquitectura/repository-boundaries.md | head'
grep -nE 'despliegue/|sql/|bd/|seeders/' "docs/Arquitectura/Estructura del repositorio.md" docs/Arquitectura/repository-boundaries.md | head
