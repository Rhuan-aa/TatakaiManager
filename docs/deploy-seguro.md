# Deploy sem perder dados

- O banco (Aiven Postgres + Mongo Atlas) é externo: o deploy só troca o código, nunca recria o banco.
- Produção roda `DDL_AUTO=validate` (o compose agora usa `validate` por padrão) e o app aplica `db/upgrade.sql` no boot:
  só cria tabela/coluna que falta, idempotente.
- `.github/workflows/ci.yml` bloqueia a mudança se: os testes falham; `scripts/check_migration_safety.sh` acha
  DROP TABLE/COLUMN, TRUNCATE, DELETE FROM ou troca de tipo (exceção consciente: `-- allow-destructive: motivo` na linha);
  o `upgrade.sql` não sobe um banco vazio duas vezes; ou o app não passa no `validate` do Hibernate.
- Em `main`, depois de tudo verde, `db-backup.yml` faz pg_dump + mongodump criptografados (artefato, 14 dias). Também roda todo dia às 06:00 UTC.
- Configuração manual, uma vez:
  1. GitHub → Settings → Secrets → Actions: `AIVEN_PG_URL`, `MONGO_URI`, `BACKUP_PASSPHRASE`.
  2. Render → serviço do backend → Settings → Auto-Deploy = **After CI Checks Pass**.
  3. GitHub → branch protection em `main`: exigir os checks `backend`, `frontend` e `migration`.
- Restaurar: `gpg -d backup.tar.gpg | tar x` e `pg_restore --clean --if-exists -d "$URL" pg.dump`; Mongo: `mongorestore --archive=mongo.archive --gzip`.
- Ao mudar uma entidade, regenere o upgrade com `scripts/gen_upgrade_sql.py` e commite junto.
