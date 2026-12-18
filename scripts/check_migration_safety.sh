#!/usr/bin/env bash
# Falha se o upgrade.sql tem comando que apaga dados/estrutura. Uma exceção consciente leva
# o comentário "-- allow-destructive: motivo" na MESMA linha do comando.
set -euo pipefail
f="${1:-backend/src/main/resources/db/upgrade.sql}"
bad=$(grep -nEi 'drop[[:space:]]+(table|column|schema|database)|truncate|delete[[:space:]]+from|alter[[:space:]]+column[^;]*[[:space:]]type[[:space:]]' "$f" | grep -vi 'allow-destructive:' || true)
if [ -n "$bad" ]; then echo "Migração destrutiva em $f:"; echo "$bad"; exit 1; fi
if grep -REn 'DDL_AUTO[:=-]+[^}]*(create|create-drop)' docker-compose.prod.yml .env.example 2>/dev/null; then
  echo "DDL_AUTO create/create-drop apaga o banco: não pode ser o padrão de produção"; exit 1; fi
echo "migração segura"
