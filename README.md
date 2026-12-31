# VideoForge Studio Ultimate

Editor de vídeo Android com interface híbrida (HTML/CSS/JavaScript + camada Android nativa), edição local e sem funcionalidades de IA.

## Estado atual: Fase 1 — protótipo de interface
Incluído:
- Interface inicial premium Obsidian Dark / Pearl Light.
- Importação local de um vídeo no navegador/WebView.
- Pré-visualização e controlos de reprodução.
- Timeline visual inicial com faixa de vídeo e áudio.
- Propriedades básicas do clip: velocidade e volume.
- Estrutura responsiva para ecrãs móveis.

Incluído nesta etapa adicional:
- Estrutura Android nativa com WebView local.
- Seletor de vídeos do dispositivo via Android Storage Access Framework.
- Recursos HTML/CSS/JavaScript empacotados dentro do APK, sem depender de alojamento externo.
- Workflow GitHub Actions para compilar um APK de depuração e publicar o artefacto.
- Dependência de fontes remotas removida do CSS para manter a interface disponível offline.

Ainda não incluído:
- Motor de corte e montagem real.
- Exportação/renderização de vídeo.
- Persistência de projetos.
- Integração Android nativa, MediaCodec, OpenGL ES ou FFmpeg.
- Permissões e seletor de ficheiros Android.

## Executar o protótipo
Abrir `index.html` num navegador moderno. A próxima etapa será criar o invólucro nativo Android/WebView e compilar um APK através de GitHub Actions.

## Princípios
- Edição e exportação devem funcionar localmente no dispositivo.
- Sem IA, sem processamento obrigatório em servidores.
- Compatibilidade mínima pretendida: Android 11.
- Desempenho e formatos suportados serão validados em dispositivos reais.
- Não incluir chaves, tokens ou credenciais no repositório.
