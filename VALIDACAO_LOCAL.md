# Validação realizada antes da entrega

Foram executadas as seguintes verificações:

- validação dos dois manifests de modelos;
- validação de `plugin.xml`, ícones e workflows YAML;
- confirmação de que o catálogo contém apenas Qwen 3B e Qwen 7B;
- confirmação das URLs dos Releases de modelos e runtime;
- busca por erros sintáticos nos arquivos Java;
- teste local da normalização de caminhos e bloqueio de ZIP path traversal;
- teste das proteções de escrita de `.git`, `.idea`, `node_modules`, `target`, `build`, `out` e `.gradle`;
- verificação de que buscas normais não percorrem pastas protegidas ou geradas.

A compilação completa depende do download do SDK do IntelliJ e das dependências Gradle. O ambiente de empacotamento desta entrega não tinha resolução externa de DNS, por isso a compilação completa será executada pelo workflow **Verificar plugin** assim que o projeto for enviado ao GitHub. O workflow só publica o plugin quando os testes e o `buildPlugin` terminam corretamente.
