package ao.allon.kubata.faturacao.domain.enums;

/**
 * Tipo de cliente da tabela partilhada {@code clientes}.
 *
 * <p>Os valores têm de ser compatíveis com os utilizados pelo Kubata Administrator
 * (módulo vendas), que é a fonte de verdade da tabela partilhada. Ao ler um registo
 * cujo {@code tipo} não exista no enum, o Hibernate falha com
 * {@code No enum constant ...}. Por isso este conjunto inclui todos os valores
 * possíveis na tabela.</p>
 */
public enum TipoCliente {
    CONSUMIDOR_FINAL,
    EMPRESA,
    SINGULAR,
    ORGAO_PUBLICO,
    /** Legado: registos antigos criados pelo Faturação. Mantido apenas para leitura. */
    PARTICULAR
}
