-- A instalação não recebe Professional automaticamente.
-- Desativa apenas a linha histórica de demonstração sem chave assinada.
UPDATE adm_licenca
SET ativa = FALSE
WHERE UPPER(COALESCE(titular, '')) = 'KUBATA'
  AND COALESCE(TRIM(chave_licenca), '') = '';
