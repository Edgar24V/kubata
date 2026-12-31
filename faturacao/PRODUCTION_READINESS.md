# Kubata Faturação e POS — critérios de prontidão para produção

**Estado atual: NÃO LIBERADO para emissão fiscal real.** Este documento separa proteções incluídas no código dos requisitos de validação externa.

## Proteções incluídas nesta alteração

- O CI cria a pasta usada pela base SQLite do runner; os testes deixam de depender de uma pasta `Kubata` que não existe no agente Windows.
- O licenciamento falha em segurança: produção exige uma chave KB2 Ed25519 válida, com módulos explicitamente declarados; sem licença, sem flag, com licença expirada, chave manual/KB1 ou módulo não incluído, o acesso é negado.
- Uma instalação sem licença não assume a edição Professional.
- Migrações novas desativam apenas a licença histórica de demonstração `Kubata` sem chave, preservando licenças de clientes.
- O POS recusa aprovar cartões em modo simulado ou desconhecido quando `prod` está ativo.
- A integração AGT deixa de devolver respostas simuladas em produção, exige endpoint e API key fornecidos oficialmente e não apresenta qualquer NIF não consultado como validado, incluindo o NIF especial de Consumidor Final.
- A assinatura fiscal em produção bloqueia assinaturas de desenvolvimento e HMAC; exige certificado RSA/PKCS#12 configurado.
- O exportador SAF-T deixa de inventar `0000/AGT/2024`; em produção exige número não demonstrativo e confirmação documental explícita via `KUBATA_AGT_VALIDATION_VERIFIED=true` (desativada por defeito).
- O perfil PostgreSQL de produção não contém endpoint, credencial, NIF ou certificado AGT fictício; o envio AGT permanece desativado por defeito.
- O guia de deploy foi alinhado para Java 21.

## Matriz comercial de referência no código

| Edição | Vendas | Inventário/Stock | POS | Compras | Financeiro | Contabilidade | RH | Fiscal |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Starter | Sim | Sim | Não | Não | Não | Não | Não | Não |
| POS | Sim | Sim | Sim | Não | Não | Não | Não | Não |
| Professional | Sim | Sim | Sim | Sim | Sim | Sim | Sim | Sim |

A matriz define licenciamento, não certifica a completude funcional de cada módulo. A autorização é aplicada no serviço; a UI deve apenas refletir o estado devolvido pelo servidor.

## Bloqueadores externos ainda obrigatórios

1. **AGT:** obter endpoint, credenciais, número oficial de validação do software e certificado autorizados; concluir homologação com o ambiente oficial. Não usar identificadores de demonstração.
2. **SAF-T (AO):** validar todos os elementos do XML com o XSD e os validadores oficiais da versão aplicável, incluindo dados mestres, séries, documentos, pagamentos, impostos, hashes e totais.
3. **Regras fiscais:** validar taxas, isenções, retenções, arredondamentos, documentos retificativos, recibos parciais e contingência com um responsável fiscal.
4. **PostgreSQL:** executar instalação limpa, atualização de uma base existente, concorrência de numeração, recuperação após falha e backup/restauro num PostgreSQL real.
5. **Multempresa:** provar isolamento por empresa e exercício em todos os cadastros, documentos, séries, stock, tesouraria e relatórios.
6. **POS real:** testar o TPA com o adquirente/modelo efetivamente usado, impressora, gaveta, leitor e balança suportados; validar timeouts, duplicação, reversão e reconciliação.
7. **Release:** pipeline completa verde, smoke tests em Windows e evidência de aceitação para cada integração externa.

## Comandos de validação

```bash
mvn -B -pl core -am test
mvn -B -pl faturacao -am test
mvn -B -pl kubata-pdv-service,kubata-pdv-ui -am test
mvn -B package
```

Os testes automatizados não substituem homologação AGT, certificação, nem ensaios com hardware e PostgreSQL reais. Até esses pontos estarem concluídos, não declarar o Kubata certificado ou pronto para emissão fiscal em produção.
