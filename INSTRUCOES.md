# Atualização 1.0.1 — IntelliJ 2024.1 e Java 17

Esta atualização corrige o erro:

```text
Plugin 'OffGrid IntJ' is not compatible with the current version of the IDE,
because it requires build 243 or newer but the current build is IC-241.14494.240
```

## Alterações aplicadas

- `sinceBuild`: de `243` para `241`.
- plataforma usada na compilação: de IntelliJ `2024.3.6` para `2024.1`.
- toolchain e bytecode: de Java `21` para Java `17`.
- workflows do GitHub Actions: Java `17`.
- versão do plugin: `1.0.1`.
- publicação automática usando a versão indicada em `gradle.properties`.
- dependências de teste do JUnit preservadas.

## Aplicar no repositório existente

1. No GitHub Desktop, abra `OffGrid_IntJ` e clique em **Fetch origin** e **Pull origin**.
2. Faça uma cópia de segurança da pasta do projeto.
3. Copie o conteúdo desta atualização para a raiz do repositório e confirme a substituição.
4. No GitHub Desktop, faça o commit:

```text
Adiciona compatibilidade com IntelliJ 2024.1 e Java 17
```

5. Clique em **Push origin**.
6. Na aba **Actions**, aguarde **Verificar plugin** ficar verde.
7. Execute **Publicar plugin do IntelliJ**.
8. A nova Release será criada como `plugin-v1.0.1`.
9. No computador da empresa, baixe o ZIP da versão 1.0.1 e instale por **Install Plugin from Disk...**.

O Release `runtime-v1` e os modelos não precisam ser publicados novamente.
