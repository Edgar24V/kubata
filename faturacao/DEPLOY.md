# Guia de Deploy e Migração de Ambientes

Este documento descreve o processo de deploy e gestão de ambientes para a aplicação **Kubata Faturação**, utilizando **SQLite** para Desenvolvimento/Testes e **PostgreSQL** para Produção.

## Estrutura de Migração

A aplicação utiliza o **Flyway** para versionamento de banco de dados, com scripts segregados por tipo de banco:

- **SQLite (Dev/Test)**: `src/main/resources/db/migration/sqlite`
- **PostgreSQL (Prod)**: `src/main/resources/db/migration/postgresql`

## Perfis de Configuração

A aplicação seleciona automaticamente as migrações e configurações corretas baseada no perfil ativo:

| Perfil | Banco de Dados | Arquivo de Configuração | Uso Recomendado |
| :--- | :--- | :--- | :--- |
| `sqlite` | SQLite (Arquivo) | `application-sqlite.properties` | Desenvolvimento Local |
| `test` | SQLite (Memória) | `application-test.properties` | Testes Automatizados |
| `prod` | PostgreSQL | `application-prod.properties` | Produção / Homologação |

O perfil padrão é `sqlite`.

## Deploy em Produção (PostgreSQL)

### Pré-requisitos
- Servidor PostgreSQL 13+
- Java 21 (JDK/JRE compatível com o bytecode do projeto)
- Variáveis de ambiente configuradas

### Configuração de Variáveis de Ambiente
Configure os valores reais no servidor ou gestor de segredos. Não guarde credenciais no Git. A integração AGT deve permanecer desativada até à homologação oficial.

Além das variáveis da base de dados, configure a chave pública de licenciamento e os segredos AGT apenas quando forem oficialmente disponibilizados:

```bash
export SPRING_PROFILES_ACTIVE=prod
export DB_URL=jdbc:postgresql://<HOST>:<PORT>/<DB_NAME>
export DB_USERNAME=<SEU_USUARIO>
export DB_PASSWORD=<SUA_SENHA>
export DB_SCHEMA=public
export KUBATA_LICENCA_PUBLIC_KEY='<CHAVE_PUBLICA_ED25519>'
export KUBATA_AGT_API_ENABLED=false
export KUBATA_AGT_VALIDATION_VERIFIED=false
# Definir true apenas depois de confirmar documentalmente o número oficial AGT
# guardado nos dados da empresa emitente.
# Só depois da homologação: KUBATA_AGT_API_URL, KUBATA_AGT_API_KEY,
# KUBATA_AGT_CERTIFICADO_PATH, KUBATA_AGT_CERTIFICADO_PASSWORD
```

### Execução
Para iniciar a aplicação em modo de produção:

```bash
java -jar faturacao/target/kubata-faturacao-1.0.0-SNAPSHOT-exec.jar
```
Ou passando as propriedades via linha de comando:

```bash
java -Dspring.profiles.active=prod \
     -Dspring.datasource.url=jdbc:postgresql://localhost:5432/kubata_db \
     -Dspring.datasource.username=postgres \
     -Dspring.datasource.password=secret \
     -jar kubata-faturacao.jar
```

## Desenvolvimento e Testes (SQLite)

Para rodar localmente com SQLite (banco criado em `kubata.db`):
```bash
mvn spring-boot:run
# ou
mvn spring-boot:run -Dspring-boot.run.profiles=sqlite
```

Para rodar os testes:
```bash
mvn test
```

## Validando Migrações

### Adicionando Nova Migração
1. Crie o script SQL na pasta `src/main/resources/db/migration/sqlite` com sintaxe compatível com SQLite.
2. Crie o script equivalente na pasta `src/main/resources/db/migration/postgresql` com sintaxe PostgreSQL (`BIGSERIAL`, `TIMESTAMP`, etc.).
3. Mantenha o versionamento (`Vxx__Descricao.sql`) sincronizado entre as pastas.

### Testes de Integridade
O pipeline de testes valida automaticamente a integridade dos scripts:
- `FlywayMigrationTest`: Valida migrações SQLite.
- `PostgresMigrationTest`: Valida migrações PostgreSQL (usando H2 em modo de compatibilidade).


## Bloqueio de produção fiscal

O perfil `prod` não inclui endpoints, credenciais, NIF, certificado ou número de validação fictícios. O envio AGT fica desativado por defeito. A exportação SAF-T em produção exige `KUBATA_AGT_VALIDATION_VERIFIED=true`, que só deve ser definido depois de confirmar documentalmente o número oficial guardado nos dados da empresa. Antes de emitir documentos reais, é obrigatório configurar os dados oficiais, concluir homologação AGT, validar SAF-T (AO) com o XSD/validador oficial e testar instalação, migração e restauro em PostgreSQL real. Build verde não equivale a certificação fiscal.
