-- Remove a licença Professional de demonstração criada por migrações antigas.
-- Licenças reais (com chave ou titular diferente) são preservadas.
UPDATE adm_licenca
SET ativa = 0
WHERE UPPER(COALESCE(titular, '')) = 'KUBATA'
  AND COALESCE(TRIM(chave_licenca), '') = '';
