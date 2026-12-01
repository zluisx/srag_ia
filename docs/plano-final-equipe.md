# Plano final da equipe (até 03/12/2026)

Cada integrante precisa de **commits próprios** antes da entrega (enunciado, seção 8.1 e 10.3: a nota da entrevista é individual e considera o histórico). Cada tarefa abaixo é pequena, gera um commit e dá assunto para a entrevista. Preencha o nome de cada responsável e marque ao concluir.

| # | Tarefa | Arquivos | Quem | Pronto? |
|---|---|---|---|---|
| 1 | Preencher a tabela de integrantes e contribuições no README (todos, com nome real) | `README.md` | todos | ☐ |
| 2 | Confirmar com a professora que a base INFLUD26 é aceita e anotar a resposta no README | `README.md` | ______ | ☐ |
| 3 | Decidir, com o grupo, se as 12 doenças prévias ficam (ganho pequeno, dado sensível). Se saírem, avisar antes de mexer no modelo | `docs/governanca.md` | ______ | ☐ |
| 4 | Regravar o vídeo de até 10 minutos seguindo a seção 7 do roteiro e conferir a duração | `docs/demonstracao.mp4` | ______ | ☐ |
| 5 | Ler o model card e a governança e corrigir qualquer frase que não consiga defender | `docs/model-card.md`, `docs/governanca.md` | ______ | ☐ |
| 6 | Teste manual de ponta a ponta no clone limpo, seguindo só o README (anotar o que travou) | `README.md` | ______ | ☐ |
| 7 | Declarar outra ferramenta de IA generativa, se alguém usou | `README.md` | quem usou | ☐ |
| 8 | Simulado de entrevista: cada pessoa responde 10 perguntas de `docs/roteiro_defesa.md` sobre a parte **de outra** pessoa | `docs/roteiro_defesa.md` | todos | ☐ |

## Como cada um pode gerar commits que mostrem participação de verdade
- Corrigir um erro de texto ou uma frase confusa em qualquer documento.
- Acrescentar um teste: por exemplo, mais um caso inválido em `backend/src/test/java/br/edu/srag/ErrosTest.java`.
- Rodar `python -m unittest discover -s tests -t .` e `backend/mvnw test`, e registrar o resultado no PR.

## Divisão sugerida para a entrevista (cada um domina uma parte e conhece o resto)
- **IA:** alvo, vazamento, modelos, limiar, explicação, limitações.
- **Governança:** catálogo, classificação, k-anonimato, papéis, retenção, art. 20.
- **Back-end:** camadas, JWT e refresh, perfis, histórico, validação, testes.
- **Front-end e demonstração:** telas, acessibilidade, roteiro de 2 minutos.
