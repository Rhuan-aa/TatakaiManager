package com.tatakai.manager.catalog.dto.response;

import java.util.List;

/** Números derivados de uma montagem (técnica ou base) e problemas encontrados. `spCosts`: um por variação; vazio em base. */
public record AssemblyCheck(int rawComplexity, int finalComplexity, List<Integer> spCosts, int trainingPoints,
                            int ceiling, List<String> issues) {

    /** O teto não impede o pedido: há traços, Specs e Conhecimentos que o furam, e quem decide é o Mestre. */
    public List<String> blockingIssues() {
        return issues.stream().filter(i -> !i.contains("acima do teto")).toList();
    }
}
