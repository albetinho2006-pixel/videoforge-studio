# VideoForge Studio Ultimate

Editor de vídeo Android com interface híbrida (HTML/CSS/JavaScript + Android nativo).

## Regras permanentes
- **Sem inteligência artificial:** não integrar IA generativa, modelos, efeitos inteligentes, serviços de IA ou dependências de IA.
- O processamento de media deve acontecer localmente no dispositivo.
- Compatibilidade mínima planeada: Android 11 (API 30).
- A interface e os recursos essenciais são empacotados no APK; não dependem de fontes remotas.
- A publicidade é opcional e nunca deve interromper edição, pré-visualização ou exportação.
- Não guardar credenciais, tokens ou segredos no repositório.

## Publicidade (fase de integração/teste)
- Google Mobile Ads SDK e UMP estão integrados no módulo Android.
- São usados apenas IDs de demonstração oficiais da Google durante o desenvolvimento.
- O intersticial só pode ser solicitado pela ponte nativa depois de uma exportação realmente concluída. A exportação ainda não está implementada, por isso nenhum anúncio intersticial é apresentado no fluxo atual.
- Não mostrar publicidade na timeline, durante a edição ou durante a exportação.
- Antes de produção, criar a aplicação e blocos de anúncios na conta AdMob, substituir o App ID e os blocos de teste pelos IDs reais, configurar mensagens de privacidade/consentimento e testar a política.
- Nunca clicar nos anúncios de teste ou produção para gerar receita artificial.

## Estado verificado
- Interface web inicial com temas Obsidian Dark e Pearl Light.
- Importação de vídeo através do seletor Android.
- Pré-visualização HTML5 local.
- Projeto Android/WebView configurado.
- GitHub Actions já compilou um APK de depuração em execução anterior.

## Ainda em desenvolvimento
- Motor de edição não destrutiva (cortes, divisão e organização de segmentos).
- Motor de renderização/exportação local.
- Persistência completa dos projetos e dos ficheiros de origem.
- Ecrã inicial/biblioteca separado do editor, onde poderá existir um banner discreto.
- Testes de reprodução e desempenho em dispositivos Android físicos.

## Compilar
O workflow `.github/workflows/build-apk.yml` compila o APK de depuração e publica-o como artefacto do GitHub Actions. O APK de depuração não é uma versão de lançamento assinada para distribuição na Play Store.
