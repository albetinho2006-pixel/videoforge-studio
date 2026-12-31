# VideoForge Studio Ultimate

Editor de vídeo Android com interface híbrida (HTML/CSS/JavaScript + Android nativo).

## Regras permanentes
- **Sem inteligência artificial:** não integrar IA generativa, modelos, efeitos inteligentes, serviços de IA ou dependências de IA.
- O processamento de media deve acontecer localmente no dispositivo.
- Compatibilidade mínima planeada: Android 11 (API 30).
- A interface e os recursos essenciais são empacotados no APK; não dependem de fontes remotas.
- Não guardar credenciais, tokens ou segredos no repositório.

## Estado verificado
- Interface web inicial com temas Obsidian Dark e Pearl Light.
- Importação de vídeo através do seletor Android.
- Pré-visualização HTML5 local.
- Projeto Android/WebView configurado.
- GitHub Actions compilou com sucesso um APK de depuração no run 7.

## Ainda em desenvolvimento
- Motor de edição não destrutiva (cortes, divisão e organização de segmentos).
- Motor de renderização/exportação local.
- Persistência completa dos projetos e dos ficheiros de origem.
- Testes de reprodução e desempenho em dispositivos Android físicos.

## Compilar
O workflow `.github/workflows/build-apk.yml` compila o APK de depuração e publica-o como artefacto do GitHub Actions. O APK de depuração não é uma versão de lançamento assinada para distribuição na Play Store.

## Estrutura
- `index.html`, `css/`, `js/`: interface.
- `app/`: aplicação Android nativa e recursos WebView.
- `.github/workflows/`: compilação automatizada.
