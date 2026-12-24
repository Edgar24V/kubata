# Plano — Fechar pendências de produção do POS (TPA real, Balança serial, Build)

## Summary

Implementar as 3 pendências que faltam para o POS estar pronto para produção plena:

1. **TPA configurável** — abstração de driver com modos `SIMULADO`, `SERIAL`, `TCP` e `MANUAL`, parametrizável por posto (UI do Administrator) e com fallback em propriedades de sistema.
2. **Balança serial em tempo real** — serviço que abre a porta série (jSerialComm), lê o peso continuamente com protocolo ASCII configurável e empurra o peso para o carrinho/Ecrã do Cliente; mantém-se o parser de etiquetas EAN-13.
3. **Build/verificação** — `mvn install` para refrescar `kubata-core`/`kubata-faturacao` e correr a suíte de testes dos módulos PDV.

Decisões já confirmadas pelo utilizador: driver configurável (não protocolo de hardware fixo), balança por leitura serial, e configuração na UI do Administrator + propriedades.

## Current State Analysis

**Módulos**: `kubata-pdv-service` (backend) e `kubata-pdv-ui` (JavaFX), ambos no `pom.xml` raiz. `kubata-pdv-ui` depende de `kubata-pdv-service`.

**TPA** — [PdvTpaService.java](file:///c:/Users/HP/Documents/Antigravity/kubata/kubata-pdv-service/src/main/java/ao/allon/kubata/pdvservice/service/PdvTpaService.java): só `SIMULADO` (default, aprova localmente) e um stub `EXTERNO` (devolve não-aprovado + pede referência manual). Lê `System.getProperty("kubata.pdv.tpa.modo")`. API pública: `modoSimulado()`, `solicitarPagamento(BigDecimal, String)`, `solicitarPagamentoCartao(BigDecimal)`; record `Transacao(autorizacao, nsu, bandeira, valor, aprovada, mensagem)`. Construtor usado por testes: `PdvTpaService(AuditLogService)`.

**Balança** — [PdvBalancaParser.java](file:///c:/Users/HP/Documents/Antigravity/kubata/kubata-pdv-service/src/main/java/ao/allon/kubata/pdvservice/perifericos/PdvBalancaParser.java): estático, interpreta etiqueta EAN-13 → `Etiqueta(plu, quantidade)`. Sem leitura de porta série.

**Pontos de integração na UI** — [PdvFrenteCaixaController.java](file:///c:/Users/HP/Documents/Antigravity/kubata/kubata-pdv-ui/src/main/java/ao/allon/kubata/pdvui/controller/PdvFrenteCaixaController.java): `resolverEtiquetaBalanca(codigo)` (~L339), `solicitarPagamentoTpa(valor, bandeira)` (~L633, embrulha em `Task`), `tpaModoSimulado()` (~L628), `postoSelecionado`/`getPostoSelecionado()` (~L461). Na view, `postoCombo` seleciona o posto (~L656-667) e `executarPagamentoTpa` consome o resultado (~L1143).

**Posto** — [PostoPdv.java](file:///c:/Users/HP/Documents/Antigravity/kubata/kubata-pdv-service/src/main/java/ao/allon/kubata/pdvservice/domain/PostoPdv.java): tem `impressora`, mas nenhuma coluna de TPA/balança.

**Admin** — [PostoPdvAdminService.java](file:///c:/Users/HP/Documents/Antigravity/kubata/admin/src/main/java/ao/allon/kubata/admin/service/PostoPdvAdminService.java): acesso JDBC dialect-aware (`ensureSchema` com `addColumnSafe`, `PostoPdvDto`, `save` INSERT/UPDATE). [PostosPdvView.java](file:///c:/Users/HP/Documents/Antigravity/kubata/admin/src/main/java/ao/allon/kubata/admin/view/PostosPdvView.java): formulário com `Row`/`gridOf`, helpers `field(...)`, combo de impressoras.

**Migrações PDV** — `kubata-pdv-service/src/main/resources/db/migration/pdv/{sqlite,postgresql,mysql}/V1..V4`.

**Testes atuais** — `PdvTpaServiceTest` (3), `PdvBalancaParserTest` (5), `PdvCheckoutServiceTest` (7), `PdvFrenteCaixaControllerTest` (18) — todos a passar.

## Proposed Changes

### 1. Dependência de porta série

- **Ficheiro**: [kubata-pdv-service/pom.xml](file:///c:/Users/HP/Documents/Antigravity/kubata/kubata-pdv-service/pom.xml)
- **O quê/como**: adicionar dependência `com.fazecast:jSerialComm:2.10.4` (cross-platform, sem DLL nativa a gerir). `kubata-pdv-ui` herda transitivamente.
- **Porquê**: base para TPA SERIAL e leitura de balança.
- **Pré-requisito**: o artefacto tem de estar disponível (repo local `.m2` ou rede) no momento do build.

### 2. Configuração de periféricos por posto

- **Novo**: `kubata-pdv-service/.../perifericos/PdvPerifericosConfig.java` — record com
  `tpaModo, tpaPorta, tpaBaud, tpaHost, tpaPortaTcp, tpaTimeoutMs, balancaModo, balancaPorta, balancaBaud`.
  - `static PdvPerifericosConfig from(PostoPdv posto)`: usa o valor por posto e, se nulo/vazio, o fallback em `System.getProperty`:
    - `kubata.pdv.tpa.modo` (default `SIMULADO`), `.porta` (ex. `COM3`), `.baud` (9600), `.host`, `.portaTcp` (9100), `.timeoutMs` (15000)
    - `kubata.pdv.balanca.modo` (default `OFF`), `.porta`, `.baud` (9600)
- **Entidade**: [PostoPdv.java](file:///c:/Users/HP/Documents/Antigravity/kubata/kubata-pdv-service/src/main/java/ao/allon/kubata/pdvservice/domain/PostoPdv.java) — adicionar campos + getters/setters:
  `tpaModo`, `tpaPorta`, `tpaBaud` (Integer), `tpaHost`, `tpaPortaTcp` (Integer), `tpaTimeoutMs` (Integer), `balancaModo`, `balancaPorta`, `balancaBaud` (Integer).
- **Migração**: `db/migration/pdv/{sqlite,postgresql,mysql}/V5__Add_Perifericos_To_Postos_Pdv.sql` — `ALTER TABLE postos_pdv ADD COLUMN ...` (INTEGER/BIGINT conforme dialeto; texto VARCHAR).

### 3. Driver de TPA configurável

- **Novo pacote**: `kubata-pdv-service/.../perifericos/tpa/`
  - `TpaDriver` (interface): `PdvTpaService.Transacao autorizar(BigDecimal valor, String bandeira)`, `String getModo()`, `default boolean requerReferenciaManual()`, `default void fechar()`.
  - `TpaDriverSimulado` — move a lógica atual de `PdvTpaService` (autorização + NSU aleatórios).
  - `TpaDriverSerial` — jSerialComm; abre `tpaPorta`@`tpaBaud`, escreve a trama de pedido, lê resposta até terminador com `tpaTimeoutMs`.
  - `TpaDriverTcp` — socket para `tpaHost:tpaPortaTcp`, mesma tramitação.
  - `TpaDriverManual` — devolve `aprovada=false` + mensagem para o operador introduzir a referência (comportamento do antigo `EXTERNO`).
  - `TpaProtocolo` — `montarPedido(valor, bandeira)` / `interpretarResposta(...)`. Protocolo default documentado e configurável: pedido `VENDA;<valor>;<bandeira>\n`; resposta `APROVADO;<autorizacao>;<nsu>;<bandeira>` ou `RECUSADO;<motivo>`; terminador `\n`.
  - `TpaDriverFactory.criar(PdvPerifericosConfig)` — seleciona o driver pelo `tpaModo`.
- **Refactor**: [PdvTpaService.java](file:///c:/Users/HP/Documents/Antigravity/kubata/kubata-pdv-service/src/main/java/ao/allon/kubata/pdvservice/service/PdvTpaService.java)
  - **Manter** o construtor `PdvTpaService(AuditLogService)` e as assinaturas `solicitarPagamento(BigDecimal,String)`, `solicitarPagamentoCartao(BigDecimal)`, `modoSimulado()` (usam config a partir de propriedades — preserva os testes existentes).
  - **Adicionar** `solicitarPagamento(BigDecimal, String, PdvPerifericosConfig)` e `modoSimulado(PdvPerifericosConfig)`.
  - A auditoria (`auditLogService.log("PDV_TPA", ...)`) passa a incluir o modo real.
- **Controller**: em [PdvFrenteCaixaController.java](file:///c:/Users/HP/Documents/Antigravity/kubata/kubata-pdv-ui/src/main/java/ao/allon/kubata/pdvui/controller/PdvFrenteCaixaController.java) `solicitarPagamentoTpa(...)` e `tpaModoSimulado()` passam a construir `PdvPerifericosConfig.from(postoSelecionado)` e a chamar a variante com config (mantendo o `Task` e o consumo existente na view).

### 4. Balança serial em tempo real

- **Novo**: `kubata-pdv-service/.../perifericos/PdvBalancaSerialService.java`
  - `void abrir(PdvPerifericosConfig cfg)` — abre `balancaPorta`@`balancaBaud`, arranca thread de leitura; `void fechar()`; `boolean isLigada()`; `Optional<BigDecimal> lerPesoAtual()`; `void onPeso(Consumer<BigDecimal>)`.
  - **Novo**: `PdvBalancaProtocolo` — interpreta tramas ASCII configuráveis (linha terminada em `\n`; peso como último token numérico; regex configurável via `kubata.pdv.balanca.regex`).
  - **Manter** [PdvBalancaParser.java](file:///c:/Users/HP/Documents/Antigravity/kubata/kubata-pdv-service/src/main/java/ao/allon/kubata/pdvservice/perifericos/PdvBalancaParser.java) intacto (etiquetas).
- **UI**: em `PdvFrenteCaixaController`, ao selecionar posto com `balancaModo=SERIAL`, abrir o serviço; expor `getPesoBalanca()` (observável) e `isBalancaLigada()`. Na [PdvFrenteCaixaView.java](file:///c:/Users/HP/Documents/Antigravity/kubata/kubata-pdv-ui/src/main/java/ao/allon/kubata/pdvui/view/PdvFrenteCaixaView.java): indicador de estado da balança na action bar + ação "Capturar Peso" que aplica o peso atual à linha pesável selecionada (via `parseQuantidade` já existente). Sem balança configurada, o comportamento atual (etiqueta) mantém-se.

### 5. UI e serviço do Administrator

- [PostoPdvAdminService.java](file:///c:/Users/HP/Documents/Antigravity/kubata/admin/src/main/java/ao/allon/kubata/admin/service/PostoPdvAdminService.java): estender `PostoPdvDto` com os 9 campos novos; atualizar `SELECT`/mapeamento, `INSERT` e `UPDATE`; acrescentar `addColumnSafe(...)` em `ensureSchema()` para os 3 dialetos.
- [PostosPdvView.java](file:///c:/Users/HP/Documents/Antigravity/kubata/admin/src/main/java/ao/allon/kubata/admin/view/PostosPdvView.java): acrescentar `Row`s ao formulário:
  - **TPA**: modo (`ComboBox` SIMULADO/SERIAL/TCP/MANUAL), porta, baud, host, porta TCP, timeout ms.
  - **Balança**: modo (`ComboBox` OFF/SERIAL), porta, baud.
  - Ligar os campos ao `save(...)` existente (mesmo padrão de `impressora`).

### 6. Migrações

- Criar `V5__Add_Perifericos_To_Postos_Pdv.sql` nos três dialetos com as 9 colunas, alinhado com a entidade e com o `ensureSchema` do Admin (evitar drift SQLite/PostgreSQL).

## Assumptions & Decisions

- Protocolo do TPA e da balança é **genérico e configurável** (não específico de um modelo/acquirente) — decisão do utilizador.
- O TPA abre/fecha a porta por transação (mais robusto); a balança mantém a porta aberta em background (leitura contínua).
- Compatibilidade retroativa: `PdvTpaService` mantém o construtor e assinaturas antigos, para não quebrar `PdvTpaServiceTest`/`PdvFrenteCaixaControllerTest`.
- Ausência de hardware nunca bloqueia a venda: fallbacks `SIMULADO` (TPA) e etiqueta EAN-13 (balança); falhas de hardware são auditadas.
- `jSerialComm` é a biblioteca escolhida pela portabilidade.

## Verification

1. **Build/dependências**: `mvn install -DskipTests` na raiz (refresca `kubata-core`/`kubata-faturacao` e descarrega `jSerialComm`).
2. **Testes**: `mvn -pl kubata-pdv-service,kubata-pdv-ui test` → esperado **0 falhas** (33 existentes + novos).
3. **Testes novos a acrescentar**:
   - `TpaDriverFactory` seleciona o driver correto para cada `tpaModo`.
   - `TpaProtocolo` monta o pedido e interpreta respostas `APROVADO`/`RECUSADO`.
   - `TpaDriverManual` devolve `aprovada=false`.
   - `PdvBalancaProtocolo` interpreta tramas de exemplo (peso válido/inválido).
   - `PdvPerifericosConfig.from(...)` — precedência posto > propriedades > default.
4. **Admin**: criar/editar posto com periféricos e confirmar persistência (SQLite; e PostgreSQL se disponível).
5. **Manual (se hardware disponível)**: posto configurado em `SERIAL`/`TCP` → venda com cartão; balança serial → peso refletido no carrinho/Ecrã do Cliente.
