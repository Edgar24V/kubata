-- Verifica a dependência do esquema partilhado do Core.
-- A Faturação é a proprietária das migrações PostgreSQL de users e da Contabilidade.
-- O RH não recria estas tabelas, para evitar conflitos quando os módulos partilham a BD.

DO $rh$
BEGIN
    IF to_regclass('users') IS NULL THEN
        RAISE EXCEPTION
            'Tabela users não encontrada no schema %. Execute primeiro as migrações PostgreSQL do Kubata Faturação.',
            current_schema();
    END IF;
END;
$rh$;
